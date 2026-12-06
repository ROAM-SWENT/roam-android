/*
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 */

import assert from "node:assert/strict";
import test from "node:test";
import {
  ACHIEVEMENT_CATALOG,
  computeActivityCounts,
  countDistinctCityCells,
  isAchievementEarned,
} from "../lib/achievements.js";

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

test("computeActivityCounts aggregates scans, unique monuments, cities, shares, and friends", () => {
  const guides = [
    {
      monumentName: "  Eiffel Tower ",
      location: { latitude: 48.8584, longitude: 2.2945 },
      shareAudience: "ALL_FRIENDS",
    },
    {
      monumentName: "eiffel tower",
      location: { latitude: 48.859, longitude: 2.295 },
      shareAudience: "NONE",
    },
    {
      monumentName: "   ",
      location: { latitude: 46.5197, longitude: 6.6323 },
      shareAudience: "SELECTED_FRIENDS",
    },
    {
      monumentName: 42,
      location: { latitude: 35.6762, longitude: 139.6503 },
      shareAudience: "  NONE  ",
    },
    {
      monumentName: "Lausanne Cathedral",
      location: { latitude: 46.5226, longitude: 6.6356 },
    },
  ];

  assert.deepEqual(computeActivityCounts(guides, 3), {
    SAVED_SCANS: 5,
    UNIQUE_MONUMENTS: 2,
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
