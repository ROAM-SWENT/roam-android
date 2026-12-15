/*
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 * Co-authored-by: Mistral Vibe <vibe@mistral.ai>
 */

import assert from "node:assert/strict";
import test from "node:test";
import { randomUUID } from "node:crypto";
import { getApps, initializeApp } from "firebase-admin/app";
import { Timestamp, getFirestore } from "firebase-admin/firestore";
import { unlockAchievement, unlockAchievementForUser } from "../lib/achievements.js";
import { processGuideCityWrite } from "../lib/index.js";

const projectId = process.env.GCLOUD_PROJECT || "demo-roam-functions";
const app = getApps()[0] ?? initializeApp({ projectId });
const firestore = getFirestore(app);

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

test("cities_3 unlocks for 3 distinct cities inside the same 0.2 degree cell", async () => {
  const uid = `ach-${randomUUID()}`;
  // All three coordinates fall in the same 0.2° cell: floor(lat/0.2)=232, floor(lng/0.2)=32.
  const lausanne = { latitude: 46.5197, longitude: 6.595 };
  const morges = { latitude: 46.5113, longitude: 6.4985 };
  const renens = { latitude: 46.5359, longitude: 6.5881 };
  assert.equal(Math.floor(lausanne.latitude / 0.2), Math.floor(morges.latitude / 0.2));
  assert.equal(Math.floor(lausanne.latitude / 0.2), Math.floor(renens.latitude / 0.2));
  assert.equal(Math.floor(lausanne.longitude / 0.2), Math.floor(morges.longitude / 0.2));
  assert.equal(Math.floor(lausanne.longitude / 0.2), Math.floor(renens.longitude / 0.2));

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

  const result = await unlockAchievementForUser(uid, "cities_3", firestore, lookup);
  assert.deepEqual(result, { status: "UNLOCKED" });

  const achievementDoc = await firestore
    .collection("users")
    .doc(uid)
    .collection("achievements")
    .doc("cities_3")
    .get();
  assert.equal(achievementDoc.exists, true);
});

test("cities_3 stays locked for 3 monuments in the same resolved city across distant coordinates", async () => {
  const uid = `ach-${randomUUID()}`;
  await seedSavedGuides(uid, [
    makeValidGuide({
      monumentName: "Eiffel Tower",
      location: { latitude: 48.8584, longitude: 2.2945 },
    }),
    makeValidGuide({
      monumentName: "Sacre-Coeur",
      location: { latitude: 48.8867, longitude: 2.3431 },
    }),
    makeValidGuide({
      monumentName: "Chateau de Vincennes",
      location: { latitude: 48.8428, longitude: 2.4358 },
    }),
  ]);

  const { lookup } = makeStubCityLookup({
    "48.858,2.295": { city: "Paris", country: "France" },
    "48.887,2.343": { city: "Paris", country: "France" },
    "48.843,2.436": { city: "Paris", country: "France" },
  });

  await expectHttpsError(
    unlockAchievementForUser(uid, "cities_3", firestore, lookup),
    "failed-precondition",
  );

  const achievementDoc = await firestore
    .collection("users")
    .doc(uid)
    .collection("achievements")
    .doc("cities_3")
    .get();
  assert.equal(achievementDoc.exists, false);
});

test("cities_3 backfills legacy guides and deduplicates lookups by coarsened coordinates", async () => {
  const uid = `ach-${randomUUID()}`;
  await seedSavedGuides(uid, [
    // Two distinct guides that coarsen to the exact same 3-decimal point (46.52, 6.632)
    makeValidGuide({
      monumentName: "Lausanne Cathedral",
      location: { latitude: 46.51971, longitude: 6.63231 },
    }),
    makeValidGuide({
      monumentName: "Palais de Rumine",
      location: { latitude: 46.51974, longitude: 6.63234 },
    }),
    makeValidGuide({
      monumentName: "Morges Castle",
      location: { latitude: 46.5113, longitude: 6.4985 },
    }),
    makeValidGuide({
      monumentName: "Renens Town Hall",
      location: { latitude: 46.5359, longitude: 6.5881 },
    }),
  ]);

  const { lookup, calls } = makeStubCityLookup({
    "46.52,6.632": { city: "Lausanne", country: "Switzerland" },
    "46.511,6.499": { city: "Morges", country: "Switzerland" },
    "46.536,6.588": { city: "Renens", country: "Switzerland" },
  });

  const result = await unlockAchievementForUser(uid, "cities_3", firestore, lookup);
  assert.deepEqual(result, { status: "UNLOCKED" });
  assert.equal(calls.length, 3, "Shared coarsened coordinates must trigger only one lookup");

  const guidesSnap = await firestore.collection("users").doc(uid).collection("savedGuides").get();
  const keysById = Object.fromEntries(
    guidesSnap.docs.map((doc) => [doc.id, doc.get("resolvedCityKey")]),
  );
  assert.deepEqual(keysById, {
    "guide-0": "lausanne|switzerland",
    "guide-1": "lausanne|switzerland",
    "guide-2": "morges|switzerland",
    "guide-3": "renens|switzerland",
  });
});

test("cities_3 skips lookup for pre-resolved guides and ignores invalid guides", async () => {
  const uid = `ach-${randomUUID()}`;
  await seedSavedGuides(uid, [
    makeValidGuide({
      monumentName: "Lausanne Cathedral",
      location: { latitude: 46.5226, longitude: 6.6356 },
      resolvedCityKey: "lausanne|switzerland",
    }),
    makeValidGuide({
      monumentName: "Morges Castle",
      location: { latitude: 46.5113, longitude: 6.4985 },
      resolvedCityKey: "morges|switzerland",
    }),
    // Invalid guides with valid locations must neither trigger lookups nor count toward cities_3
    {
      confidence: 0.95,
      discoveryDate: Timestamp.now(),
      location: { latitude: 46.948, longitude: 7.4474 },
    },
    {
      monumentName: "Zurich Grossmunster",
      confidence: 0.95,
      location: { latitude: 47.3701, longitude: 8.5441 },
    },
    {
      monumentName: "Geneva Jet d'Eau",
      confidence: 1.5,
      discoveryDate: Timestamp.now(),
      location: { latitude: 46.2074, longitude: 6.1559 },
    },
  ]);

  const { lookup, calls } = makeStubCityLookup({});
  await expectHttpsError(
    unlockAchievementForUser(uid, "cities_3", firestore, lookup),
    "failed-precondition",
  );
  assert.equal(calls.length, 0);

  await firestore
    .collection("users")
    .doc(uid)
    .collection("savedGuides")
    .doc("guide-5")
    .set(
      makeValidGuide({
        monumentName: "Renens Town Hall",
        location: { latitude: 46.5359, longitude: 6.5881 },
        resolvedCityKey: "renens|switzerland",
      }),
    );

  const result = await unlockAchievementForUser(uid, "cities_3", firestore, lookup);
  assert.deepEqual(result, { status: "UNLOCKED" });
  assert.equal(calls.length, 0);
});

test("processGuideCityWrite writes, updates, clears, and no-ops resolvedCityKey in Firestore", async () => {
  const uid = `city-trigger-${randomUUID()}`;
  const guideId = "guide-0";
  const guideRef = firestore
    .collection("users")
    .doc(uid)
    .collection("savedGuides")
    .doc(guideId);

  const { lookup, calls } = makeStubCityLookup({
    "46.52,6.632": { city: "Lausanne", country: "Switzerland" },
    "48.858,2.295": { city: "Paris", country: "France" },
    "0,0": null,
  });

  // 1. Creation with valid location writes resolvedCityKey
  const createdData = makeValidGuide({
    monumentName: "Lausanne Cathedral",
    location: { latitude: 46.5197, longitude: 6.6323 },
  });
  await guideRef.set(createdData);
  await processGuideCityWrite(uid, guideId, undefined, createdData, firestore, lookup);

  let snap = await guideRef.get();
  assert.equal(snap.get("resolvedCityKey"), "lausanne|switzerland");
  assert.equal(calls.length, 1);

  // 2. Re-running with unchanged location and populated resolvedCityKey performs no lookup/write
  const settledData = snap.data();
  await processGuideCityWrite(
    uid,
    guideId,
    settledData,
    { ...settledData, isFavorite: true },
    firestore,
    lookup,
  );
  assert.equal(calls.length, 1);

  // 3. Changing location updates resolvedCityKey
  const movedData = {
    ...settledData,
    location: { latitude: 48.8584, longitude: 2.2945 },
  };
  await guideRef.set(movedData);
  await processGuideCityWrite(uid, guideId, settledData, movedData, firestore, lookup);

  snap = await guideRef.get();
  assert.equal(snap.get("resolvedCityKey"), "paris|france");
  assert.equal(calls.length, 2);

  // 4. Clearing location deletes resolvedCityKey
  const parisData = snap.data();
  const { location: _removed, ...clearedLocationData } = parisData;
  await guideRef.set(clearedLocationData);
  await processGuideCityWrite(uid, guideId, parisData, clearedLocationData, firestore, lookup);

  snap = await guideRef.get();
  assert.equal(snap.get("resolvedCityKey"), undefined);
  assert.equal(calls.length, 2);

  // 5. Unresolvable lookup (returning null) deletes an existing resolvedCityKey
  const seededWithKey = {
    ...makeValidGuide({
      monumentName: "Null Island",
      location: { latitude: 0, longitude: 0 },
    }),
    resolvedCityKey: "paris|france",
  };
  await guideRef.set(seededWithKey);
  await processGuideCityWrite(
    uid,
    guideId,
    parisData,
    seededWithKey,
    firestore,
    lookup,
  );

  snap = await guideRef.get();
  assert.equal(snap.get("resolvedCityKey"), undefined);
  assert.equal(calls.length, 3);
});
