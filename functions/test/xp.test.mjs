/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

import assert from "node:assert/strict";
import test from "node:test";
import { awardXp, computeXp } from "../lib/xp.js";

test("computes the configured base XP rewards", () => {
  assert.equal(computeXp("MONUMENT_DISCOVERED"), 20);
  assert.equal(computeXp("ACHIEVEMENT_UNLOCKED"), 100);
});

test("ignores malformed award arguments before accessing Firestore", async () => {
  for (const [uid, amount, awardId] of [
    ["", 1, "award"],
    [123, 1, "award"],
    ["user/one", 1, "award"],
    ["user-one", 0, "award"],
    ["user-one", -1, "award"],
    ["user-one", 1.5, "award"],
    ["user-one", Number.MAX_SAFE_INTEGER + 1, "award"],
    ["user-one", 1, "award/one"],
  ]) {
    assert.equal(await awardXp(uid, amount, awardId), undefined);
  }
});
