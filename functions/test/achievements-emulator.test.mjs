/*
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 * Co-authored-by: Mistral Vibe <vibe@mistral.ai>
 */

import assert from "node:assert/strict";
import test, { beforeEach } from "node:test";
import { randomUUID } from "node:crypto";
import { getApps, initializeApp } from "firebase-admin/app";
import { Timestamp, getFirestore } from "firebase-admin/firestore";
import {
  backfillResolvedCityKeysForUser,
  unlockAchievement,
  unlockAchievementForUser,
} from "../lib/achievements.js";
import { TransientCityLookupError } from "../lib/city-resolver.js";
import { backfillResolvedCityKeys, processGuideCityWrite } from "../lib/index.js";

const projectId = process.env.GCLOUD_PROJECT || "demo-roam-functions";
const app = getApps()[0] ?? initializeApp({ projectId });
const firestore = getFirestore(app);

async function clearCityGeocodeCache() {
  const snap = await firestore.collection("cityGeocodeCache").get();
  await Promise.all(snap.docs.map((doc) => doc.ref.delete()));
}
beforeEach(clearCityGeocodeCache);

function makeValidGuide(overrides = {}) {
  return {
    monumentName: "Eiffel Tower",
    confidence: 0.95,
    discoveryDate: Timestamp.now(),
    shareAudience: "NONE",
    ...overrides,
  };
}

async function seedSavedGuides(uid, guides) {
  const collection = firestore.collection("users").doc(uid).collection("savedGuides");
  await Promise.all(guides.map((guide, index) => collection.doc(`guide-${index}`).set(guide)));
}

async function seedFriendship(uidA, uidB, status) {
  const participantUids = [uidA, uidB].sort();
  await firestore
    .collection("friendships")
    .doc(`${participantUids[0]}~${participantUids[1]}`)
    .set({
      participantUids,
      requesterUid: uidA,
      recipientUid: uidB,
      status,
    });
}

async function expectHttpsError(promise, expectedCode) {
  await assert.rejects(
    promise,
    (error) =>
      error instanceof Error &&
      error.constructor?.name === "HttpsError" &&
      error.code === expectedCode,
    `Expected HttpsError with code '${expectedCode}'`,
  );
}

/**
 * Deterministic offline reverse-geocoding stub keyed by coarsened `"lat,lon"` strings.
 * Records every lookup call and throws on unexpected coordinates so tests never touch Nominatim.
 */
function makeStubCityLookup(mapping) {
  const calls = [];
  const lookup = async (coords) => {
    const key = `${coords.latitude},${coords.longitude}`;
    calls.push({ ...coords, key });
    if (!Object.prototype.hasOwnProperty.call(mapping, key)) {
      throw new Error(`Unexpected coordinates in stubCityLookup: ${key}`);
    }
    return mapping[key];
  };
  return { lookup, calls };
}

test("rejects unknown achievement ID with invalid-argument", async () => {
  const uid = `ach-${randomUUID()}`;
  await expectHttpsError(
    unlockAchievementForUser(uid, "unknown_badge", firestore),
    "invalid-argument",
  );
});

test("rejects unearned guide and friend achievements with failed-precondition", async () => {
  const uid = `ach-${randomUUID()}`;
  const friendUid = `ach-friend-${randomUUID()}`;

  await expectHttpsError(
    unlockAchievementForUser(uid, "first_discovery", firestore),
    "failed-precondition",
  );

  await seedSavedGuides(uid, [
    makeValidGuide({
      monumentName: "Eiffel Tower",
      location: { latitude: 48.8584, longitude: 2.2945 },
      shareAudience: "NONE",
    }),
    makeValidGuide({
      monumentName: "eiffel tower",
      location: { latitude: 48.8566, longitude: 2.3522 },
      shareAudience: "NONE",
    }),
  ]);

  await expectHttpsError(
    unlockAchievementForUser(uid, "monuments_5", firestore),
    "failed-precondition",
  );
  const { lookup: parisLookup } = makeStubCityLookup({
    "48.858,2.295": { city: "Paris", country: "France" },
    "48.857,2.352": { city: "Paris", country: "France" },
  });
  await expectHttpsError(
    unlockAchievementForUser(uid, "cities_3", firestore, parisLookup),
    "failed-precondition",
  );
  await expectHttpsError(
    unlockAchievementForUser(uid, "first_share", firestore),
    "failed-precondition",
  );

  await seedFriendship(uid, friendUid, "PENDING");
  await expectHttpsError(
    unlockAchievementForUser(uid, "first_friend", firestore),
    "failed-precondition",
  );

  const unlockedSnap = await firestore.collection("users").doc(uid).collection("achievements").get();
  assert.equal(unlockedSnap.empty, true);
});

test("unlocks earned guide achievements with server timestamp through field projections", async () => {
  const uid = `ach-${randomUUID()}`;
  const dummyPhoto = Buffer.from("fake-jpeg");
  await seedSavedGuides(uid, [
    makeValidGuide({
      monumentName: "Lausanne Cathedral",
      location: { latitude: 46.5226, longitude: 6.6356 },
      shareAudience: "SELECTED_FRIENDS",
      sharedWithUids: ["friend-1"],
      photo: dummyPhoto,
      guideText: "Long guide body that should not be required by projections.",
    }),
    makeValidGuide({
      monumentName: "Eiffel Tower",
      location: { latitude: 48.8584, longitude: 2.2945 },
      shareAudience: "NONE",
      photo: dummyPhoto,
    }),
    makeValidGuide({
      monumentName: "Colosseum",
      location: { latitude: 41.8902, longitude: 12.4922 },
      shareAudience: "NONE",
      photo: dummyPhoto,
    }),
  ]);

  const { lookup: threeCityLookup } = makeStubCityLookup({
    "46.523,6.636": { city: "Lausanne", country: "Switzerland" },
    "48.858,2.295": { city: "Paris", country: "France" },
    "41.89,12.492": { city: "Rome", country: "Italy" },
  });

  for (const achievementId of ["first_discovery", "cities_3", "first_share"]) {
    const result = await unlockAchievementForUser(uid, achievementId, firestore, threeCityLookup);
    assert.deepEqual(result, { status: "UNLOCKED" });

    const doc = await firestore
      .collection("users")
      .doc(uid)
      .collection("achievements")
      .doc(achievementId)
      .get();
    assert.equal(doc.exists, true);
    assert.equal(doc.get("id"), achievementId);
    assert.ok(doc.get("unlockedAt") instanceof Timestamp);
  }
});

test("unlocks earned friend achievement once friendship is ACCEPTED", async () => {
  const uid = `ach-${randomUUID()}`;
  const friendUid = `ach-friend-${randomUUID()}`;

  await seedFriendship(uid, friendUid, "ACCEPTED");
  const result = await unlockAchievementForUser(uid, "first_friend", firestore);
  assert.deepEqual(result, { status: "UNLOCKED" });

  const doc = await firestore
    .collection("users")
    .doc(uid)
    .collection("achievements")
    .doc("first_friend")
    .get();
  assert.equal(doc.exists, true);
  assert.equal(doc.get("id"), "first_friend");
  assert.ok(doc.get("unlockedAt") instanceof Timestamp);
});

test("is idempotent on repeat unlock and preserves original unlockedAt timestamp", async () => {
  const uid = `ach-${randomUUID()}`;
  await seedSavedGuides(uid, [makeValidGuide({ monumentName: "Eiffel Tower" })]);

  const first = await unlockAchievementForUser(uid, "first_discovery", firestore);
  assert.deepEqual(first, { status: "UNLOCKED" });

  const docRef = firestore
    .collection("users")
    .doc(uid)
    .collection("achievements")
    .doc("first_discovery");
  const firstTimestamp = (await docRef.get()).get("unlockedAt");
  assert.ok(firstTimestamp instanceof Timestamp);

  const second = await unlockAchievementForUser(uid, "first_discovery", firestore);
  assert.deepEqual(second, { status: "ALREADY_UNLOCKED" });

  const secondTimestamp = (await docRef.get()).get("unlockedAt");
  assert.ok(secondTimestamp instanceof Timestamp);
  assert.equal(secondTimestamp.isEqual(firstTimestamp), true);
});

test("rejects unlock with failed-precondition when account deletion lock exists", async () => {
  const uid = `ach-${randomUUID()}`;
  await seedSavedGuides(uid, [makeValidGuide({ monumentName: "Eiffel Tower" })]);
  await firestore.collection("accountDeletionLocks").doc(uid).set({ createdAt: new Date() });

  await expectHttpsError(
    unlockAchievementForUser(uid, "first_discovery", firestore),
    "failed-precondition",
  );

  const doc = await firestore
    .collection("users")
    .doc(uid)
    .collection("achievements")
    .doc("first_discovery")
    .get();
  assert.equal(doc.exists, false);
});

test("rejects empty and incomplete savedGuides documents for first_discovery", async () => {
  const uid = `ach-${randomUUID()}`;
  await seedSavedGuides(uid, [
    {},
    { monumentName: "Eiffel Tower", discoveryDate: Timestamp.now() },
    { monumentName: "Eiffel Tower", confidence: 0.95 },
    { confidence: 0.95, discoveryDate: Timestamp.now() },
    { monumentName: "   ", confidence: 0.95, discoveryDate: Timestamp.now() },
  ]);

  await expectHttpsError(
    unlockAchievementForUser(uid, "first_discovery", firestore),
    "failed-precondition",
  );

  const unlockedSnap = await firestore.collection("users").doc(uid).collection("achievements").get();
  assert.equal(unlockedSnap.empty, true);
});

test("rejects invalid share settings for first_share", async () => {
  const uid = `ach-${randomUUID()}`;
  await seedSavedGuides(uid, [
    makeValidGuide({
      monumentName: "Eiffel Tower",
      shareAudience: "SELECTED_FRIENDS",
      sharedWithUids: [],
    }),
    makeValidGuide({
      monumentName: "Lausanne Cathedral",
      shareAudience: "SELECTED_FRIENDS",
      sharedWithUids: [uid],
    }),
    makeValidGuide({
      monumentName: "Colosseum",
      shareAudience: "PUBLIC",
      sharedWithUids: ["friend-1"],
    }),
  ]);

  await expectHttpsError(
    unlockAchievementForUser(uid, "first_share", firestore),
    "failed-precondition",
  );

  const unlockedSnap = await firestore.collection("users").doc(uid).collection("achievements").get();
  assert.equal(unlockedSnap.empty, true);
});

test("unlockAchievement callable unlocks for an expectedUid matching the authenticated caller", async () => {
  const uid = `ach-${randomUUID()}`;
  await seedSavedGuides(uid, [makeValidGuide({ monumentName: "Eiffel Tower" })]);

  const result = await unlockAchievement.run({
    auth: { uid },
    data: { achievementId: "first_discovery", expectedUid: uid },
  });
  assert.deepEqual(result, { status: "UNLOCKED" });

  const doc = await firestore
    .collection("users")
    .doc(uid)
    .collection("achievements")
    .doc("first_discovery")
    .get();
  assert.equal(doc.exists, true);
});

test("unlockAchievement callable rejects a mismatched expectedUid without writing", async () => {
  const uid = `ach-${randomUUID()}`;
  await seedSavedGuides(uid, [makeValidGuide({ monumentName: "Eiffel Tower" })]);

  await expectHttpsError(
    unlockAchievement.run({
      auth: { uid },
      data: { achievementId: "first_discovery", expectedUid: "someone-else" },
    }),
    "unauthenticated",
  );

  const doc = await firestore
    .collection("users")
    .doc(uid)
    .collection("achievements")
    .doc("first_discovery")
    .get();
  assert.equal(doc.exists, false);
});

test("unlockAchievement callable still unlocks when expectedUid is omitted", async () => {
  const uid = `ach-${randomUUID()}`;
  await seedSavedGuides(uid, [makeValidGuide({ monumentName: "Eiffel Tower" })]);

  const result = await unlockAchievement.run({
    auth: { uid },
    data: { achievementId: "first_discovery" },
  });
  assert.deepEqual(result, { status: "UNLOCKED" });

  const doc = await firestore
    .collection("users")
    .doc(uid)
    .collection("achievements")
    .doc("first_discovery")
    .get();
  assert.equal(doc.exists, true);
});

const loc = (latitude, longitude) => ({ latitude, longitude });
const achievementExists = async (uid, id) =>
  (await firestore.collection("users").doc(uid).collection("achievements").doc(id).get()).exists;

test("cities_3 unlocks for 3 distinct cities inside the same 0.2 degree cell", async () => {
  const uid = `ach-${randomUUID()}`;
  const [lausanne, morges, renens] = [loc(46.5197, 6.595), loc(46.5113, 6.4985), loc(46.5359, 6.5881)];
  for (const c of [morges, renens]) {
    assert.equal(Math.floor(lausanne.latitude / 0.2), Math.floor(c.latitude / 0.2));
    assert.equal(Math.floor(lausanne.longitude / 0.2), Math.floor(c.longitude / 0.2));
  }

  await seedSavedGuides(uid, [
    makeValidGuide({ monumentName: "Vidy Roman Ruins", location: lausanne }),
    makeValidGuide({ monumentName: "Morges Castle", location: morges }),
    makeValidGuide({ monumentName: "Renens Town Hall", location: renens }),
  ]);
  const { lookup } = makeStubCityLookup({
    "46.52,6.595": { city: "Lausanne", country: "Switzerland" },
    "46.511,6.499": { city: "Morges", country: "Switzerland" },
    "46.536,6.588": { city: "Renens", country: "Switzerland" },
  });

  assert.deepEqual(await unlockAchievementForUser(uid, "cities_3", firestore, lookup), { status: "UNLOCKED" });
  assert.equal(await achievementExists(uid, "cities_3"), true);
});

test("cities_3 stays locked for 3 monuments in the same resolved city across distant coordinates", async () => {
  const uid = `ach-${randomUUID()}`;
  await seedSavedGuides(uid, [
    makeValidGuide({ monumentName: "Eiffel Tower", location: loc(48.8584, 2.2945) }),
    makeValidGuide({ monumentName: "Sacre-Coeur", location: loc(48.8867, 2.3431) }),
    makeValidGuide({ monumentName: "Chateau de Vincennes", location: loc(48.8428, 2.4358) }),
  ]);
  const paris = { city: "Paris", country: "France" };
  const { lookup } = makeStubCityLookup({ "48.858,2.295": paris, "48.887,2.343": paris, "48.843,2.436": paris });

  await expectHttpsError(unlockAchievementForUser(uid, "cities_3", firestore, lookup), "failed-precondition");
  assert.equal(await achievementExists(uid, "cities_3"), false);
});

test("cities_3 backfills legacy guides and deduplicates lookups by coarsened coordinates", async () => {
  const uid = `ach-${randomUUID()}`;
  await seedSavedGuides(uid, [
    // Two distinct guides that coarsen to the exact same 3-decimal point (46.52, 6.632)
    makeValidGuide({ monumentName: "Lausanne Cathedral", location: loc(46.51971, 6.63231) }),
    makeValidGuide({ monumentName: "Palais de Rumine", location: loc(46.51974, 6.63234) }),
    makeValidGuide({ monumentName: "Morges Castle", location: loc(46.5113, 6.4985) }),
    makeValidGuide({ monumentName: "Renens Town Hall", location: loc(46.5359, 6.5881) }),
  ]);
  const { lookup, calls } = makeStubCityLookup({
    "46.52,6.632": { city: "Lausanne", country: "Switzerland" },
    "46.511,6.499": { city: "Morges", country: "Switzerland" },
    "46.536,6.588": { city: "Renens", country: "Switzerland" },
  });

  assert.deepEqual(await unlockAchievementForUser(uid, "cities_3", firestore, lookup), { status: "UNLOCKED" });
  assert.equal(calls.length, 3, "Shared coarsened coordinates must trigger only one lookup");

  const snap = await firestore.collection("users").doc(uid).collection("savedGuides").get();
  assert.deepEqual(
    Object.fromEntries(snap.docs.map((doc) => [doc.id, doc.get("resolvedCityKey")])),
    {
      "guide-0": "lausanne|switzerland",
      "guide-1": "lausanne|switzerland",
      "guide-2": "morges|switzerland",
      "guide-3": "renens|switzerland",
    },
  );
});

test("cities_3 skips lookup for pre-resolved guides and ignores invalid guides", async () => {
  const uid = `ach-${randomUUID()}`;
  await seedSavedGuides(uid, [
    makeValidGuide({ monumentName: "Lausanne Cathedral", location: loc(46.5226, 6.6356), resolvedCityKey: "lausanne|switzerland" }),
    makeValidGuide({ monumentName: "Morges Castle", location: loc(46.5113, 6.4985), resolvedCityKey: "morges|switzerland" }),
    // Invalid guides (missing monumentName, missing discoveryDate, confidence > 1) must be ignored
    { confidence: 0.95, discoveryDate: Timestamp.now(), location: loc(46.948, 7.4474) },
    { monumentName: "Zurich Grossmunster", confidence: 0.95, location: loc(47.3701, 8.5441) },
    { monumentName: "Geneva Jet d'Eau", confidence: 1.5, discoveryDate: Timestamp.now(), location: loc(46.2074, 6.1559) },
  ]);

  const { lookup, calls } = makeStubCityLookup({});
  await expectHttpsError(unlockAchievementForUser(uid, "cities_3", firestore, lookup), "failed-precondition");
  assert.equal(calls.length, 0);

  await firestore.collection("users").doc(uid).collection("savedGuides").doc("guide-5").set(
    makeValidGuide({ monumentName: "Renens Town Hall", location: loc(46.5359, 6.5881), resolvedCityKey: "renens|switzerland" }),
  );
  assert.deepEqual(await unlockAchievementForUser(uid, "cities_3", firestore, lookup), { status: "UNLOCKED" });
  assert.equal(calls.length, 0);
});

test("processGuideCityWrite writes, updates, clears, and no-ops resolvedCityKey in Firestore", async () => {
  const uid = `city-trigger-${randomUUID()}`;
  const guideId = "guide-0";
  const guideRef = firestore.collection("users").doc(uid).collection("savedGuides").doc(guideId);
  const { lookup, calls } = makeStubCityLookup({
    "46.52,6.632": { city: "Lausanne", country: "Switzerland" },
    "48.858,2.295": { city: "Paris", country: "France" },
    "0,0": null,
  });

  async function writeAndTrigger(before, after, persist = true) {
    if (persist) await guideRef.set(after);
    await processGuideCityWrite(uid, guideId, before, after, firestore, lookup);
    return (await guideRef.get()).data();
  }

  // 1. Creation writes resolvedCityKey; 2. Unchanged location + populated key is a no-op
  const created = makeValidGuide({ monumentName: "Lausanne Cathedral", location: loc(46.5197, 6.6323) });
  const settled = await writeAndTrigger(undefined, created);
  assert.equal(settled.resolvedCityKey, "lausanne|switzerland");
  assert.equal(calls.length, 1);

  await writeAndTrigger(settled, { ...settled, isFavorite: true }, false);
  assert.equal(calls.length, 1);

  // 3. Changing location updates resolvedCityKey; 4. Clearing location deletes resolvedCityKey
  const paris = await writeAndTrigger(settled, { ...settled, location: loc(48.8584, 2.2945) });
  assert.equal(paris.resolvedCityKey, "paris|france");
  assert.equal(calls.length, 2);

  const { location: _removed, ...withoutLocation } = paris;
  const cleared = await writeAndTrigger(paris, withoutLocation);
  assert.equal(cleared.resolvedCityKey, undefined);
  assert.equal(calls.length, 2);

  // 5. Unresolvable lookup (null) deletes an existing resolvedCityKey
  const nullIsland = { ...makeValidGuide({ monumentName: "Null Island", location: loc(0, 0) }), resolvedCityKey: "paris|france" };
  const unresolved = await writeAndTrigger(paris, nullIsland);
  assert.equal(unresolved.resolvedCityKey, undefined);
  assert.equal(calls.length, 3);
});

test("cityGeocodeCache shares resolved keys across users and never caches TransientCityLookupError", async () => {
  const [uid1, uid2] = [`cache-${randomUUID()}`, `cache-${randomUUID()}`];
  const g1 = makeValidGuide({ monumentName: "Cathedral", location: loc(46.51971, 6.63231) });
  const g2 = makeValidGuide({ monumentName: "Museum", location: loc(46.51974, 6.63234) });
  await Promise.all([seedSavedGuides(uid1, [g1]), seedSavedGuides(uid2, [g2])]);

  let failOnce = true;
  let calls = 0;
  const flakyLookup = async () => {
    calls += 1;
    if (failOnce) { failOnce = false; throw new TransientCityLookupError("HTTP 429"); }
    return { city: "Lausanne", country: "Switzerland" };
  };

  await processGuideCityWrite(uid1, "guide-0", undefined, g1, firestore, flakyLookup);
  assert.equal((await firestore.collection("cityGeocodeCache").doc("46.52_6.632").get()).exists, false);

  await processGuideCityWrite(uid1, "guide-0", undefined, g1, firestore, flakyLookup);
  assert.equal((await firestore.collection("cityGeocodeCache").doc("46.52_6.632").get()).get("resolvedCityKey"), "lausanne|switzerland");
  assert.equal(calls, 2);

  await processGuideCityWrite(uid2, "guide-0", undefined, g2, firestore, flakyLookup);
  assert.equal(calls, 2);
  const g2Snap = await firestore.collection("users").doc(uid2).collection("savedGuides").doc("guide-0").get();
  assert.equal(g2Snap.get("resolvedCityKey"), "lausanne|switzerland");
});

test("cities_3 short-circuits once target is met and maps transient lookup errors to unavailable", async () => {
  const uidPre = `early-pre-${randomUUID()}`;
  await seedSavedGuides(uidPre, [
    makeValidGuide({ monumentName: "A", location: loc(46.52, 6.632), resolvedCityKey: "lausanne|switzerland" }),
    makeValidGuide({ monumentName: "B", location: loc(48.858, 2.295), resolvedCityKey: "paris|france" }),
    makeValidGuide({ monumentName: "C", location: loc(41.89, 12.492), resolvedCityKey: "rome|italy" }),
    makeValidGuide({ monumentName: "D", location: loc(51.507, -0.128) }),
  ]);
  const { lookup: emptyLookup, calls: preCalls } = makeStubCityLookup({});
  assert.deepEqual(await unlockAchievementForUser(uidPre, "cities_3", firestore, emptyLookup), { status: "UNLOCKED" });
  assert.equal(preCalls.length, 0);

  const uidFive = `early-five-${randomUUID()}`;
  const cities = [
    [loc(46.52, 6.632), "46.52,6.632", { city: "Lausanne", country: "Switzerland" }],
    [loc(48.858, 2.295), "48.858,2.295", { city: "Paris", country: "France" }],
    [loc(41.89, 12.492), "41.89,12.492", { city: "Rome", country: "Italy" }],
    [loc(51.507, -0.128), "51.507,-0.128", { city: "London", country: "UK" }],
    [loc(35.676, 139.65), "35.676,139.65", { city: "Tokyo", country: "Japan" }],
  ];
  await seedSavedGuides(uidFive, cities.map(([location], i) => makeValidGuide({ monumentName: `M${i}`, location })));
  const { lookup: fiveLookup, calls: fiveCalls } = makeStubCityLookup(Object.fromEntries(cities.map(([, k, v]) => [k, v])));
  assert.deepEqual(await unlockAchievementForUser(uidFive, "cities_3", firestore, fiveLookup), { status: "UNLOCKED" });
  assert.equal(fiveCalls.length, 3);

  await clearCityGeocodeCache();
  const uidErr = `early-err-${randomUUID()}`;
  await seedSavedGuides(uidErr, [
    makeValidGuide({ monumentName: "A", location: loc(46.52, 6.632), resolvedCityKey: "lausanne|switzerland" }),
    makeValidGuide({ monumentName: "B", location: loc(48.858, 2.295) }),
    makeValidGuide({ monumentName: "C", location: loc(41.89, 12.492) }),
  ]);
  await expectHttpsError(
    unlockAchievementForUser(uidErr, "cities_3", firestore, async () => { throw new TransientCityLookupError("HTTP 503"); }),
    "unavailable",
  );
  assert.equal(await achievementExists(uidErr, "cities_3"), false);
});

test("processGuideCityWrite blocks stale writes on concurrent location races and preserves key on transient errors", async () => {
  const uid = `race-${randomUUID()}`;
  const col = firestore.collection("users").doc(uid).collection("savedGuides");
  const initialLoc = loc(46.5197, 6.6323);

  for (const [label, mutate, verify] of [
    ["cleared", (ref) => ref.update({ location: null }), (s) => assert.equal(s.get("resolvedCityKey"), undefined)],
    ["changed", (ref) => ref.update({ location: loc(48.8584, 2.2945) }), (s) => assert.equal(s.get("resolvedCityKey"), undefined)],
    ["deleted", (ref) => ref.delete(), (s) => assert.equal(s.exists, false)],
  ]) {
    await clearCityGeocodeCache();
    const ref = col.doc(`race-${label}`);
    const created = makeValidGuide({ monumentName: label, location: initialLoc });
    await ref.set(created);
    await processGuideCityWrite(uid, `race-${label}`, undefined, created, firestore, async () => {
      await mutate(ref);
      return { city: "Lausanne", country: "Switzerland" };
    });
    verify(await ref.get());
  }

  const preserveRef = col.doc("preserve");
  const existing = makeValidGuide({ monumentName: "Moved", location: loc(48.8584, 2.2945), resolvedCityKey: "lausanne|switzerland" });
  await preserveRef.set(existing);
  await processGuideCityWrite(uid, "preserve", { location: initialLoc }, existing, firestore, async () => {
    throw new TransientCityLookupError("timeout");
  });
  assert.equal((await preserveRef.get()).get("resolvedCityKey"), "lausanne|switzerland");
});

test("backfillResolvedCityKeysForUser validates guards, backfills below target, caps maxLookups, and breaks on transient errors", async () => {
  assert.equal(typeof backfillResolvedCityKeys, "function");
  await expectHttpsError(backfillResolvedCityKeysForUser("bad/uid", firestore), "invalid-argument");

  const lockedUid = `bf-lock-${randomUUID()}`;
  await firestore.collection("accountDeletionLocks").doc(lockedUid).set({ createdAt: new Date() });
  await expectHttpsError(
    backfillResolvedCityKeysForUser(lockedUid, firestore),
    "failed-precondition",
  );

  // Backfills 2 unresolved guides (< 3 cities) while skipping already-resolved and locationless guides.
  const uid = `bf-${randomUUID()}`;
  await seedSavedGuides(uid, [
    makeValidGuide({ monumentName: "A", location: loc(46.5197, 6.6323) }),
    makeValidGuide({ monumentName: "B", location: loc(46.5113, 6.4985) }),
    makeValidGuide({ monumentName: "C", location: loc(48.8584, 2.2945), resolvedCityKey: "paris|france" }),
    makeValidGuide({ monumentName: "D" }),
  ]);
  const { lookup: twoLookup, calls: twoCalls } = makeStubCityLookup({
    "46.52,6.632": { city: "Lausanne", country: "Switzerland" },
    "46.511,6.499": { city: "Morges", country: "Switzerland" },
  });
  assert.deepEqual(
    await backfillResolvedCityKeysForUser(uid, firestore, twoLookup),
    { resolvedCount: 2 },
  );
  assert.equal(twoCalls.length, 2);
  const snap = await firestore.collection("users").doc(uid).collection("savedGuides").get();
  assert.deepEqual(
    Object.fromEntries(snap.docs.map((d) => [d.id, d.get("resolvedCityKey")])),
    { "guide-0": "lausanne|switzerland", "guide-1": "morges|switzerland", "guide-2": "paris|france", "guide-3": undefined },
  );

  // Respects maxLookups cap (3 unresolved guides with maxLookups=2 stops at 2).
  await clearCityGeocodeCache();
  const capUid = `bf-cap-${randomUUID()}`;
  await seedSavedGuides(capUid, [
    makeValidGuide({ monumentName: "A", location: loc(46.52, 6.632) }),
    makeValidGuide({ monumentName: "B", location: loc(48.858, 2.295) }),
    makeValidGuide({ monumentName: "C", location: loc(41.89, 12.492) }),
  ]);
  const { lookup: capLookup, calls: capCalls } = makeStubCityLookup({
    "46.52,6.632": { city: "Lausanne", country: "Switzerland" },
    "48.858,2.295": { city: "Paris", country: "France" },
    "41.89,12.492": { city: "Rome", country: "Italy" },
  });
  assert.deepEqual(
    await backfillResolvedCityKeysForUser(capUid, firestore, capLookup, 2),
    { resolvedCount: 2 },
  );
  assert.equal(capCalls.length, 2);

  // Breaks early on TransientCityLookupError and returns partial resolvedCount without throwing.
  await clearCityGeocodeCache();
  const errUid = `bf-err-${randomUUID()}`;
  await seedSavedGuides(errUid, [
    makeValidGuide({ monumentName: "A", location: loc(46.52, 6.632) }),
    makeValidGuide({ monumentName: "B", location: loc(48.858, 2.295) }),
    makeValidGuide({ monumentName: "C", location: loc(41.89, 12.492) }),
  ]);
  let errCalls = 0;
  const partialLookup = async () => {
    errCalls += 1;
    if (errCalls === 1) return { city: "Lausanne", country: "Switzerland" };
    throw new TransientCityLookupError("HTTP 503");
  };
  assert.deepEqual(
    await backfillResolvedCityKeysForUser(errUid, firestore, partialLookup),
    { resolvedCount: 1 },
  );
  assert.equal(errCalls, 2);
});
