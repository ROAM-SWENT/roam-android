/*
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

import assert from "node:assert/strict";
import test from "node:test";
import { randomUUID } from "node:crypto";
import { getApps, initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { getFirestore } from "firebase-admin/firestore";
import { deleteAccount } from "../lib/account-deletion.js";

const projectId = process.env.GCLOUD_PROJECT || "demo-roam-functions";
const app = getApps()[0] ?? initializeApp({ projectId });
const firestore = getFirestore(app);

/** A public profile with a showcase that shares one guide, as the app writes it. */
async function createProfileWithSharedShowcase(uid, guideId) {
  const profile = firestore.collection("publicProfiles").doc(uid);
  const selection = profile.collection("showcase").doc("selection");
  const copy = selection.collection("guides").doc(guideId);
  await profile.set({ uid, username: "Alice", usernameLower: "alice" });
  await selection.set({ showcase: [guideId] });
  await copy.set({ monumentName: "The Tower" });
  return [profile, selection, copy];
}

function deletionRequest(uid) {
  return {
    auth: { uid, token: { auth_time: Math.floor(Date.now() / 1000) } },
    data: { expectedUid: uid },
  };
}

test("deleting an account deletes its showcase and the guide copies it shares", async () => {
  const uid = `user-${randomUUID()}`;
  const otherUid = `other-${randomUUID()}`;
  await getAuth(app).createUser({ uid });
  const documents = await createProfileWithSharedShowcase(uid, "guide-1");
  const otherDocuments = await createProfileWithSharedShowcase(otherUid, "guide-1");

  const result = await deleteAccount.run(deletionRequest(uid));

  assert.deepEqual(result, { deleted: true });
  for (const document of documents) {
    assert.equal((await document.get()).exists, false, `${document.path} was not deleted`);
  }
  for (const document of otherDocuments) {
    assert.equal((await document.get()).exists, true, `${document.path} was deleted`);
  }
});
