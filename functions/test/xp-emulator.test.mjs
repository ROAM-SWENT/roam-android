/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

import assert from "node:assert/strict";
import test from "node:test";
import { randomUUID } from "node:crypto";
import { getApps, initializeApp } from "firebase-admin/app";
import { getFirestore } from "firebase-admin/firestore";
import {
  awardXp,
  onAchievementUnlocked,
  onMonumentDiscovered,
} from "../lib/xp.js";

const projectId = process.env.GCLOUD_PROJECT || "demo-roam-functions";
const app = getApps()[0] ?? initializeApp({ projectId });
const firestore = getFirestore(app);
const firestoreBase =
  `http://127.0.0.1:8080/v1/projects/${projectId}/databases/(default)/documents`;
const authSignUpUrl =
  "http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:signUp?key=emulator-key";

async function initializeUser(uid) {
  await firestore.collection("users").doc(uid).set({});
}

function documentName(path) {
  return `projects/${projectId}/databases/(default)/documents/${path}`;
}

function firestoreValue(value) {
  if (typeof value === "number") return { integerValue: value.toString() };
  if (typeof value === "string") return { stringValue: value };
  throw new Error(`Unsupported Firestore test value: ${value}`);
}

function encodeFields(values) {
  return Object.fromEntries(
    Object.entries(values).map(([key, value]) => [key, firestoreValue(value)]),
  );
}

async function createUser() {
  const response = await fetch(authSignUpUrl, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      email: `${randomUUID()}@example.test`,
      password: "xp-test-password",
      returnSecureToken: true,
    }),
  });
  const body = await response.json();
  assert.equal(response.ok, true, JSON.stringify(body));
  return { uid: body.localId, token: body.idToken };
}

async function firestoreRequest(path, token, options = {}) {
  return fetch(`${firestoreBase}/${path}`, {
    ...options,
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(options.body ? { "Content-Type": "application/json" } : {}),
      ...options.headers,
    },
  });
}

async function commit(token, writes) {
  return fetch(`${firestoreBase}:commit`, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${token}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ writes }),
  });
}

test("awards XP once for a repeated award ID and preserves the first amount", async () => {
  const uid = `xp-${randomUUID()}`;
  await initializeUser(uid);
  await awardXp(uid, 7, "first-award");
  await awardXp(uid, 7, "first-award");
  await awardXp(uid, 99, "first-award");

  assert.equal(
    (await firestore.collection("users").doc(uid).collection("xp").doc("state").get())
      .get("totalXp"),
    7,
  );
  assert.equal(
    (await firestore.collection("users").doc(uid).collection("xpAwards").doc("first-award").get())
      .get("amount"),
    7,
  );
});

function triggerEvent(params) {
  return {
    id: randomUUID(),
    source: "xp-test",
    specversion: "1.0",
    type: "google.cloud.firestore.document.v1.created",
    time: new Date().toISOString(),
    params,
  };
}

test("monument and achievement triggers award their configured XP once per event", async () => {
  const uid = `xp-${randomUUID()}`;
  await initializeUser(uid);
  const userReference = firestore.collection("users").doc(uid);
  const monumentId = "discovery-test";
  const achievementId = "achievement-test";

  await userReference.collection("verifiedMonuments").doc(monumentId).set({});
  const monumentEvent = triggerEvent({ ownerUid: uid, monumentId });
  await onMonumentDiscovered.run(monumentEvent);
  await onMonumentDiscovered.run(monumentEvent);

  assert.equal(
    (await userReference.collection("xp").doc("state").get()).get("totalXp"),
    20,
  );
  assert.equal(
    (await userReference.collection("xpAwards").doc(`monument_${monumentId}`).get())
      .get("amount"),
    20,
  );

  await userReference.collection("achievements").doc(achievementId).set({ id: achievementId });
  const achievementEvent = triggerEvent({ ownerUid: uid, achievementId });
  await onAchievementUnlocked.run(achievementEvent);
  await onAchievementUnlocked.run(achievementEvent);

  assert.equal(
    (await userReference.collection("xp").doc("state").get()).get("totalXp"),
    120,
  );
  assert.equal(
    (await userReference.collection("xpAwards").doc(`achievement_${achievementId}`).get())
      .get("amount"),
    100,
  );
});

test("concurrent unique awards are atomic and begin at zero without an XP document", async () => {
  const uid = `xp-${randomUUID()}`;
  await initializeUser(uid);
  await Promise.all(
    Array.from({ length: 12 }, (_, index) =>
      awardXp(uid, 1, `concurrent-${index}`),
    ),
  );

  assert.equal(
    (await firestore.collection("users").doc(uid).collection("xp").doc("state").get())
      .get("totalXp"),
    12,
  );
  assert.equal(
    (await firestore.collection("users").doc(uid).collection("xpAwards").get()).size,
    12,
  );
});

test("does not award XP when an account deletion lock exists", async () => {
  const uid = `xp-${randomUUID()}`;
  await initializeUser(uid);
  await firestore.collection("accountDeletionLocks").doc(uid).set({ createdAt: new Date() });

  await awardXp(uid, 1, "during-deletion");
  assert.equal(
    (await firestore.collection("users").doc(uid).collection("xp").doc("state").get()).exists,
    false,
  );
  assert.equal(
    (await firestore.collection("users").doc(uid).collection("xpAwards").doc("during-deletion").get())
      .exists,
    false,
  );
});

test("monument trigger acknowledges an event blocked by account deletion", async () => {
  const uid = `xp-${randomUUID()}`;
  await initializeUser(uid);
  await firestore.collection("accountDeletionLocks").doc(uid).set({ createdAt: new Date() });
  const userReference = firestore.collection("users").doc(uid);
  const monumentId = "deletion-test";

  await userReference.collection("verifiedMonuments").doc(monumentId).set({});
  await onMonumentDiscovered.run(triggerEvent({ ownerUid: uid, monumentId }));

  assert.equal((await userReference.collection("xp").doc("state").get()).exists, false);
  assert.equal(
    (await userReference.collection("xpAwards").doc(`monument_${monumentId}`).get()).exists,
    false,
  );
});

test("does not recreate XP for a missing account", async () => {
  const uid = `xp-${randomUUID()}`;

  await awardXp(uid, 1, "deleted-user");
  assert.equal(
    (await firestore.collection("users").doc(uid).collection("xp").doc("state").get()).exists,
    false,
  );
  assert.equal(
    (await firestore.collection("users").doc(uid).collection("xpAwards").doc("deleted-user").get())
      .exists,
    false,
  );
});

test("rejects an increment that would overflow the supported XP range", async () => {
  const uid = `xp-${randomUUID()}`;
  await initializeUser(uid);
  await firestore
    .collection("users")
    .doc(uid)
    .collection("xp")
    .doc("state")
    .set({ totalXp: Number.MAX_SAFE_INTEGER });

  await awardXp(uid, 1, "overflow");
  const userReference = firestore.collection("users").doc(uid);
  assert.equal(
    (await userReference.collection("xp").doc("state").get()).get("totalXp"),
    Number.MAX_SAFE_INTEGER,
  );
  assert.equal(
    (await userReference.collection("xpAwards").doc("overflow").get()).exists,
    false,
  );
});

test("Firestore rules allow owner reads but deny client writes and other-user reads", async () => {
  const owner = await createUser();
  const other = await createUser();
  const statePath = `users/${owner.uid}/xp/state`;
  await firestore.collection("users").doc(owner.uid).collection("xp").doc("state").set({
    totalXp: 23,
  });

  const ownerRead = await firestoreRequest(statePath, owner.token);
  assert.equal(ownerRead.status, 200);

  const otherRead = await firestoreRequest(statePath, other.token);
  assert.equal(otherRead.status, 403);

  const balanceWriteResponse = await commit(owner.token, [
    {
      update: {
        name: documentName(statePath),
        fields: encodeFields({ totalXp: 9999 }),
      },
    },
  ]);
  assert.equal(balanceWriteResponse.status, 403);

  const awardWriteResponse = await commit(owner.token, [
    {
      update: {
        name: documentName(`users/${owner.uid}/xpAwards/fake-award`),
        fields: encodeFields({ amount: 9999 }),
      },
    },
  ]);
  assert.equal(awardWriteResponse.status, 403);
});

test("Firestore rules allow accepted friends but deny pending and unrelated users", async () => {
  const owner = await createUser();
  const friend = await createUser();
  const stranger = await createUser();
  const statePath = `users/${owner.uid}/xp/state`;
  const pairId = [owner.uid, friend.uid].sort().join("~");
  await Promise.all([
    firestore.collection("users").doc(owner.uid).collection("xp").doc("state").set({
      totalXp: 23,
    }),
    firestore.collection("friendships").doc(pairId).set({ status: "ACCEPTED" }),
  ]);

  assert.equal((await firestoreRequest(statePath, friend.token)).status, 200);
  assert.equal((await firestoreRequest(statePath, stranger.token)).status, 403);

  await firestore.collection("friendships").doc(pairId).update({ status: "PENDING" });
  assert.equal((await firestoreRequest(statePath, friend.token)).status, 403);
});

test("Firestore rules deny XP reads when either friend has blocked the other", async () => {
  const owner = await createUser();
  const friend = await createUser();
  const statePath = `users/${owner.uid}/xp/state`;
  const pairId = [owner.uid, friend.uid].sort().join("~");
  await Promise.all([
    firestore.collection("users").doc(owner.uid).collection("xp").doc("state").set({
      totalXp: 23,
    }),
    firestore.collection("friendships").doc(pairId).set({ status: "ACCEPTED" }),
  ]);

  const ownerBlocksFriend =
    firestore.collection("users").doc(owner.uid).collection("blockedUsers").doc(friend.uid);
  await ownerBlocksFriend.set({ blockedUid: friend.uid });
  assert.equal((await firestoreRequest(statePath, friend.token)).status, 403);

  await ownerBlocksFriend.delete();
  await firestore
    .collection("users")
    .doc(friend.uid)
    .collection("blockedUsers")
    .doc(owner.uid)
    .set({ blockedUid: owner.uid });
  assert.equal((await firestoreRequest(statePath, friend.token)).status, 403);
});

test("Firestore rules deny XP reads while either account is being deleted", async () => {
  const owner = await createUser();
  const friend = await createUser();
  const statePath = `users/${owner.uid}/xp/state`;
  const pairId = [owner.uid, friend.uid].sort().join("~");
  await Promise.all([
    firestore.collection("users").doc(owner.uid).collection("xp").doc("state").set({
      totalXp: 23,
    }),
    firestore.collection("friendships").doc(pairId).set({ status: "ACCEPTED" }),
  ]);

  await firestore.collection("accountDeletionLocks").doc(owner.uid).set({
    createdAt: new Date(),
    expiresAt: new Date(Date.now() + 60_000),
  });
  assert.equal((await firestoreRequest(statePath, friend.token)).status, 403);

  await firestore.collection("accountDeletionLocks").doc(owner.uid).delete();
  await firestore.collection("accountDeletionLocks").doc(friend.uid).set({
    createdAt: new Date(),
    expiresAt: new Date(Date.now() + 60_000),
  });
  assert.equal((await firestoreRequest(statePath, friend.token)).status, 403);
});

test("Firestore rules deny XP reads while account deletion is active", async () => {
  const owner = await createUser();
  await firestore.collection("users").doc(owner.uid).collection("xp").doc("state").set({
    totalXp: 23,
  });
  await firestore.collection("accountDeletionLocks").doc(owner.uid).set({
    createdAt: new Date(),
    expiresAt: new Date(Date.now() + 60_000),
  });

  const response = await firestoreRequest(`users/${owner.uid}/xp/state`, owner.token);
  assert.equal(response.status, 403);
});

test("recursive deletion of the private user document removes XP state and awards", async () => {
  const uid = `xp-${randomUUID()}`;
  const userReference = firestore.collection("users").doc(uid);
  await Promise.all([
    userReference.collection("xp").doc("state").set({ totalXp: 9 }),
    userReference.collection("xpAwards").doc("award").set({ amount: 9 }),
  ]);

  await firestore.recursiveDelete(userReference);

  assert.equal((await userReference.collection("xp").doc("state").get()).exists, false);
  assert.equal((await userReference.collection("xpAwards").doc("award").get()).exists, false);
});
