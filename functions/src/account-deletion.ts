// Co-authored-by: Codex <codex@openai.com>
/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

import { getApps, initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { FieldValue, getFirestore, Query, Timestamp } from "firebase-admin/firestore";
import { logger } from "firebase-functions";
import { HttpsError, onCall } from "firebase-functions/v2/https";

if (getApps().length === 0) initializeApp();

const firestore = getFirestore();

/**
 * Deletes matches in batches. A document changed after the read fails the batch precondition
 * and stops the cleanup at that point.
 */
async function deleteQuery(query: Query): Promise<void> {
  while (true) {
    const snapshot = await query.limit(400).get();
    if (snapshot.empty) return;
    const batch = firestore.batch();
    snapshot.docs.forEach((document) =>
      batch.delete(document.ref, { lastUpdateTime: document.updateTime }),
    );
    await batch.commit();
  }
}

/**
 * Removes the UID in batches. The query must stop matching each document once the UID is removed
 * from the specified field.
 */
async function removeUidFromArray(
  query: Query,
  field: "sharedWithUids" | "dismissedByUids",
  uid: string,
): Promise<void> {
  while (true) {
    const snapshot = await query.limit(400).get();
    if (snapshot.empty) return;
    const batch = firestore.batch();
    snapshot.docs.forEach((document) =>
      batch.update(document.ref, { [field]: FieldValue.arrayRemove(uid) }),
    );
    await batch.commit();
  }
}

function isUserNotFound(error: unknown): boolean {
  return (
    typeof error === "object" &&
    error !== null &&
    "code" in error &&
    error.code === "auth/user-not-found"
  );
}

/**
 * Deletes the authenticated account and its Firestore data after verifying the expected UID and
 * recent sign-in. The lock marks deletion as started and records completion after releasing username
 * claims. Cleanup spans multiple commits, so a failure may leave some deletions applied.
 */
export const deleteAccount = onCall(
  { enforceAppCheck: true, region: "europe-west1", timeoutSeconds: 540 },
  async (request) => {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Sign in before deleting your account.");
    if (request.data?.expectedUid !== uid) {
      throw new HttpsError("failed-precondition", "Authenticated user changed before deletion.");
    }

    const authTime = request.auth?.token.auth_time;
    if (typeof authTime !== "number" || Date.now() / 1000 - authTime > 5 * 60) {
      throw new HttpsError("failed-precondition", "Reauthenticate before deleting your account.");
    }

    const lockRef = firestore.collection("accountDeletionLocks").doc(uid);
    const alreadyDeleted = await firestore.runTransaction(async (transaction) => {
      const lock = await transaction.get(lockRef);
      if (lock.get("complete") === true) return true;
      if (!lock.exists) transaction.create(lockRef, { createdAt: FieldValue.serverTimestamp() });
      return false;
    });
    if (alreadyDeleted) return { deleted: true };

    try {
      await deleteQuery(firestore.collection("friendships").where("participantUids", "array-contains", uid));
      await deleteQuery(firestore.collection("follows").where("ownerUid", "==", uid));
      await deleteQuery(firestore.collection("follows").where("followerUid", "==", uid));
      await deleteQuery(
        firestore.collectionGroup("blockedUsers").where("blockedUid", "==", uid),
      );
      await deleteQuery(
        firestore.collectionGroup("wishlist").where("sourceOwnerUid", "==", uid),
      );
      await removeUidFromArray(
        firestore.collectionGroup("savedGuides").where("sharedWithUids", "array-contains", uid),
        "sharedWithUids",
        uid,
      );
      await removeUidFromArray(
        firestore.collectionGroup("savedGuides").where("dismissedByUids", "array-contains", uid),
        "dismissedByUids",
        uid,
      );

      const userRef = firestore.collection("users").doc(uid);
      for (const collection of [
        "savedGuides",
        "wishlist",
        "verifiedMonuments",
        "leaderboard",
        "achievements",
        "blockedUsers",
      ]) {
        await firestore.recursiveDelete(userRef.collection(collection));
      }
      await firestore.recursiveDelete(
        firestore.collection("notificationInstallations").doc(uid),
      );

      try {
        await getAuth().deleteUser(uid);
      } catch (error) {
        if (!isUserNotFound(error)) throw error;
      }

      await firestore.recursiveDelete(userRef);
      // Recursive: the showcase and the guide copies it shares live under the public profile.
      await firestore.recursiveDelete(firestore.collection("publicProfiles").doc(uid));

      const claims = await firestore.collection("usernameClaims").where("uid", "==", uid).get();
      for (const claim of claims.docs) {
        await firestore.runTransaction(async (transaction) => {
          const currentClaim = await transaction.get(claim.ref);
          if (currentClaim.exists && currentClaim.get("uid") === uid) {
            transaction.delete(claim.ref);
          }
        });
      }

      await lockRef.update({
        complete: true,
        completedAt: FieldValue.serverTimestamp(),
        expiresAt: Timestamp.fromMillis(Date.now() + 2 * 60 * 60 * 1000),
      });
      return { deleted: true };
    } catch (error) {
      logger.error("Account deletion failed.", {
        errorType: error instanceof Error ? error.name : "UnknownError",
      });
      throw new HttpsError(
        "internal",
        "Account deletion could not be completed. Please retry from Settings.",
      );
    }
  },
);
