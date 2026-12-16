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
  countDistinctCityKeys,
  isAchievementEarned,
  isWarmUpRequest,
  isValidSavedGuideActivity,
  isValidSharedGuide,
} from "../lib/achievements.js";
import {
  coarsenCoordinates,
  createRateLimitedLookup,
  extractValidCoordinates,
  nominatimCityLookup,
  normalizeCityKey,
  resolveCityKey,
  TransientCityLookupError,
} from "../lib/city-resolver.js";
import { processGuideCityWrite } from "../lib/index.js";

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

test("countDistinctCityKeys returns 0 for empty guides and ignores missing, blank, or non-string keys", () => {
  assert.equal(countDistinctCityKeys([]), 0);

  const invalidGuides = [
    {},
    { resolvedCityKey: undefined },
    { resolvedCityKey: null },
    { resolvedCityKey: "" },
    { resolvedCityKey: "   \t\n " },
    { resolvedCityKey: 42 },
    { resolvedCityKey: true },
    { resolvedCityKey: { city: "lausanne" } },
    { resolvedCityKey: ["lausanne|switzerland"] },
  ];

  assert.equal(countDistinctCityKeys(invalidGuides), 0);
});

test("countDistinctCityKeys trims, lowercases, and deduplicates canonical city keys", () => {
  const duplicateCityGuides = [
    { resolvedCityKey: "lausanne|switzerland" },
    { resolvedCityKey: "  Lausanne|Switzerland  " },
    { resolvedCityKey: "LAUSANNE|SWITZERLAND" },
  ];
  assert.equal(countDistinctCityKeys(duplicateCityGuides), 1);

  const distinctCitiesGuides = [
    { resolvedCityKey: "lausanne|switzerland" },
    { resolvedCityKey: "morges|switzerland" },
    { resolvedCityKey: "renens|switzerland" },
    { resolvedCityKey: "  Paris  " },
    { resolvedCityKey: "paris" },
    { resolvedCityKey: "   " },
  ];
  assert.equal(countDistinctCityKeys(distinctCitiesGuides), 4);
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
      resolvedCityKey: "  Paris|France ",
      shareAudience: "ALL_FRIENDS",
    },
    {
      monumentName: "eiffel tower",
      confidence: 0.9,
      discoveryDate: validDate,
      location: { latitude: 48.859, longitude: 2.295 },
      resolvedCityKey: "paris|france",
      shareAudience: "NONE",
    },
    {
      monumentName: "Lausanne Cathedral",
      confidence: 0.88,
      discoveryDate: validDate,
      location: { latitude: 46.5226, longitude: 6.6356 },
      resolvedCityKey: "lausanne|switzerland",
      shareAudience: "SELECTED_FRIENDS",
      sharedWithUids: ["friend-1"],
    },
    {
      monumentName: "Tokyo Tower",
      confidence: 0.85,
      discoveryDate: validDate,
      location: { latitude: 35.6762, longitude: 139.6503 },
      resolvedCityKey: "tokyo|japan",
      shareAudience: "SELECTED_FRIENDS",
      sharedWithUids: ["owner-1"],
    },
    {
      monumentName: "   ",
      confidence: 0.95,
      discoveryDate: validDate,
      location: { latitude: 40.7128, longitude: -74.006 },
      resolvedCityKey: "new york|united states",
      shareAudience: "ALL_FRIENDS",
    },
    {
      monumentName: 42,
      confidence: 0.95,
      discoveryDate: validDate,
      location: { latitude: 51.5072, longitude: -0.1276 },
      resolvedCityKey: "london|united kingdom",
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

// --- city-resolver.ts unit tests ---

async function withMockFetch(handler, fn) {
  const originalFetch = globalThis.fetch;
  globalThis.fetch = handler;
  try {
    return await fn();
  } finally {
    globalThis.fetch = originalFetch;
  }
}

const jsonRes = (body, ok = true, status = ok ? 200 : 500) => ({ ok, status, json: async () => body });

test("extractValidCoordinates validates finite in-range coordinates and rejects invalid inputs", () => {
  const valid = [
    { latitude: 0, longitude: 0 },
    { latitude: 90, longitude: 180 },
    { latitude: -90, longitude: -180 },
    { latitude: 46.5197, longitude: 6.6323 },
    { latitude: -33.8688, longitude: 151.2093 },
  ];
  for (const coords of valid) assert.deepEqual(extractValidCoordinates(coords), coords);

  const invalid = [
    undefined, null, "46.5,6.6", 42, true, {},
    { latitude: 46.5 }, { longitude: 6.6 },
    { latitude: "46.5", longitude: "6.6" }, { latitude: null, longitude: 6.6 },
    { latitude: Number.NaN, longitude: 6.6 }, { latitude: 46.5, longitude: Number.NaN },
    { latitude: Number.POSITIVE_INFINITY, longitude: 6.6 }, { latitude: 46.5, longitude: Number.NEGATIVE_INFINITY },
    { latitude: -90.0001, longitude: 0 }, { latitude: 90.0001, longitude: 0 },
    { latitude: 0, longitude: -180.0001 }, { latitude: 0, longitude: 180.0001 },
  ];
  for (const value of invalid) {
    assert.equal(extractValidCoordinates(value), null, `expected null for ${String(value)}`);
  }
});

test("coarsenCoordinates rounds to 3 decimals and normalizes -0 to 0", () => {
  for (const [input, expected] of [
    [{ latitude: 46.5197, longitude: 6.6323 }, { latitude: 46.52, longitude: 6.632 }],
    [{ latitude: -33.8688, longitude: -151.2093 }, { latitude: -33.869, longitude: -151.209 }],
  ]) {
    assert.deepEqual(coarsenCoordinates(input), expected);
  }
  const nearZero = coarsenCoordinates({ latitude: -0.0001, longitude: -0 });
  assert.equal(Object.is(nearZero.latitude, 0), true);
  assert.equal(Object.is(nearZero.longitude, 0), true);
});

test("normalizeCityKey trims, lowercases, formats city|country, and rejects blank city", () => {
  for (const [city, country, expected] of [
    ["  Lausanne ", " Switzerland  ", "lausanne|switzerland"],
    ["PARIS", "france", "paris|france"],
    ["  Tokyo ", "", "tokyo"],
    ["  Tokyo ", "   ", "tokyo"],
    ["", "Switzerland", null],
    ["   \t ", "Switzerland", null],
    ["   ", "", null],
  ]) {
    assert.equal(normalizeCityKey(city, country), expected);
  }
});

test("nominatimCityLookup sends User-Agent and accept-language=en and resolves address fallback precedence", async () => {
  const cases = [
    [{ city: "Lausanne", town: "IgnoredTown", village: "IgnoredVillage", country: "Switzerland" }, { city: "Lausanne", country: "Switzerland" }],
    [{ city: "   ", town: "Morges", village: "IgnoredVillage", country: "Switzerland" }, { city: "Morges", country: "Switzerland" }],
    [{ city: "", town: null, village: "Saint-Sulpice", municipality: "IgnoredMuni", country: "Switzerland" }, { city: "Saint-Sulpice", country: "Switzerland" }],
    [{ municipality: "Ecublens", county: "IgnoredCounty", country: "Switzerland" }, { city: "Ecublens", country: "Switzerland" }],
    [{ county: "Ouest lausannois", country: "Switzerland" }, { city: "Ouest lausannois", country: "Switzerland" }],
    [{ city: "Singapore", country: 123 }, { city: "Singapore", country: "" }],
  ];
  const requests = [];
  for (const [address, expected] of cases) {
    const got = await withMockFetch(
      async (url, init) => {
        requests.push({ url: new URL(url.toString()), init });
        return jsonRes({ address });
      },
      () => nominatimCityLookup({ latitude: 46.52, longitude: 6.632 }),
    );
    assert.deepEqual(got, expected);
  }

  assert.equal(requests.length, cases.length);
  const { url, init } = requests[0];
  assert.equal(url.origin + url.pathname, "https://nominatim.openstreetmap.org/reverse");
  for (const [k, v] of [["format", "jsonv2"], ["lat", "46.52"], ["lon", "6.632"], ["zoom", "10"], ["accept-language", "en"]]) {
    assert.equal(url.searchParams.get(k), v);
  }
  assert.equal(init?.headers?.["User-Agent"], "RoamAndroid/1.0");
  assert.ok(init?.signal instanceof AbortSignal);
});

test("nominatimCityLookup throws TransientCityLookupError on transient failures and returns null on permanent ones", async () => {
  const coords = { latitude: 46.52, longitude: 6.632 };
  const transientHandlers = [
    async () => jsonRes({ address: { city: "Lausanne", country: "Switzerland" } }, false, 429),
    async () => jsonRes({}, false, 500),
    async () => jsonRes({}, false, 503),
    async () => { throw new TypeError("fetch failed"); },
    async () => { throw new DOMException("Timed out", "TimeoutError"); },
    async () => { throw new DOMException("Aborted", "AbortError"); },
    async () => ({ ok: true, status: 200, json: async () => { throw new DOMException("Body aborted", "AbortError"); } }),
  ];
  for (const handler of transientHandlers) {
    await assert.rejects(
      withMockFetch(handler, () => nominatimCityLookup(coords)),
      TransientCityLookupError,
    );
  }

  const permanentNullHandlers = [
    async () => jsonRes({}, false, 400),
    async () => jsonRes({}, false, 404),
    async () => ({ ok: true, status: 200, json: async () => { throw new SyntaxError("Bad JSON"); } }),
    async () => jsonRes(null),
    async () => jsonRes({ address: null }),
    async () => jsonRes({}),
  ];
  for (const handler of permanentNullHandlers) {
    assert.equal(await withMockFetch(handler, () => nominatimCityLookup(coords)), null);
  }
});

test("resolveCityKey coarsens coordinates, propagates TransientCityLookupError, and maps other failures to null", async () => {
  const seenCoords = [];
  assert.equal(
    await resolveCityKey({ latitude: 46.5197, longitude: 6.6323 }, async (coords) => {
      seenCoords.push(coords);
      return { city: " Lausanne ", country: " Switzerland " };
    }),
    "lausanne|switzerland",
  );
  assert.deepEqual(seenCoords, [{ latitude: 46.52, longitude: 6.632 }]);

  let calledForInvalid = false;
  assert.equal(
    await resolveCityKey({ latitude: 95, longitude: 6.6 }, async () => {
      calledForInvalid = true;
      return { city: "Lausanne", country: "Switzerland" };
    }),
    null,
  );
  assert.equal(calledForInvalid, false);

  await assert.rejects(
    resolveCityKey({ latitude: 46.52, longitude: 6.632 }, async () => {
      throw new TransientCityLookupError("upstream 503");
    }),
    TransientCityLookupError,
  );

  const nullLookups = [
    async () => null,
    async () => ({ city: "   ", country: "Switzerland" }),
    async () => { throw new Error("lookup boom"); },
  ];
  for (const lookup of nullLookups) {
    assert.equal(await resolveCityKey({ latitude: 46.52, longitude: 6.632 }, lookup), null);
  }
});

test("createRateLimitedLookup enforces spacing, serializes concurrent calls, and recovers from errors", async () => {
  let time = 10_000;
  const sleeps = [];
  const starts = [];
  const limited = createRateLimitedLookup(
    async (coords) => {
      starts.push(time);
      if (coords.latitude === 0) throw new TransientCityLookupError("rate limited");
      return { city: `City-${coords.latitude}`, country: "CH" };
    },
    1100,
    {
      now: () => time,
      sleep: async (ms) => {
        sleeps.push(ms);
        time += ms;
      },
    },
  );

  assert.deepEqual(await limited({ latitude: 1, longitude: 1 }), { city: "City-1", country: "CH" });
  assert.deepEqual(sleeps, []);
  time += 300;
  assert.deepEqual(await limited({ latitude: 2, longitude: 2 }), { city: "City-2", country: "CH" });
  assert.deepEqual(sleeps, [800]);

  const [r3, r4, r5] = await Promise.allSettled([
    limited({ latitude: 0, longitude: 0 }),
    limited({ latitude: 3, longitude: 3 }),
    limited({ latitude: 4, longitude: 4 }),
  ]);
  assert.equal(r3.status, "rejected");
  assert.ok(r3.reason instanceof TransientCityLookupError);
  assert.equal(r4.status, "fulfilled");
  assert.deepEqual(r4.value, { city: "City-3", country: "CH" });
  assert.equal(r5.status, "fulfilled");
  assert.deepEqual(r5.value, { city: "City-4", country: "CH" });
  assert.deepEqual(sleeps, [800, 1100, 1100, 1100]);
  for (let i = 1; i < starts.length; i += 1) {
    assert.ok(starts[i] - starts[i - 1] >= 1100, `gap ${starts[i] - starts[i - 1]} < 1100`);
  }
});

test("processGuideCityWrite short-circuits on deletion, unchanged settled coords, and absent coords", async () => {
  let lookupCalls = 0;
  const stubLookup = async () => { lookupCalls += 1; return { city: "Lausanne", country: "Switzerland" }; };
  const failDb = { collection() { throw new Error("Firestore should not be touched on a no-op write"); } };
  const settled = { location: { latitude: 46.52, longitude: 6.632 }, resolvedCityKey: "lausanne|switzerland" };

  for (const [before, after] of [
    [settled, undefined],
    [settled, { ...settled, isFavorite: true }],
    [{ monumentName: "No Location" }, { monumentName: "No Location", isFavorite: true }],
  ]) {
    await processGuideCityWrite("owner-1", "guide-1", before, after, failDb, stubLookup);
  }
  assert.equal(lookupCalls, 0);
});
