/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

import { Firestore, getFirestore, Timestamp } from "firebase-admin/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";

const UID_PATTERN = /^[A-Za-z0-9_-]{1,128}$/;

/** Counts accepted friendships without returning friendship records. */
export async function acceptedFriendCountForViewer(
  firestore: Firestore,
  viewerUid: string,
  friendUid: string,
): Promise<number> {
  if (!UID_PATTERN.test(viewerUid) || !UID_PATTERN.test(friendUid)) {
    throw new HttpsError("invalid-argument", "friendUid must be a valid user ID.");
  }

  const [firstUid, secondUid] = [viewerUid, friendUid].sort();
  const [friendship, viewerBlock, friendBlock, viewerLock, friendLock] = await Promise.all([
    firestore.doc(`friendships/${firstUid}~${secondUid}`).get(),
    firestore.doc(`users/${viewerUid}/blockedUsers/${friendUid}`).get(),
    firestore.doc(`users/${friendUid}/blockedUsers/${viewerUid}`).get(),
    firestore.doc(`accountDeletionLocks/${viewerUid}`).get(),
    firestore.doc(`accountDeletionLocks/${friendUid}`).get(),
  ]);
  if (
    !friendship.exists ||
    friendship.get("status") !== "ACCEPTED" ||
    viewerBlock.exists ||
    friendBlock.exists ||
    !accountNotDeleting(viewerLock) ||
    !accountNotDeleting(friendLock)
  ) {
    throw new HttpsError("permission-denied", "You must be an accepted friend to view this count.");
  }

  const friendships = await firestore
    .collection("friendships")
    .where("participantUids", "array-contains", friendUid)
    .select("status")
    .get();
  return friendships.docs.filter((friendship) => friendship.get("status") === "ACCEPTED").length;
}

function accountNotDeleting(lock: { exists: boolean; get(field: string): unknown }): boolean {
  if (!lock.exists) return true;
  const expiresAt = lock.get("expiresAt");
  return expiresAt instanceof Timestamp && expiresAt.toMillis() <= Date.now();
}

/** Returns the accepted friend count for an accepted friend of the caller. */
export const getAcceptedFriendCount = onCall(
  { region: "europe-west1" },
  async (request) => {
    const viewerUid = request.auth?.uid;
    if (!viewerUid) {
      throw new HttpsError("unauthenticated", "Sign in to view a friend's count.");
    }
    const friendUid = request.data?.friendUid;
    if (typeof friendUid !== "string") {
      throw new HttpsError("invalid-argument", "friendUid must be a valid user ID.");
    }
    return {
      count: await acceptedFriendCountForViewer(getFirestore(), viewerUid, friendUid),
    };
  },
);
