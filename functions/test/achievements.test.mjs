/*
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 * Co-authored-by: Mistral Vibe <vibe@mistral.ai>
 */

import assert from "node:assert/strict";
import test from "node:test";
import {
  ACHIEVEMENT_CATALOG,
  assertExpectedUidMatches,
  computeActivityCounts,
  countDistinctCityCells,
  isAchievementEarned,
  isWarmUpRequest,
  isValidSavedGuideActivity,
  isValidSharedGuide,
} from "../lib/achievements.js";

test("assertExpectedUidMatches allows an omitted or exactly matching expectedUid", () => {
  // Omitted expectedUid stays allowed for older clients.
  assertExpectedUidMatches("user-1", undefined);
  assertExpectedUidMatches("user-1", "user-1");
});

test("assertExpectedUidMatches rejects mismatched or non-string expectedUid with unauthenticated", () => {
  const rejected = ["user-2", "", null, 42, { uid: "user-1" }, true];
  for (const expectedUid of rejected) {
    assert.throws(
      () => assertExpectedUidMatches("user-1", expectedUid),
      (error) =>
        error instanceof Error &&
        error.constructor?.name === "HttpsError" &&
        error.code === "unauthenticated",
      `expectedUid ${JSON.stringify(expectedUid)} must be rejected as unauthenticated`,
    );
  }
});

test("countDistinctCityCells returns 0 for empty guides and ignores missing or invalid coordinates", () => {
  assert.equal(countDistinctCityCells([]), 0);

  const invalidGuides = [
    {},
    { location: null },
    { location: "46.5,6.6" },
    { location: {} },
    { location: { latitude: 46.5 } },
    { location: { longitude: 6.6 } },
    { location: { latitude: "46.5", longitude: "6.6" } },
    { location: { latitude: Number.NaN, longitude: 6.6 } },
    { location: { latitude: 46.5, longitude: Number.POSITIVE_INFINITY } },
    { location: { latitude: Number.NEGATIVE_INFINITY, longitude: 6.6 } },
    { location: { latitude: -90.1, longitude: 0 } },
    { location: { latitude: 90.1, longitude: 0 } },
    { location: { latitude: 0, longitude: -180.1 } },
    { location: { latitude: 0, longitude: 180.1 } },
  ];

  assert.equal(countDistinctCityCells(invalidGuides), 0);
});

test("countDistinctCityCells collapses nearby coordinates into one cell and separates distant cities", () => {
  const nearbyLausanneGuides = [
    { location: { latitude: 46.5197, longitude: 6.6323 } },
    { location: { latitude: 46.5205, longitude: 6.633 } },
    { location: { latitude: 46.518, longitude: 6.631 } },
  ];
  assert.equal(countDistinctCityCells(nearbyLausanneGuides), 1);

  const distantCitiesGuides = [
    { location: { latitude: 46.5197, longitude: 6.6323 } }, // Lausanne
    { location: { latitude: 48.8566, longitude: 2.3522 } }, // Paris
    { location: { latitude: 35.6762, longitude: 139.6503 } }, // Tokyo
    { location: { latitude: -90, longitude: -180 } }, // valid boundary
    { location: { latitude: 90, longitude: 180 } }, // valid boundary
  ];
  assert.equal(countDistinctCityCells(distantCitiesGuides), 5);
});

test("isValidSavedGuideActivity validates monumentName, confidence, and discoveryDate", () => {
  const validDate = new Date("2026-01-01T00:00:00Z");

  // Valid discoveryDate representations and boundary confidence values
  assert.equal(
    isValidSavedGuideActivity({
      monumentName: "Eiffel Tower",
      confidence: 0.95,
      discoveryDate: validDate,
    }),
    true,
  );
  assert.equal(
    isValidSavedGuideActivity({
      monumentName: "Lausanne Cathedral",
      confidence: 0,
      discoveryDate: { toMillis: () => 1700000000000 },
    }),
    true,
  );
  assert.equal(
    isValidSavedGuideActivity({
      monumentName: "Colosseum",
      confidence: 1,
      discoveryDate: { seconds: 1700000000 },
    }),
    true,
  );
  assert.equal(
    isValidSavedGuideActivity({
      monumentName: "Tokyo Tower",
      confidence: 0.5,
      discoveryDate: 1700000000000,
    }),
    true,
  );

  // Invalid guides: empty, blank/missing monumentName, bad confidence, bad discoveryDate
  const invalidGuides = [
    {},
    { monumentName: "", confidence: 0.9, discoveryDate: validDate },
    { monumentName: "   ", confidence: 0.9, discoveryDate: validDate },
    { monumentName: 42, confidence: 0.9, discoveryDate: validDate },
    { confidence: 0.9, discoveryDate: validDate },
    { monumentName: "Eiffel Tower", discoveryDate: validDate },
    { monumentName: "Eiffel Tower", confidence: Number.NaN, discoveryDate: validDate },
    { monumentName: "Eiffel Tower", confidence: Number.POSITIVE_INFINITY, discoveryDate: validDate },
    { monumentName: "Eiffel Tower", confidence: -0.01, discoveryDate: validDate },
    { monumentName: "Eiffel Tower", confidence: 1.01, discoveryDate: validDate },
    { monumentName: "Eiffel Tower", confidence: "0.9", discoveryDate: validDate },
    { monumentName: "Eiffel Tower", confidence: 0.9 },
    { monumentName: "Eiffel Tower", confidence: 0.9, discoveryDate: null },
    { monumentName: "Eiffel Tower", confidence: 0.9, discoveryDate: "2026-01-01" },
    { monumentName: "Eiffel Tower", confidence: 0.9, discoveryDate: new Date("invalid") },
    { monumentName: "Eiffel Tower", confidence: 0.9, discoveryDate: new Date(0) },
    { monumentName: "Eiffel Tower", confidence: 0.9, discoveryDate: 0 },
    { monumentName: "Eiffel Tower", confidence: 0.9, discoveryDate: -100 },
    { monumentName: "Eiffel Tower", confidence: 0.9, discoveryDate: Number.NaN },
    { monumentName: "Eiffel Tower", confidence: 0.9, discoveryDate: { toMillis: () => 0 } },
    { monumentName: "Eiffel Tower", confidence: 0.9, discoveryDate: { seconds: 0 } },
  ];

  for (const guide of invalidGuides) {
    assert.equal(isValidSavedGuideActivity(guide), false);
  }
});

test("isValidSharedGuide validates audience, non-self recipients, and underlying guide fields", () => {
  const baseGuide = {
    monumentName: "Eiffel Tower",
    confidence: 0.95,
    discoveryDate: new Date("2026-01-01T00:00:00Z"),
  };

  assert.equal(
    isValidSharedGuide({ ...baseGuide, shareAudience: "ALL_FRIENDS" }, "owner-1"),
    true,
  );
  assert.equal(
    isValidSharedGuide(
      { ...baseGuide, shareAudience: "SELECTED_FRIENDS", sharedWithUids: ["friend-1"] },
      "owner-1",
    ),
    true,
  );
  assert.equal(
    isValidSharedGuide(
      { ...baseGuide, shareAudience: "SELECTED_FRIENDS", sharedWithUids: ["owner-1", "friend-2"] },
      "owner-1",
    ),
    true,
  );

  // Rejects NONE, missing, or bogus shareAudience
  assert.equal(isValidSharedGuide({ ...baseGuide, shareAudience: "NONE" }, "owner-1"), false);
  assert.equal(isValidSharedGuide({ ...baseGuide }, "owner-1"), false);
  assert.equal(isValidSharedGuide({ ...baseGuide, shareAudience: "PUBLIC" }, "owner-1"), false);

  // Rejects SELECTED_FRIENDS with missing, empty, blank, or self-only recipients
  assert.equal(
    isValidSharedGuide({ ...baseGuide, shareAudience: "SELECTED_FRIENDS" }, "owner-1"),
    false,
  );
  assert.equal(
    isValidSharedGuide(
      { ...baseGuide, shareAudience: "SELECTED_FRIENDS", sharedWithUids: [] },
      "owner-1",
    ),
    false,
  );
  assert.equal(
    isValidSharedGuide(
      { ...baseGuide, shareAudience: "SELECTED_FRIENDS", sharedWithUids: ["   ", ""] },
      "owner-1",
    ),
    false,
  );
  assert.equal(
    isValidSharedGuide(
      { ...baseGuide, shareAudience: "SELECTED_FRIENDS", sharedWithUids: ["owner-1", " owner-1 "] },
      "owner-1",
    ),
    false,
  );

  // Rejects invalid guides even with ALL_FRIENDS
  assert.equal(isValidSharedGuide({ shareAudience: "ALL_FRIENDS" }, "owner-1"), false);
  assert.equal(
    isValidSharedGuide(
      { monumentName: "Eiffel Tower", shareAudience: "ALL_FRIENDS" },
      "owner-1",
    ),
    false,
  );
});

test("computeActivityCounts aggregates scans, unique monuments, cities, shares, and friends", () => {
  const validDate = new Date("2026-01-01T00:00:00Z");
  const guides = [
    {
      monumentName: "  Eiffel Tower ",
      confidence: 0.95,
      discoveryDate: validDate,
      location: { latitude: 48.8584, longitude: 2.2945 },
      shareAudience: "ALL_FRIENDS",
    },
    {
      monumentName: "eiffel tower",
      confidence: 0.9,
      discoveryDate: validDate,
      location: { latitude: 48.859, longitude: 2.295 },
      shareAudience: "NONE",
    },
    {
      monumentName: "Lausanne Cathedral",
      confidence: 0.88,
      discoveryDate: validDate,
      location: { latitude: 46.5226, longitude: 6.6356 },
      shareAudience: "SELECTED_FRIENDS",
      sharedWithUids: ["friend-1"],
    },
    {
      monumentName: "Tokyo Tower",
      confidence: 0.85,
      discoveryDate: validDate,
      location: { latitude: 35.6762, longitude: 139.6503 },
      shareAudience: "SELECTED_FRIENDS",
      sharedWithUids: ["owner-1"],
    },
    {
      monumentName: "   ",
      confidence: 0.95,
      discoveryDate: validDate,
      location: { latitude: 40.7128, longitude: -74.006 },
      shareAudience: "ALL_FRIENDS",
    },
    {
      monumentName: 42,
      confidence: 0.95,
      discoveryDate: validDate,
      location: { latitude: 51.5072, longitude: -0.1276 },
      shareAudience: "ALL_FRIENDS",
    },
    {},
  ];

  assert.deepEqual(computeActivityCounts(guides, 3, "owner-1"), {
    SAVED_SCANS: 4,
    UNIQUE_MONUMENTS: 3,
    DISTINCT_CITIES: 3,
    SHARED_MONUMENTS: 2,
    ACCEPTED_FRIENDS: 3,
  });

  assert.equal(computeActivityCounts([], -5).ACCEPTED_FRIENDS, 0);
  assert.equal(computeActivityCounts([], Number.NaN).ACCEPTED_FRIENDS, 0);
  assert.equal(computeActivityCounts([], Number.POSITIVE_INFINITY).ACCEPTED_FRIENDS, 0);
});

test("isAchievementEarned enforces exact threshold boundaries for every catalog achievement", () => {
  const zeroCounts = {
    SAVED_SCANS: 0,
    UNIQUE_MONUMENTS: 0,
    DISTINCT_CITIES: 0,
    SHARED_MONUMENTS: 0,
    ACCEPTED_FRIENDS: 0,
  };

  assert.equal(Object.keys(ACHIEVEMENT_CATALOG).length, 8);

  for (const [achievementId, definition] of Object.entries(ACHIEVEMENT_CATALOG)) {
    assert.equal(
      isAchievementEarned(achievementId, {
        ...zeroCounts,
        [definition.metric]: definition.target - 1,
      }),
      false,
      `${achievementId} should not be earned at target - 1`,
    );
    assert.equal(
      isAchievementEarned(achievementId, {
        ...zeroCounts,
        [definition.metric]: definition.target,
      }),
      true,
      `${achievementId} should be earned at target`,
    );
    assert.equal(
      isAchievementEarned(achievementId, {
        ...zeroCounts,
        [definition.metric]: definition.target + 1,
      }),
      true,
      `${achievementId} should be earned above target`,
    );
  }

  const highCounts = {
    SAVED_SCANS: 100,
    UNIQUE_MONUMENTS: 100,
    DISTINCT_CITIES: 100,
    SHARED_MONUMENTS: 100,
    ACCEPTED_FRIENDS: 100,
  };
  for (const unknownId of ["unknown_badge", "", "__proto__", "constructor", "toString"]) {
    assert.equal(
      isAchievementEarned(unknownId, highCounts),
      false,
      `Unknown ID '${unknownId}' should never be earned`,
    );
  }
});

test("isWarmUpRequest accepts only an explicit warmUp: true", () => {
  assert.equal(isWarmUpRequest({ warmUp: true }), true);
  assert.equal(isWarmUpRequest({ warmUp: true, achievementId: "first_discovery" }), true);

  for (const data of [
    undefined,
    null,
    "warmUp",
    true,
    {},
    { warmUp: false },
    { warmUp: "true" },
    { warmUp: 1 },
    { achievementId: "first_discovery" },
  ]) {
    assert.equal(isWarmUpRequest(data), false, `expected false for ${JSON.stringify(data)}`);
  }
});
