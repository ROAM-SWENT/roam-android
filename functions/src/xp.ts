// Co-authored-by: Codex <codex@openai.com>

/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

import { getFirestore, FieldValue } from "firebase-admin/firestore";
import { logger } from "firebase-functions";
import { onDocumentCreated } from "firebase-functions/v2/firestore";

const XP_REWARDS = {
  MONUMENT_DISCOVERED: 20,
  ACHIEVEMENT_UNLOCKED: 100,
} as const;

const IDENTIFIER_PATTERN = /^[A-Za-z0-9_-]{1,128}$/;

export type XpEvent = keyof typeof XP_REWARDS;

// Event detection

export const onMonumentDiscovered = onDocumentCreated(
  {
    document: "users/{ownerUid}/verifiedMonuments/{monumentId}",
    region: "europe-west1",
    retry: true,
  },
  async (event) => {
    const { ownerUid, monumentId } = event.params;
    const amount = computeXp("MONUMENT_DISCOVERED");

    await awardXp(ownerUid, amount, `monument_${monumentId}`);
  },
);

export const onAchievementUnlocked = onDocumentCreated(
  {
    document: "users/{ownerUid}/achievements/{achievementId}",
    region: "europe-west1",
    retry: true,
  },
  async (event) => {
    const { ownerUid, achievementId } = event.params;
    const amount = computeXp("ACHIEVEMENT_UNLOCKED");

    await awardXp(ownerUid, amount, `achievement_${achievementId}`);
  },
);

// XP calculation

export function computeXp(event: XpEvent): number {
  return XP_REWARDS[event];
}

// XP persistence

/**
 * Credits an XP award and records its ID atomically so trigger retries cannot credit it twice.
 *
 * @param uid Owner of the XP state.
 * @param amount Positive safe integer to add to the current total.
 * @param awardId Stable per-user ID for the event being credited.
 * Invalid awards, deleted or deleting accounts, and invalid or overflowing totals are skipped.
 * Firestore transaction failures reject the promise.
 */
export async function awardXp(
  uid: string,
  amount: number,
  awardId: string,
): Promise<void> {
  if (
    !isValidIdentifier(uid) ||
    !isValidIdentifier(awardId) ||
    !Number.isSafeInteger(amount) ||
    amount <= 0
  ) {
    logger.warn("Invalid XP award.", { uid, amount, awardId });
    return;
  }

  const db = getFirestore();

  const userRef = db.doc(`users/${uid}`);
  const xpRef = userRef.collection("xp").doc("state");
  const awardRef = userRef.collection("xpAwards").doc(awardId);
  const lockRef = db.doc(`accountDeletionLocks/${uid}`);

  const rejection = await db.runTransaction(async (transaction) => {
    const lock = await transaction.get(lockRef);
    if (lock.exists) return "account-deleting";

    const user = await transaction.get(userRef);
    if (!user.exists) return "user-not-found";

    const award = await transaction.get(awardRef);
    if (award.exists) return;

    const state = await transaction.get(xpRef);
    const currentXp = readXpTotal(
      state.get("totalXp"),
      state.exists,
    );

    if (currentXp === null) return "invalid-state";

    const totalXp = currentXp + amount;

    if (!Number.isSafeInteger(totalXp)) return "xp-overflow";

    transaction.set(xpRef, { totalXp });

    transaction.create(awardRef, {
      amount,
      awardedAt: FieldValue.serverTimestamp(),
    });
  });

  if (rejection) {
    logger.warn("XP award rejected.", {
      uid,
      awardId,
      reason: rejection,
    });
  }
}

// Helpers

function isValidIdentifier(value: unknown): boolean {
  return (
    typeof value === "string" &&
    IDENTIFIER_PATTERN.test(value)
  );
}

function readXpTotal(
  value: unknown,
  stateExists: boolean,
): number | null {
  if (!stateExists) return 0;

  if (
    typeof value !== "number" ||
    !Number.isSafeInteger(value) ||
    value < 0
  ) {
    return null;
  }

  return value;
}
