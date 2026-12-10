/*
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 * Co-authored-by: Mistral Vibe <vibe@mistral.ai>
 */

import { FieldValue, Firestore, getFirestore } from "firebase-admin/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";

/** Activity metric evaluated to determine whether an achievement is earned. */
export type AchievementMetric =
  | "SAVED_SCANS"
  | "UNIQUE_MONUMENTS"
  | "DISTINCT_CITIES"
  | "SHARED_MONUMENTS"
  | "ACCEPTED_FRIENDS";

/** Catalog entry pairing an achievement's metric with the threshold required to unlock it. */
export interface AchievementDefinition {
  readonly metric: AchievementMetric;
  readonly target: number;
}

/** Geographic coordinates stored on a saved guide document. */
export interface GuideLocation {
  readonly latitude?: unknown;
  readonly longitude?: unknown;
}

/** Subset of a `savedGuides` document used for achievement verification. */
export interface SavedGuideActivity {
  readonly monumentName?: unknown;
  readonly confidence?: unknown;
  readonly discoveryDate?: unknown;
  readonly location?: unknown;
  readonly shareAudience?: unknown;
  readonly sharedWithUids?: unknown;
}

/** Aggregated activity counts for all achievement metrics. */
export type ActivityCounts = Record<AchievementMetric, number>;

/** Result returned by {@link unlockAchievementForUser} and {@link unlockAchievement}. */
export interface UnlockAchievementResponse {
  readonly status: "UNLOCKED" | "ALREADY_UNLOCKED";
}

/** Result returned by {@link unlockAchievement} for a warm-up request. */
export interface WarmUpResponse {
  readonly status: "WARM";
}

/**
 * Whether callable request data only asks to start an instance, sent by the app while a scan is
 * being identified so the unlocks after it do not wait for a cold start.
 */
export function isWarmUpRequest(data: unknown): boolean {
  return typeof data === "object" && data !== null && (data as { warmUp?: unknown }).warmUp === true;
}

const CITY_CELL_DEGREES = 0.2;
const IDENTIFIER_PATTERN = /^[A-Za-z0-9_-]{1,128}$/;

/**
 * Authoritative server-side achievement catalog mirroring `AchievementCatalog.kt`.
 */
export const ACHIEVEMENT_CATALOG: Readonly<Record<string, AchievementDefinition>> = {
  first_discovery: { metric: "SAVED_SCANS", target: 1 },
  monuments_5: { metric: "UNIQUE_MONUMENTS", target: 5 },
  monuments_10: { metric: "UNIQUE_MONUMENTS", target: 10 },
  cities_3: { metric: "DISTINCT_CITIES", target: 3 },
  first_share: { metric: "SHARED_MONUMENTS", target: 1 },
  shares_5: { metric: "SHARED_MONUMENTS", target: 5 },
  first_friend: { metric: "ACCEPTED_FRIENDS", target: 1 },
  friends_5: { metric: "ACCEPTED_FRIENDS", target: 5 },
};

function getAchievementDefinition(achievementId: string): AchievementDefinition | undefined {
  return Object.prototype.hasOwnProperty.call(ACHIEVEMENT_CATALOG, achievementId)
    ? ACHIEVEMENT_CATALOG[achievementId]
    : undefined;
}

/**
 * Counts distinct city-scale geographic cells (0.2-degree grid, ~22 km) represented by valid
 * `location: { latitude, longitude }` entries across the given guides. Missing, non-finite, or
 * out-of-range coordinates are ignored.
 */
export function countDistinctCityCells(guides: readonly SavedGuideActivity[]): number {
  const cells = new Set<string>();
  for (const guide of guides) {
    const location = guide.location;
    if (typeof location !== "object" || location === null) continue;
    const { latitude, longitude } = location as GuideLocation;
    if (
      typeof latitude !== "number" ||
      typeof longitude !== "number" ||
      !Number.isFinite(latitude) ||
      !Number.isFinite(longitude) ||
      latitude < -90 ||
      latitude > 90 ||
      longitude < -180 ||
      longitude > 180
    ) {
      continue;
    }
    const latCell = Math.round(latitude / CITY_CELL_DEGREES);
    const lngCell = Math.round(longitude / CITY_CELL_DEGREES);
    cells.add(`${latCell},${lngCell}`);
  }
  return cells.size;
}

function hasValidDiscoveryDate(value: unknown): boolean {
  if (typeof value === "number") {
    return Number.isFinite(value) && value > 0;
  }
  if (value instanceof Date) {
    const ms = value.getTime();
    return Number.isFinite(ms) && ms > 0;
  }
  if (typeof value === "object" && value !== null) {
    const candidate = value as { toMillis?: unknown; seconds?: unknown };
    if (typeof candidate.toMillis === "function") {
      const ms = (candidate as { toMillis: () => unknown }).toMillis();
      return typeof ms === "number" && Number.isFinite(ms) && ms > 0;
    }
    if (typeof candidate.seconds === "number") {
      return Number.isFinite(candidate.seconds) && candidate.seconds > 0;
    }
  }
  return false;
}

/**
 * Returns `true` iff `guide` contains valid scan fields (`monumentName`, `confidence`, and
 * `discoveryDate`) required to count toward scan-based achievements.
 */
export function isValidSavedGuideActivity(guide: SavedGuideActivity): boolean {
  return (
    typeof guide.monumentName === "string" &&
    guide.monumentName.trim().length > 0 &&
    typeof guide.confidence === "number" &&
    Number.isFinite(guide.confidence) &&
    guide.confidence >= 0 &&
    guide.confidence <= 1 &&
    hasValidDiscoveryDate(guide.discoveryDate)
  );
}

/**
 * Returns `true` iff `guide` is a valid saved guide shared with all friends or with at least one
 * non-empty recipient UID distinct from `ownerUid`.
 */
export function isValidSharedGuide(guide: SavedGuideActivity, ownerUid?: string): boolean {
  if (!isValidSavedGuideActivity(guide)) {
    return false;
  }
  if (guide.shareAudience === "ALL_FRIENDS") {
    return true;
  }
  if (guide.shareAudience === "SELECTED_FRIENDS" && Array.isArray(guide.sharedWithUids)) {
    return guide.sharedWithUids.some(
      (recipient) =>
        typeof recipient === "string" &&
        recipient.trim().length > 0 &&
        recipient.trim() !== ownerUid,
    );
  }
  return false;
}

/**
 * Computes all achievement activity counts from a user's saved guides and accepted friendship count.
 */
export function computeActivityCounts(
  guides: readonly SavedGuideActivity[],
  acceptedFriendCount: number,
  ownerUid?: string,
): ActivityCounts {
  const validGuides = guides.filter(isValidSavedGuideActivity);
  const uniqueMonuments = new Set<string>();

  for (const guide of validGuides) {
    uniqueMonuments.add((guide.monumentName as string).trim().toLowerCase());
  }

  return {
    SAVED_SCANS: validGuides.length,
    UNIQUE_MONUMENTS: uniqueMonuments.size,
    DISTINCT_CITIES: countDistinctCityCells(validGuides),
    SHARED_MONUMENTS: validGuides.filter((guide) => isValidSharedGuide(guide, ownerUid)).length,
    ACCEPTED_FRIENDS: Number.isFinite(acceptedFriendCount) ? Math.max(0, acceptedFriendCount) : 0,
  };
}

/**
 * Returns `true` iff `achievementId` exists in {@link ACHIEVEMENT_CATALOG} and the user's
 * activity counts meet or exceed the achievement's target threshold.
 */
export function isAchievementEarned(achievementId: string, counts: ActivityCounts): boolean {
  const definition = getAchievementDefinition(achievementId);
  if (!definition) return false;
  return counts[definition.metric] >= definition.target;
}

/**
 * Verifies real Firestore activity for `uid` and idempotently unlocks `achievementId` under
 * `users/{uid}/achievements/{achievementId}` inside a transaction.
 */
export async function unlockAchievementForUser(
  uid: string,
  achievementId: string,
  db: Firestore = getFirestore(),
): Promise<UnlockAchievementResponse> {
  if (typeof uid !== "string" || !IDENTIFIER_PATTERN.test(uid)) {
    throw new HttpsError("invalid-argument", "Invalid user identifier.");
  }

  const definition = typeof achievementId === "string"
    ? getAchievementDefinition(achievementId)
    : undefined;
  if (!definition) {
    throw new HttpsError("invalid-argument", `Unknown achievement ID: ${achievementId}`);
  }

  const lockRef = db.collection("accountDeletionLocks").doc(uid);
  const initialLock = await lockRef.get();
  if (initialLock.exists) {
    throw new HttpsError("failed-precondition", "Account deletion is in progress.");
  }

  const achievementRef = db
    .collection("users")
    .doc(uid)
    .collection("achievements")
    .doc(achievementId);
  const existing = await achievementRef.get();
  if (existing.exists) {
    return { status: "ALREADY_UNLOCKED" as const };
  }

  let guides: SavedGuideActivity[] = [];
  let acceptedFriendCount = 0;

  switch (definition.metric) {
    case "ACCEPTED_FRIENDS": {
      const friendships = await db
        .collection("friendships")
        .where("participantUids", "array-contains", uid)
        .select("status")
        .get();
      acceptedFriendCount = friendships.docs.filter(
        (doc) => doc.get("status") === "ACCEPTED",
      ).length;
      break;
    }
    case "SHARED_MONUMENTS": {
      const savedGuides = await db
        .collection("users")
        .doc(uid)
        .collection("savedGuides")
        .where("shareAudience", "in", ["ALL_FRIENDS", "SELECTED_FRIENDS"])
        .select("monumentName", "confidence", "discoveryDate", "shareAudience", "sharedWithUids")
        .get();
      guides = savedGuides.docs.map((doc) => doc.data() as SavedGuideActivity);
      break;
    }
    case "DISTINCT_CITIES": {
      const savedGuides = await db
        .collection("users")
        .doc(uid)
        .collection("savedGuides")
        .select("monumentName", "confidence", "discoveryDate", "location")
        .get();
      guides = savedGuides.docs.map((doc) => doc.data() as SavedGuideActivity);
      break;
    }
    case "SAVED_SCANS":
    case "UNIQUE_MONUMENTS": {
      const savedGuides = await db
        .collection("users")
        .doc(uid)
        .collection("savedGuides")
        .select("monumentName", "confidence", "discoveryDate")
        .get();
      guides = savedGuides.docs.map((doc) => doc.data() as SavedGuideActivity);
      break;
    }
  }

  const counts = computeActivityCounts(guides, acceptedFriendCount, uid);
  if (!isAchievementEarned(achievementId, counts)) {
    throw new HttpsError("failed-precondition", "Achievement requirements not met.");
  }

  return db.runTransaction(async (transaction) => {
    const lock = await transaction.get(lockRef);
    if (lock.exists) {
      throw new HttpsError("failed-precondition", "Account deletion is in progress.");
    }

    const snapshot = await transaction.get(achievementRef);
    if (snapshot.exists) {
      return { status: "ALREADY_UNLOCKED" as const };
    }

    transaction.create(achievementRef, {
      id: achievementId,
      unlockedAt: FieldValue.serverTimestamp(),
    });
    return { status: "UNLOCKED" as const };
  });
}

/**
 * Rejects the call when the client pinned an expected caller that no longer matches the
 * authenticated user, so a token-refresh retry cannot land on another account. An omitted
 * `expectedUid` is allowed for backwards compatibility with older clients.
 */
export function assertExpectedUidMatches(uid: string, expectedUid: unknown): void {
  if (expectedUid !== undefined && (typeof expectedUid !== "string" || expectedUid !== uid)) {
    throw new HttpsError("unauthenticated", "Authenticated user does not match expectedUid.");
  }
}

/**
 * Callable Cloud Function that verifies achievement requirements server-side before unlocking
 * an achievement for the authenticated caller. A warm-up request (`{ warmUp: true }`) only starts
 * the instance and returns without reading or writing anything.
 */
export const unlockAchievement = onCall(
  { region: "europe-west1" },
  async (request): Promise<UnlockAchievementResponse | WarmUpResponse> => {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Sign in to unlock achievements.");
    if (isWarmUpRequest(request.data)) return { status: "WARM" };
    const achievementId = request.data?.achievementId;
    if (typeof achievementId !== "string") {
      throw new HttpsError("invalid-argument", "achievementId must be a string.");
    }
    assertExpectedUidMatches(uid, request.data?.expectedUid);
    return unlockAchievementForUser(uid, achievementId);
  },
);
