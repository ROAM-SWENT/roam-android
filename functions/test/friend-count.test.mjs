/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

import assert from "node:assert/strict";
import test from "node:test";
import { acceptedFriendCountForViewer } from "../lib/friend-count.js";

test("acceptedFriendCountForViewer returns only the target's accepted count", async () => {
  const whereCalls = [];
  const firestore = {
    collection(name) {
      assert.equal(name, "friendships");
      return {
        doc(id) {
          assert.equal(id, "friend-uid~viewer-uid");
          return {
            get: async () => ({
              exists: true,
              get: (field) => (field === "status" ? "ACCEPTED" : undefined),
            }),
          };
        },
        where(field, operator, value) {
          whereCalls.push([field, operator, value]);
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

  assert.equal(await acceptedFriendCountForViewer(firestore, "viewer-uid", "friend-uid"), 2);
  assert.deepEqual(whereCalls, [
    ["participantUids", "array-contains", "friend-uid"],
  ]);
});

test("acceptedFriendCountForViewer denies non-friends without querying the count", async () => {
  const firestore = {
    collection() {
      return {
        doc() {
          return {
            get: async () => ({
              exists: true,
              get: () => "PENDING",
            }),
          };
        },
      };
    },
  };

  await assert.rejects(
    acceptedFriendCountForViewer(firestore, "viewer-uid", "friend-uid"),
    { code: "permission-denied" },
  );
});
