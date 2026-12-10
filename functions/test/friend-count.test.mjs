/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

import assert from "node:assert/strict";
import test from "node:test";
import { Timestamp } from "firebase-admin/firestore";
import { acceptedFriendCountForViewer, getAcceptedFriendCount } from "../lib/friend-count.js";

function fakeFirestore(documents = {}) {
  const reads = [];
  const document = (path) => ({
    get: async () => {
      reads.push(path);
      const fields = documents[path] ?? {};
      return {
        exists: Object.hasOwn(documents, path),
        get: (field) => fields[field],
      };
    },
  });
  return {
    reads,
    doc: document,
    collection(name) {
      assert.equal(name, "friendships");
      return {
        where(field, operator, value) {
          assert.deepEqual([field, operator, value], ["participantUids", "array-contains", "friend-uid"]);
          return {
            select(field) {
              assert.equal(field, "status");
              return {
                get: async () => ({
                  docs: [
                    { get: () => "ACCEPTED" },
                    { get: () => "PENDING" },
                    { get: () => "ACCEPTED" },
                    { get: () => "PENDING" },
                  ],
                }),
              };
            },
          };
        },
      };
    },
  };
}

const authorizationPaths = [
  "friendships/friend-uid~viewer-uid",
  "users/viewer-uid/blockedUsers/friend-uid",
  "users/friend-uid/blockedUsers/viewer-uid",
  "accountDeletionLocks/viewer-uid",
  "accountDeletionLocks/friend-uid",
];

test("acceptedFriendCountForViewer fetches authorization documents and counts accepted friends", async () => {
  const firestore = fakeFirestore({
    "friendships/friend-uid~viewer-uid": { status: "ACCEPTED" },
  });

  assert.equal(await acceptedFriendCountForViewer(firestore, "viewer-uid", "friend-uid"), 2);
  assert.deepEqual(firestore.reads, authorizationPaths);
});

test("acceptedFriendCountForViewer rejects invalid user IDs", async () => {
  await assert.rejects(
    acceptedFriendCountForViewer(fakeFirestore(), "invalid uid", "friend-uid"),
    { code: "invalid-argument" },
  );
  await assert.rejects(
    acceptedFriendCountForViewer(fakeFirestore(), "viewer-uid", ""),
    { code: "invalid-argument" },
  );
});

test("getAcceptedFriendCount requires authentication and a string friendUid", async () => {
  await assert.rejects(
    getAcceptedFriendCount.run({ auth: null, data: { friendUid: "friend-uid" } }),
    { code: "unauthenticated" },
  );
  await assert.rejects(
    getAcceptedFriendCount.run({
      auth: { uid: "viewer-uid" },
      data: { friendUid: 42 },
    }),
    { code: "invalid-argument" },
  );
});

test("acceptedFriendCountForViewer denies non-friends without querying the count", async () => {
  const firestore = fakeFirestore({
    "friendships/friend-uid~viewer-uid": { status: "PENDING" },
  });

  await assert.rejects(
    acceptedFriendCountForViewer(firestore, "viewer-uid", "friend-uid"),
    { code: "permission-denied" },
  );
});

test("acceptedFriendCountForViewer denies when the friendship document is missing", async () => {
  const firestore = fakeFirestore();

  await assert.rejects(
    acceptedFriendCountForViewer(firestore, "viewer-uid", "friend-uid"),
    { code: "permission-denied" },
  );
  assert.deepEqual(firestore.reads, authorizationPaths);
});

for (const blockedPath of authorizationPaths.slice(1, 3)) {
  test(`acceptedFriendCountForViewer denies when blocked at ${blockedPath}`, async () => {
    const firestore = fakeFirestore({
      "friendships/friend-uid~viewer-uid": { status: "ACCEPTED" },
      [blockedPath]: {},
    });

    await assert.rejects(
      acceptedFriendCountForViewer(firestore, "viewer-uid", "friend-uid"),
      { code: "permission-denied" },
    );
  });
}

for (const lockPath of authorizationPaths.slice(3)) {
  test(`acceptedFriendCountForViewer denies when ${lockPath} is active`, async () => {
    const firestore = fakeFirestore({
      "friendships/friend-uid~viewer-uid": { status: "ACCEPTED" },
      [lockPath]: { createdAt: Timestamp.now() },
    });

    await assert.rejects(
      acceptedFriendCountForViewer(firestore, "viewer-uid", "friend-uid"),
      { code: "permission-denied" },
    );
  });
}

test("acceptedFriendCountForViewer allows expired account deletion locks", async () => {
  const firestore = fakeFirestore({
    "friendships/friend-uid~viewer-uid": { status: "ACCEPTED" },
    "accountDeletionLocks/viewer-uid": { expiresAt: Timestamp.fromMillis(0) },
    "accountDeletionLocks/friend-uid": { expiresAt: Timestamp.fromMillis(0) },
  });

  assert.equal(await acceptedFriendCountForViewer(firestore, "viewer-uid", "friend-uid"), 2);
});
