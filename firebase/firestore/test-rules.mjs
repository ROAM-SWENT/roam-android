// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Firestore rules smoke test. Requires Node.js 18+ and the Firebase CLI; no npm packages.
// Run from the repository root:
// firebase emulators:exec --project demo-roam-rules --only auth,firestore "node firebase/firestore/test-rules.mjs"

import { randomUUID } from "node:crypto";

const projectId = process.env.GCLOUD_PROJECT || "demo-roam-rules";
const firestoreBase =
  `http://${process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8080"}/v1/projects/${projectId}/databases/(default)/documents`;
const authSignUpUrl =
  `http://${process.env.FIREBASE_AUTH_EMULATOR_HOST || "127.0.0.1:9099"}/identitytoolkit.googleapis.com/v1/accounts:signUp?key=emulator-key`;

function documentName(path) {
  return `projects/${projectId}/databases/(default)/documents/${path}`;
}

function fields(values) {
  return Object.fromEntries(Object.entries(values).map(([key, value]) => [key, toFirestoreValue(value)]));
}

function toFirestoreValue(value) {
  if (value === null) return { nullValue: null };
  if (typeof value === "string") return { stringValue: value };
  if (typeof value === "boolean") return { booleanValue: value };
  if (typeof value === "number") {
    if (Number.isInteger(value)) return { integerValue: value.toString() };
    return { doubleValue: value };
  }
  if (value instanceof Uint8Array || Buffer.isBuffer(value)) {
    return { bytesValue: Buffer.from(value).toString("base64") };
  }
  if (Array.isArray(value)) return { arrayValue: { values: value.map(toFirestoreValue) } };
  if (typeof value === "object") {
    return { mapValue: { fields: fields(value) } };
  }
  throw new Error(`Unsupported Firestore test value: ${value}`);
}

function profileWrite(uid, username, extraFields = {}) {
  return {
    update: {
      name: documentName(`publicProfiles/${uid}`),
      fields: fields({ uid, username, usernameLower: username.toLowerCase(), ...extraFields }),
    },
  };
}

function accountDeletionLockWrite(uid, expiresAt) {
  const lockFields = { createdAt: { timestampValue: new Date().toISOString() } };
  if (expiresAt) lockFields.expiresAt = { timestampValue: expiresAt.toISOString() };
  return {
    update: {
      name: documentName(`accountDeletionLocks/${uid}`),
      fields: lockFields,
    },
  };
}

function claimWrite(uid, username) {
  return {
    update: {
      name: documentName(`usernameClaims/${username.toLowerCase()}`),
      fields: fields({ uid }),
    },
  };
}

function friendshipWrite(requesterUid, recipientUid, status = "PENDING") {
  const participantUids = [requesterUid, recipientUid].sort();
  return {
    update: {
      name: documentName(`friendships/${participantUids[0]}~${participantUids[1]}`),
      fields: fields({ participantUids, requesterUid, recipientUid, status }),
    },
  };
}

function notificationInstallationWrite(uid, fid) {
  return {
    update: {
      name: documentName(`notificationInstallations/${uid}/installations/${fid}`),
      fields: fields({ fid }),
    },
    updateTransforms: [{ fieldPath: "updatedAt", setToServerValue: "REQUEST_TIME" }],
  };
}

function savedGuideWrite(uid, guideId, data = { monumentName: "Test guide" }) {
  return {
    update: {
      name: documentName(`users/${uid}/savedGuides/${guideId}`),
      fields: fields(data),
    },
  };
}

function showcaseWrite(uid, showcase, showcaseMetadata, shareGuides) {
  const data = { showcase };
  if (showcaseMetadata !== undefined) data.showcaseMetadata = showcaseMetadata;
  if (shareGuides !== undefined) data.shareGuides = shareGuides;
  return {
    update: {
      name: documentName(`publicProfiles/${uid}/showcase/selection`),
      fields: fields(data),
    },
  };
}

function showcasedGuidePath(uid, guideId) {
  return `publicProfiles/${uid}/showcase/selection/guides/${guideId}`;
}

// The copy of a guide that a showcase shares, as the app writes it.
function showcasedGuideWrite(uid, guideId, extraFields = {}) {
  return {
    update: {
      name: documentName(showcasedGuidePath(uid, guideId)),
      fields: fields({
        monumentName: "Guide one",
        confidence: 0.9,
        history: "History",
        facts: ["Fact"],
        culture: "Culture",
        wikidataId: "Q243",
        ...extraFields,
      }),
    },
  };
}

async function createUser() {
  const response = await fetch(authSignUpUrl, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      email: `${randomUUID()}@example.test`,
      password: "rules-test-password",
      returnSecureToken: true,
    }),
  });
  const body = await response.json();
  if (!response.ok) throw new Error(`Auth emulator sign-up failed: ${JSON.stringify(body)}`);
  return { uid: body.localId, token: body.idToken };
}

async function firestoreRequest(path, token, options = {}) {
  const url = path.startsWith(":") ? `${firestoreBase}${path}` : `${firestoreBase}/${path}`;
  return fetch(url, {
    ...options,
    headers: {
      // A null token sends the request unauthenticated.
      ...(token === null ? {} : { Authorization: `Bearer ${token}` }),
      ...(options.body ? { "Content-Type": "application/json" } : {}),
      ...options.headers,
    },
  });
}

async function commit(token, writes) {
  return firestoreRequest(":commit", token, {
    method: "POST",
    body: JSON.stringify({ writes }),
  });
}

async function queryFriendships(token, uid) {
  return firestoreRequest(":runQuery", token, {
    method: "POST",
    body: JSON.stringify({
      structuredQuery: {
        from: [{ collectionId: "friendships" }],
        where: {
          fieldFilter: {
            field: { fieldPath: "participantUids" },
            op: "ARRAY_CONTAINS",
            value: { stringValue: uid },
          },
        },
      },
    }),
  });
}

async function querySavedGuides(token, uid) {
  return fetch(`${firestoreBase}/users/${uid}:runQuery`, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${token}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      structuredQuery: {
        from: [{ collectionId: "savedGuides" }],
      },
    }),
  });
}

async function expectAllowed(label, response) {
  const bodyText = await response.text();
  if (!response.ok) throw new Error(`${label} failed (${response.status}): ${bodyText}`);
  console.log(`PASS ${label}`);
  try {
    return JSON.parse(bodyText);
  } catch {
    return bodyText;
  }
}

async function expectDenied(label, response) {
  const body = await response.json();
  if (response.status !== 403 || body.error?.status !== "PERMISSION_DENIED") {
    throw new Error(
      `${label} expected PERMISSION_DENIED, got ${response.status}: ${JSON.stringify(body)}`,
    );
  }
  console.log(`PASS ${label}`);
}

async function expectNotFound(label, response) {
  const body = await response.json();
  if (response.status !== 404 || body.error?.status !== "NOT_FOUND") {
    throw new Error(`${label} expected NOT_FOUND, got ${response.status}: ${JSON.stringify(body)}`);
  }
  console.log(`PASS ${label}`);
}

async function expectFriendshipQuery(label, token, uid, otherUid, status) {
  const response = await queryFriendships(token, uid);
  const body = await response.json();
  if (!response.ok) throw new Error(`${label} failed (${response.status}): ${JSON.stringify(body)}`);
  const expectedName = documentName(
    `friendships/${[uid, otherUid].sort()[0]}~${[uid, otherUid].sort()[1]}`,
  );
  const found = body.some(
    (result) =>
      result.document?.name === expectedName &&
      result.document.fields.status.stringValue === status,
  );
  if (!found) throw new Error(`${label} did not return ${expectedName} with status ${status}.`);
  console.log(`PASS ${label}`);
}

const owner = await createUser();
const otherUser = await createUser();
const stranger = await createUser();

await expectAllowed(
  "registration allowed without a deletion lock",
  await commit(owner.token, [profileWrite(owner.uid, "Roamer"), claimWrite(owner.uid, "Roamer")]),
);

const lockedUser = await createUser();
await expectAllowed(
  "seed account deletion lock",
  await commit("owner", [accountDeletionLockWrite(lockedUser.uid)]),
);
await expectDenied(
  "active deletion lock denies registration",
  await commit(lockedUser.token, [
    profileWrite(lockedUser.uid, "LockedRoamer"),
    claimWrite(lockedUser.uid, "LockedRoamer"),
  ]),
);

const expiredLockUser = await createUser();
await expectAllowed(
  "seed expired account deletion lock",
  await commit("owner", [
    accountDeletionLockWrite(expiredLockUser.uid, new Date(Date.now() - 60_000)),
  ]),
);
await expectAllowed(
  "expired deletion lock allows registration",
  await commit(expiredLockUser.token, [
    profileWrite(expiredLockUser.uid, "ExpiredRoamer"),
    claimWrite(expiredLockUser.uid, "ExpiredRoamer"),
  ]),
);

await expectAllowed(
  "owner can create a valid protected showcase",
  await commit(owner.token, [showcaseWrite(owner.uid, ["guide-one", "guide-two", "guide-three"])]),
);
await expectAllowed(
  "owner can publish valid showcase metadata",
  await commit(owner.token, [
    showcaseWrite(owner.uid, ["guide-one"], [
      {
        id: "guide-one",
        title: "Guide one",
        location: "Paris, France",
        discoveryDate: 1791806400000,
        photoReference: "thumb-1",
        photo: new Uint8Array([1, 2, 3]),
        wikidataId: "Q243",
      },
    ]),
  ]),
);
await expectDenied(
  "showcase metadata rejects non-integer scan dates",
  await commit(owner.token, [
    showcaseWrite(owner.uid, ["guide-one"], [
      { id: "guide-one", title: "Guide one", location: "", discoveryDate: "1791806400000" },
    ]),
  ]),
);
await expectDenied(
  "showcase metadata rejects invalid Wikidata IDs",
  await commit(owner.token, [
    showcaseWrite(owner.uid, ["guide-one"], [
      { id: "guide-one", title: "Guide one", location: "", wikidataId: "Q01" },
    ]),
  ]),
);
await expectDenied(
  "showcase metadata rejects an invalid schema",
  await commit(owner.token, [
    showcaseWrite(owner.uid, ["guide-one"], [
      { id: "guide-one", title: "Guide one", location: "", unexpected: true },
    ]),
  ]),
);
await expectDenied(
  "showcase metadata rejects missing required fields",
  await commit(owner.token, [
    showcaseWrite(owner.uid, ["guide-one"], [{ id: "guide-one", title: "Guide one" }]),
  ]),
);
await expectDenied(
  "showcase metadata rejects more than three entries",
  await commit(owner.token, [
    showcaseWrite(owner.uid, ["guide-one"], [
      { id: "one", title: "One", location: "" },
      { id: "two", title: "Two", location: "" },
      { id: "three", title: "Three", location: "" },
      { id: "four", title: "Four", location: "" },
    ]),
  ]),
);
await expectDenied(
  "showcase metadata rejects oversized photos",
  await commit(owner.token, [
    showcaseWrite(owner.uid, ["guide-one"], [
      { id: "guide-one", title: "Guide one", location: "", photo: new Uint8Array(204801) },
    ]),
  ]),
);
await expectDenied(
  "showcase metadata rejects oversized titles",
  await commit(owner.token, [
    showcaseWrite(owner.uid, ["guide-one"], [
      { id: "guide-one", title: "T".repeat(257), location: "" },
    ]),
  ]),
);
await expectDenied(
  "showcase rejects non-string entries",
  await commit(owner.token, [showcaseWrite(owner.uid, ["guide-one", 42])]),
);
await expectDenied(
  "showcase rejects oversized entries",
  await commit(owner.token, [showcaseWrite(owner.uid, ["x".repeat(129)])]),
);
await expectDenied(
  "showcase rejects more than three entries",
  await commit(owner.token, [
    showcaseWrite(owner.uid, ["guide-one", "guide-two", "guide-three", "guide-four"]),
  ]),
);
await expectDenied(
  "non-friend cannot read a private showcase",
  await firestoreRequest(`publicProfiles/${owner.uid}/showcase/selection`, stranger.token),
);

await expectAllowed(
  "user can query their empty saved guides",
  await querySavedGuides(owner.token, owner.uid),
);
const savedGuidePath = `users/${owner.uid}/savedGuides/test-guide`;
await expectAllowed(
  "user can create a saved guide",
  await commit(owner.token, [savedGuideWrite(owner.uid, "test-guide")]),
);
await expectAllowed(
  "user can delete their saved guide",
  await firestoreRequest(savedGuidePath, owner.token, { method: "DELETE" }),
);
await expectDenied(
  "user cannot create another user's saved guide",
  await commit(otherUser.token, [savedGuideWrite(owner.uid, "other-guide")]),
);

await expectAllowed(
  "user can register their notification installation",
  await commit(
    owner.token,
    [notificationInstallationWrite(owner.uid, "owner-device-fid")],
  ),
);
await expectDenied(
  "user cannot register another user's notification installation",
  await commit(
    otherUser.token,
    [notificationInstallationWrite(owner.uid, "other-device-fid")],
  ),
);
await expectDenied(
  "notification installations cannot be read by clients",
  await firestoreRequest(
    `notificationInstallations/${owner.uid}/installations/owner-device-fid`,
    owner.token,
  ),
);

await expectDenied(
  "duplicate username rejected",
  await commit(otherUser.token, [
    profileWrite(otherUser.uid, "ROAMER"),
    claimWrite(otherUser.uid, "ROAMER"),
  ]),
);

await expectDenied(
  "another user cannot modify the profile",
  await commit(otherUser.token, [profileWrite(owner.uid, "Hijacked")]),
);

await expectDenied(
  "claim cannot be deleted while its profile uses it",
  await firestoreRequest("usernameClaims/roamer", owner.token, { method: "DELETE" }),
);

await expectAllowed(
  "username rename releases old claim atomically",
  await commit(owner.token, [
    profileWrite(owner.uid, "RoamerNew"),
    claimWrite(owner.uid, "RoamerNew"),
    { delete: documentName("usernameClaims/roamer") },
  ]),
);

await expectAllowed(
  "released old username can be claimed by another user",
  await commit(otherUser.token, [
    profileWrite(otherUser.uid, "Roamer"),
    claimWrite(otherUser.uid, "Roamer"),
  ]),
);

await expectDenied(
  "request to an unregistered profile rejected",
  await commit(owner.token, [friendshipWrite(owner.uid, stranger.uid)]),
);

await expectDenied(
  "accepted friendship cannot be created directly",
  await commit(owner.token, [friendshipWrite(owner.uid, otherUser.uid, "ACCEPTED")]),
);

await expectAllowed(
  "pending friend request created",
  await commit(owner.token, [friendshipWrite(owner.uid, otherUser.uid)]),
);

await expectDenied(
  "duplicate pending friend request rejected",
  await commit(owner.token, [friendshipWrite(owner.uid, otherUser.uid)]),
);

await expectDenied(
  "reciprocal pending request rejected without implicit acceptance",
  await commit(otherUser.token, [friendshipWrite(otherUser.uid, owner.uid)]),
);

await expectFriendshipQuery(
  "request participant can query outgoing request",
  owner.token,
  owner.uid,
  otherUser.uid,
  "PENDING",
);
await expectFriendshipQuery(
  "request participant can query incoming request",
  otherUser.token,
  otherUser.uid,
  owner.uid,
  "PENDING",
);
const strangerQueryResponse = await queryFriendships(stranger.token, stranger.uid);
const strangerQueryBody = await strangerQueryResponse.json();
if (
  !strangerQueryResponse.ok ||
  strangerQueryBody.some((result) => result.document !== undefined)
) {
  throw new Error(
    `Nonparticipant query should return no friendship documents: ${JSON.stringify(strangerQueryBody)}`,
  );
}
console.log("PASS nonparticipant query returns no friendship documents");

const friendshipPath =
  `friendships/${[owner.uid, otherUser.uid].sort()[0]}~${[owner.uid, otherUser.uid].sort()[1]}`;
await expectNotFound(
  "participant can check an absent friendship pair",
  await firestoreRequest(
    `friendships/${[owner.uid, stranger.uid].sort()[0]}~${[owner.uid, stranger.uid].sort()[1]}`,
    owner.token,
  ),
);
await expectDenied(
  "nonparticipant cannot check an absent friendship pair",
  await firestoreRequest(
    `friendships/${[otherUser.uid, stranger.uid].sort()[0]}~${[otherUser.uid, stranger.uid].sort()[1]}`,
    owner.token,
  ),
);
await expectDenied(
  "nonparticipant cannot read a known friendship document",
  await firestoreRequest(friendshipPath, stranger.token),
);

await expectDenied(
  "requester cannot accept their own request",
  await commit(owner.token, [friendshipWrite(owner.uid, otherUser.uid, "ACCEPTED")]),
);

await expectAllowed(
  "recipient can accept a pending request",
  await commit(otherUser.token, [friendshipWrite(owner.uid, otherUser.uid, "ACCEPTED")]),
);

await expectAllowed(
  "accepted friend can read a private showcase",
  await firestoreRequest(`publicProfiles/${owner.uid}/showcase/selection`, otherUser.token),
);

// Showcased guides: copies readable by whoever sees the showcase, without monument sharing.
await expectDenied(
  "showcase rejects a non-boolean guide sharing flag",
  await commit(owner.token, [showcaseWrite(owner.uid, ["guide-one"], undefined, "yes")]),
);
await expectDenied(
  "owner cannot copy a guide while the showcase does not share its guides",
  await commit(owner.token, [
    showcaseWrite(owner.uid, ["guide-one"], undefined, false),
    showcasedGuideWrite(owner.uid, "guide-one"),
  ]),
);
await expectAllowed(
  "owner can share a showcased guide with its copy",
  await commit(owner.token, [
    showcaseWrite(owner.uid, ["guide-one"], undefined, true),
    showcasedGuideWrite(owner.uid, "guide-one"),
  ]),
);
await expectAllowed(
  "accepted friend can read a guide the showcase shares",
  await firestoreRequest(showcasedGuidePath(owner.uid, "guide-one"), otherUser.token),
);
await expectDenied(
  "non-friend cannot read a guide the showcase shares",
  await firestoreRequest(showcasedGuidePath(owner.uid, "guide-one"), stranger.token),
);
await expectDenied(
  "unauthenticated user cannot read a showcased guide",
  await firestoreRequest(showcasedGuidePath(owner.uid, "guide-one"), null),
);
await expectDenied(
  "friend cannot read the original guide through the showcase",
  await firestoreRequest(`users/${owner.uid}/savedGuides/guide-one`, otherUser.token),
);
await expectDenied(
  "friend cannot query every showcased guide across profiles",
  await firestoreRequest(":runQuery", otherUser.token, {
    method: "POST",
    body: JSON.stringify({
      structuredQuery: { from: [{ collectionId: "guides", allDescendants: true }] },
    }),
  }),
);
await expectDenied(
  "friend cannot make another user's showcase share its guides",
  await commit(otherUser.token, [showcaseWrite(owner.uid, ["guide-one"], undefined, true)]),
);
await expectAllowed(
  "owner blocks the friend",
  await commit(owner.token, [blockedUserWrite(owner.uid, otherUser.uid)]),
);
await expectDenied(
  "blocked friend cannot read a showcased guide",
  await firestoreRequest(showcasedGuidePath(owner.uid, "guide-one"), otherUser.token),
);
await expectAllowed(
  "owner unblocks the friend",
  await firestoreRequest(`users/${owner.uid}/blockedUsers/${otherUser.uid}`, owner.token, {
    method: "DELETE",
  }),
);
// A leftover copy, as if its deletion had been skipped, of a guide no longer in the showcase.
await expectAllowed(
  "owner removes the guide from a showcase that still shares its guides",
  await commit(owner.token, [showcaseWrite(owner.uid, ["guide-two"], undefined, true)]),
);
await expectDenied(
  "friend cannot read a leftover copy of a guide no longer in the showcase",
  await firestoreRequest(showcasedGuidePath(owner.uid, "guide-one"), otherUser.token),
);
await expectAllowed(
  "owner puts the guide back in the showcase",
  await commit(owner.token, [showcaseWrite(owner.uid, ["guide-one"], undefined, true)]),
);
await expectDenied(
  "friend cannot list the showcased guides",
  await firestoreRequest(`publicProfiles/${owner.uid}/showcase/selection/guides`, otherUser.token),
);
await expectDenied(
  "owner cannot copy a guide the showcase does not select",
  await commit(owner.token, [showcasedGuideWrite(owner.uid, "guide-two")]),
);
await expectDenied(
  "showcased guide copy cannot carry the guide's location",
  await commit(owner.token, [
    showcasedGuideWrite(owner.uid, "guide-one", { location: { latitude: 1, longitude: 2 } }),
  ]),
);
await expectDenied(
  "showcased guide copy cannot carry the guide's photo",
  await commit(owner.token, [
    showcasedGuideWrite(owner.uid, "guide-one", { photo: Buffer.from([1, 2, 3]) }),
  ]),
);
await expectDenied(
  "showcased guide copy needs the guide content",
  await commit(owner.token, [
    {
      update: {
        name: documentName(showcasedGuidePath(owner.uid, "guide-one")),
        fields: fields({ monumentName: "Guide one" }),
      },
    },
  ]),
);
await expectDenied(
  "friend cannot write a showcased guide",
  await commit(otherUser.token, [showcasedGuideWrite(owner.uid, "guide-one")]),
);
await expectAllowed(
  "owner can stop sharing the showcased guides",
  await commit(owner.token, [showcaseWrite(owner.uid, ["guide-one"], undefined, false)]),
);
await expectDenied(
  "friend cannot read a leftover copy once the showcase stops sharing",
  await firestoreRequest(showcasedGuidePath(owner.uid, "guide-one"), otherUser.token),
);
await expectDenied(
  "friend cannot delete a showcased guide",
  await firestoreRequest(showcasedGuidePath(owner.uid, "guide-one"), otherUser.token, {
    method: "DELETE",
  }),
);
await expectAllowed(
  "owner can delete a showcased guide",
  await firestoreRequest(showcasedGuidePath(owner.uid, "guide-one"), owner.token, {
    method: "DELETE",
  }),
);

await expectFriendshipQuery(
  "friend list query can read an accepted friendship",
  owner.token,
  owner.uid,
  otherUser.uid,
  "ACCEPTED",
);

await expectAllowed(
  "participant can remove an accepted friendship",
  await firestoreRequest(friendshipPath, owner.token, { method: "DELETE" }),
);

await expectAllowed(
  "pending request created for rejection",
  await commit(owner.token, [friendshipWrite(owner.uid, otherUser.uid)]),
);
await expectAllowed(
  "recipient can reject a pending request",
  await firestoreRequest(friendshipPath, otherUser.token, { method: "DELETE" }),
);
await expectAllowed(
  "original requester can send a new request after rejection",
  await commit(owner.token, [friendshipWrite(owner.uid, otherUser.uid)]),
);
await expectAllowed(
  "recipient can reject the resent request",
  await firestoreRequest(friendshipPath, otherUser.token, { method: "DELETE" }),
);
await expectAllowed(
  "former recipient can send a new request after rejection",
  await commit(otherUser.token, [friendshipWrite(otherUser.uid, owner.uid)]),
);
await expectAllowed(
  "requester can cancel a pending request",
  await firestoreRequest(friendshipPath, otherUser.token, { method: "DELETE" }),
);

// --- users/{ownerUid}/savedGuides/{guideId} rules tests ---

const guideOwner = await createUser();
const friend = await createUser();
const unlistedFriend = await createUser();
const follower = await createUser();
const strangerUser = await createUser();

// Set up public profiles
await commit(guideOwner.token, [
  profileWrite(guideOwner.uid, `Owner_${guideOwner.uid.slice(0, 8)}`, { isPublic: true }),
  claimWrite(guideOwner.uid, `Owner_${guideOwner.uid.slice(0, 8)}`),
]);
await commit(friend.token, [
  profileWrite(friend.uid, `Friend_${friend.uid.slice(0, 8)}`),
  claimWrite(friend.uid, `Friend_${friend.uid.slice(0, 8)}`),
]);
await commit(unlistedFriend.token, [
  profileWrite(unlistedFriend.uid, `Unlist_${unlistedFriend.uid.slice(0, 8)}`),
  claimWrite(unlistedFriend.uid, `Unlist_${unlistedFriend.uid.slice(0, 8)}`),
]);
await commit(follower.token, [
  profileWrite(follower.uid, `Follow_${follower.uid.slice(0, 8)}`),
  claimWrite(follower.uid, `Follow_${follower.uid.slice(0, 8)}`),
]);
await commit(strangerUser.token, [
  profileWrite(strangerUser.uid, `Strang_${strangerUser.uid.slice(0, 8)}`),
  claimWrite(strangerUser.uid, `Strang_${strangerUser.uid.slice(0, 8)}`),
]);

// Set up accepted friendships via admin
await commit("owner", [
  friendshipWrite(guideOwner.uid, friend.uid, "ACCEPTED"),
  friendshipWrite(guideOwner.uid, unlistedFriend.uid, "ACCEPTED"),
]);

// Set up follow relation (guideOwner is followed by follower) via admin
await commit("owner", [
  {
    update: {
      name: documentName(`follows/${guideOwner.uid}~${follower.uid}`),
      fields: fields({ ownerUid: guideOwner.uid, followerUid: follower.uid }),
    },
  },
]);

// 1. Owner can create, read, update, and delete their own guide.
const ownerGuidePath = `users/${guideOwner.uid}/savedGuides/guide-owner-crud`;
await expectAllowed(
  "owner can create own guide",
  await commit(guideOwner.token, [
    savedGuideWrite(guideOwner.uid, "guide-owner-crud", {
      monumentName: "Eiffel Tower",
      photo: "bytes123",
      confidence: 0.95,
      shareAudience: "ALL_FRIENDS",
    }),
  ]),
);
await expectAllowed(
  "owner can read own guide",
  await firestoreRequest(ownerGuidePath, guideOwner.token),
);
await expectAllowed(
  "owner can update own guide",
  await commit(guideOwner.token, [
    savedGuideWrite(guideOwner.uid, "guide-owner-crud", {
      monumentName: "Eiffel Tower Updated",
      photo: "bytes123",
      confidence: 0.99,
      shareAudience: "ALL_FRIENDS",
    }),
  ]),
);
await expectAllowed(
  "owner can delete own guide",
  await firestoreRequest(ownerGuidePath, guideOwner.token, { method: "DELETE" }),
);

// 2. NONE: denied to accepted bidirectional friend and stranger.
const noneGuidePath = `users/${guideOwner.uid}/savedGuides/guide-none`;
await expectAllowed(
  "owner can create NONE audience guide",
  await commit(guideOwner.token, [
    savedGuideWrite(guideOwner.uid, "guide-none", {
      monumentName: "Private Monument",
      photo: "bytes",
      shareAudience: "NONE",
    }),
  ]),
);
await expectDenied(
  "NONE audience denied to accepted friend",
  await firestoreRequest(noneGuidePath, friend.token),
);
await expectDenied(
  "NONE audience denied to stranger",
  await firestoreRequest(noneGuidePath, strangerUser.token),
);

// 3. SELECTED_FRIENDS: allowed to listed accepted friend; denied to unlisted accepted friend and non-friend.
const selectedGuidePath = `users/${guideOwner.uid}/savedGuides/guide-selected`;
await expectAllowed(
  "owner can create SELECTED_FRIENDS guide",
  await commit(guideOwner.token, [
    savedGuideWrite(guideOwner.uid, "guide-selected", {
      monumentName: "Selected Friends Monument",
      photo: "bytes",
      shareAudience: "SELECTED_FRIENDS",
      sharedWithUids: [friend.uid],
    }),
  ]),
);
await expectAllowed(
  "SELECTED_FRIENDS allowed to listed accepted friend",
  await firestoreRequest(selectedGuidePath, friend.token),
);
await expectDenied(
  "SELECTED_FRIENDS denied to unlisted accepted friend",
  await firestoreRequest(selectedGuidePath, unlistedFriend.token),
);
await expectDenied(
  "SELECTED_FRIENDS denied to non-friend",
  await firestoreRequest(selectedGuidePath, strangerUser.token),
);

// If stranger is somehow in sharedWithUids, read is still denied because not an accepted friend
const selectedWithStrangerPath = `users/${guideOwner.uid}/savedGuides/guide-selected-stranger`;
await commit(guideOwner.token, [
  savedGuideWrite(guideOwner.uid, "guide-selected-stranger", {
    monumentName: "Selected With Stranger Monument",
    photo: "bytes",
    shareAudience: "SELECTED_FRIENDS",
    sharedWithUids: [friend.uid, strangerUser.uid],
  }),
]);
await expectDenied(
  "SELECTED_FRIENDS denied to listed non-friend",
  await firestoreRequest(selectedWithStrangerPath, strangerUser.token),
);

// 4. ALL_FRIENDS: allowed to accepted friend; denied to stranger / non-friend.
const allFriendsGuidePath = `users/${guideOwner.uid}/savedGuides/guide-all-friends`;
await expectAllowed(
  "owner can create ALL_FRIENDS guide",
  await commit(guideOwner.token, [
    savedGuideWrite(guideOwner.uid, "guide-all-friends", {
      monumentName: "All Friends Monument",
      photo: "bytes",
      shareAudience: "ALL_FRIENDS",
    }),
  ]),
);
await expectAllowed(
  "ALL_FRIENDS allowed to accepted friend",
  await firestoreRequest(allFriendsGuidePath, friend.token),
);
await expectAllowed(
  "ALL_FRIENDS allowed to other accepted friend",
  await firestoreRequest(allFriendsGuidePath, unlistedFriend.token),
);
await expectDenied(
  "ALL_FRIENDS denied to stranger",
  await firestoreRequest(allFriendsGuidePath, strangerUser.token),
);

// 5. Legacy/#198 doc (no shareAudience field): private, so readable by the owner only.
const legacyGuidePath = `users/${guideOwner.uid}/savedGuides/guide-legacy`;
await expectAllowed(
  "owner can create legacy guide without shareAudience",
  await commit(guideOwner.token, [
    savedGuideWrite(guideOwner.uid, "guide-legacy", {
      monumentName: "Legacy Monument",
      photo: "bytes",
    }),
  ]),
);
await expectAllowed(
  "legacy guide allowed to owner",
  await firestoreRequest(legacyGuidePath, guideOwner.token),
);
await expectDenied(
  "legacy guide denied to accepted friend",
  await firestoreRequest(legacyGuidePath, friend.token),
);
await expectDenied(
  "legacy guide denied to stranger",
  await firestoreRequest(legacyGuidePath, strangerUser.token),
);

// 6. ALL_FOLLOWERS: allowed to accepted friend and to unidirectional follower; denied to stranger.
const allFollowersGuidePath = `users/${guideOwner.uid}/savedGuides/guide-all-followers`;
await expectAllowed(
  "owner can create ALL_FOLLOWERS guide",
  await commit(guideOwner.token, [
    savedGuideWrite(guideOwner.uid, "guide-all-followers", {
      monumentName: "All Followers Monument",
      photo: "bytes",
      shareAudience: "ALL_FOLLOWERS",
    }),
  ]),
);
await expectAllowed(
  "ALL_FOLLOWERS allowed to accepted friend",
  await firestoreRequest(allFollowersGuidePath, friend.token),
);
await expectAllowed(
  "ALL_FOLLOWERS allowed to unidirectional follower",
  await firestoreRequest(allFollowersGuidePath, follower.token),
);
await expectDenied(
  "ALL_FOLLOWERS denied to stranger",
  await firestoreRequest(allFollowersGuidePath, strangerUser.token),
);

// 7. Recipient dismissal:
// Authorized friend can update *only* dismissedByUids (adding own UID) and sharedWithUids (removing own UID),
// after which their read is denied. Recipient cannot delete the owner's guide, cannot modify monumentName/photo,
// and cannot add another user's UID to dismissedByUids.
const dismissGuidePath = `users/${guideOwner.uid}/savedGuides/guide-dismiss`;
await commit(guideOwner.token, [
  savedGuideWrite(guideOwner.uid, "guide-dismiss", {
    monumentName: "Dismissible Monument",
    photo: "bytes",
    shareAudience: "SELECTED_FRIENDS",
    sharedWithUids: [friend.uid, unlistedFriend.uid],
    dismissedByUids: [],
  }),
]);

// Recipient cannot delete the owner's guide
await expectDenied(
  "recipient cannot delete owner guide",
  await firestoreRequest(dismissGuidePath, friend.token, { method: "DELETE" }),
);

// Recipient cannot modify monumentName or other non-dismissal fields
await expectDenied(
  "recipient cannot modify monumentName",
  await commit(friend.token, [
    {
      update: {
        name: documentName(dismissGuidePath),
        fields: fields({
          monumentName: "Hacked Monument Name",
          dismissedByUids: [friend.uid],
          sharedWithUids: [unlistedFriend.uid],
        }),
      },
      updateMask: {
        fieldPaths: ["monumentName", "dismissedByUids", "sharedWithUids"],
      },
    },
  ]),
);

// Recipient cannot add another user's UID to dismissedByUids
await expectDenied(
  "recipient cannot add another user to dismissedByUids",
  await commit(friend.token, [
    {
      update: {
        name: documentName(dismissGuidePath),
        fields: fields({
          dismissedByUids: [unlistedFriend.uid],
          sharedWithUids: [unlistedFriend.uid],
        }),
      },
      updateMask: {
        fieldPaths: ["dismissedByUids", "sharedWithUids"],
      },
    },
  ]),
);

// Recipient dismissal: authorized friend updates only dismissedByUids (adding own UID) and sharedWithUids (removing own UID)
await expectAllowed(
  "recipient can dismiss shared guide",
  await commit(friend.token, [
    {
      update: {
        name: documentName(dismissGuidePath),
        fields: fields({
          dismissedByUids: [friend.uid],
          sharedWithUids: [unlistedFriend.uid],
        }),
      },
      updateMask: {
        fieldPaths: ["dismissedByUids", "sharedWithUids"],
      },
    },
  ]),
);

// After dismissal, their read is denied
await expectDenied(
  "read denied to dismissed recipient",
  await firestoreRequest(dismissGuidePath, friend.token),
);

// But unlistedFriend (who wasn't dismissed) can still read
await expectAllowed(
  "non-dismissed friend can still read",
  await firestoreRequest(dismissGuidePath, unlistedFriend.token),
);

// Dismissed recipient on ALL_FRIENDS guide is denied read by dismissedByUids guard
const allFriendsDismissedPath = `users/${guideOwner.uid}/savedGuides/guide-all-friends-dismissed`;
await commit(guideOwner.token, [
  savedGuideWrite(guideOwner.uid, "guide-all-friends-dismissed", {
    monumentName: "Dismissed All Friends Monument",
    photo: "bytes",
    shareAudience: "ALL_FRIENDS",
    dismissedByUids: [friend.uid],
  }),
]);
await expectDenied(
  "dismissed friend on ALL_FRIENDS guide is denied read",
  await firestoreRequest(allFriendsDismissedPath, friend.token),
);

// 8. wikidataId: optional, but a well-formed QID (^Q[1-9][0-9]*$) whenever present.
function savedGuideFieldUpdate(uid, guideId, data) {
  return {
    update: {
      name: documentName(`users/${uid}/savedGuides/${guideId}`),
      fields: fields(data),
    },
    updateMask: { fieldPaths: Object.keys(data) },
  };
}

await expectAllowed(
  "owner can create guide with valid wikidataId",
  await commit(guideOwner.token, [
    savedGuideWrite(guideOwner.uid, "guide-qid", {
      monumentName: "Eiffel Tower",
      photo: "bytes",
      shareAudience: "ALL_FRIENDS",
      wikidataId: "Q243",
    }),
  ]),
);
await expectAllowed(
  "owner can create guide with smallest wikidataId",
  await commit(guideOwner.token, [
    savedGuideWrite(guideOwner.uid, "guide-qid-q1", {
      monumentName: "Universe",
      photo: "bytes",
      wikidataId: "Q1",
    }),
  ]),
);
await expectAllowed(
  "owner can create guide without wikidataId",
  await commit(guideOwner.token, [
    savedGuideWrite(guideOwner.uid, "guide-no-qid", {
      monumentName: "Unknown Monument",
      photo: "bytes",
      shareAudience: "NONE",
    }),
  ]),
);
for (const [label, invalid] of [
  ["Q0", "Q0"],
  ["leading zero", "Q012"],
  ["lowercase", "q243"],
  ["surrounding spaces", " Q243 "],
  ["empty string", ""],
  ["trailing letter", "Q24a"],
  ["URL", "https://www.wikidata.org/wiki/Q243"],
  ["number", 243],
  ["null", null],
  ["list", ["Q243"]],
]) {
  await expectDenied(
    `owner cannot create guide with ${label} wikidataId`,
    await commit(guideOwner.token, [
      savedGuideWrite(guideOwner.uid, "guide-bad-qid", {
        monumentName: "Bad QID Monument",
        photo: "bytes",
        wikidataId: invalid,
      }),
    ]),
  );
}

await expectAllowed(
  "owner can update wikidataId to a valid QID",
  await commit(guideOwner.token, [
    savedGuideFieldUpdate(guideOwner.uid, "guide-no-qid", { wikidataId: "Q10285" }),
  ]),
);
const updatedQidGuide = await expectAllowed(
  "owner can read guide after wikidataId update",
  await firestoreRequest(`users/${guideOwner.uid}/savedGuides/guide-no-qid`, guideOwner.token),
);
if (updatedQidGuide.fields?.wikidataId?.stringValue !== "Q10285") {
  throw new Error(
    `Updated guide wikidataId was ${JSON.stringify(updatedQidGuide.fields?.wikidataId)}`,
  );
}
console.log("PASS updated guide stores wikidataId Q10285");
await expectDenied(
  "owner cannot update wikidataId to an invalid QID",
  await commit(guideOwner.token, [
    savedGuideFieldUpdate(guideOwner.uid, "guide-no-qid", { wikidataId: "q10285" }),
  ]),
);
await expectDenied(
  "owner cannot update wikidataId to a number",
  await commit(guideOwner.token, [
    savedGuideFieldUpdate(guideOwner.uid, "guide-no-qid", { wikidataId: 10285 }),
  ]),
);

// A legacy guide without wikidataId keeps accepting the app's single-field updates.
await commit(guideOwner.token, [
  savedGuideWrite(guideOwner.uid, "guide-legacy-no-qid", {
    monumentName: "Legacy Monument Without QID",
    photo: "bytes",
  }),
]);
await expectAllowed(
  "owner can toggle favourite on legacy guide without wikidataId",
  await commit(guideOwner.token, [
    savedGuideFieldUpdate(guideOwner.uid, "guide-legacy-no-qid", { isFavorite: true }),
  ]),
);
await expectAllowed(
  "owner can set location on legacy guide without wikidataId",
  await commit(guideOwner.token, [
    savedGuideFieldUpdate(guideOwner.uid, "guide-legacy-no-qid", {
      location: { latitude: 48.8584, longitude: 2.2945 },
    }),
  ]),
);
await expectAllowed(
  "owner can share legacy guide without wikidataId",
  await commit(guideOwner.token, [
    savedGuideFieldUpdate(guideOwner.uid, "guide-legacy-no-qid", {
      shareAudience: "SELECTED_FRIENDS",
      sharedWithUids: [friend.uid, unlistedFriend.uid],
    }),
  ]),
);

// A friend reading a shared guide gets its QID.
const qidGuide = await expectAllowed(
  "friend can read shared guide with wikidataId",
  await firestoreRequest(`users/${guideOwner.uid}/savedGuides/guide-qid`, friend.token),
);
if (qidGuide.fields?.wikidataId?.stringValue !== "Q243") {
  throw new Error(`Shared guide wikidataId was ${JSON.stringify(qidGuide.fields?.wikidataId)}`);
}
console.log("PASS friend reads the shared guide's wikidataId");

// A recipient dismissal cannot add or change the QID.
await expectDenied(
  "recipient dismissal cannot add wikidataId",
  await commit(friend.token, [
    savedGuideFieldUpdate(guideOwner.uid, "guide-legacy-no-qid", {
      wikidataId: "Q243",
      dismissedByUids: [friend.uid],
      sharedWithUids: [unlistedFriend.uid],
    }),
  ]),
);
await expectDenied(
  "recipient cannot change wikidataId",
  await commit(friend.token, [
    savedGuideFieldUpdate(guideOwner.uid, "guide-qid", { wikidataId: "Q90" }),
  ]),
);
await expectDenied(
  "recipient dismissal cannot change wikidataId",
  await commit(friend.token, [
    savedGuideFieldUpdate(guideOwner.uid, "guide-qid", {
      wikidataId: "Q90",
      dismissedByUids: [friend.uid],
    }),
  ]),
);
// The same dismissal without the QID is still allowed, so the denials above come from the QID.
await expectAllowed(
  "recipient can still dismiss guide without touching wikidataId",
  await commit(friend.token, [
    savedGuideFieldUpdate(guideOwner.uid, "guide-legacy-no-qid", {
      dismissedByUids: [friend.uid],
      sharedWithUids: [unlistedFriend.uid],
    }),
  ]),
);

// --- users/{ownerUid}/savedGuides collection list (runQuery) rules tests ---

async function runSavedGuidesQuery(token, ownerUid, where = null) {
  const structuredQuery = {
    from: [{ collectionId: "savedGuides" }],
    ...(where ? { where } : {}),
  };
  return firestoreRequest(`users/${ownerUid}:runQuery`, token, {
    method: "POST",
    body: JSON.stringify({ structuredQuery }),
  });
}

// 1. Unfiltered list by accepted friend is denied (PERMISSION_DENIED) — proving "rules are not filters".
await expectDenied(
  "unfiltered savedGuides query by accepted friend is denied",
  await runSavedGuidesQuery(friend.token, guideOwner.uid),
);

// 2. whereIn (shareAudience in ['ALL_FRIENDS', 'ALL_FOLLOWERS']) by accepted friend is allowed.
const broadcastFilter = {
  fieldFilter: {
    field: { fieldPath: "shareAudience" },
    op: "IN",
    value: {
      arrayValue: {
        values: [{ stringValue: "ALL_FRIENDS" }, { stringValue: "ALL_FOLLOWERS" }],
      },
    },
  },
};

const broadcastResponse = await runSavedGuidesQuery(friend.token, guideOwner.uid, broadcastFilter);
const broadcastBody = await expectAllowed(
  "whereIn ALL_FRIENDS/ALL_FOLLOWERS by accepted friend is allowed",
  broadcastResponse,
);
const broadcastIds = broadcastBody
  .filter((r) => r.document)
  .map((r) => r.document.name.split("/").pop());
if (
  !broadcastIds.includes("guide-all-friends") ||
  !broadcastIds.includes("guide-all-followers") ||
  broadcastIds.includes("guide-none") ||
  broadcastIds.includes("guide-selected")
) {
  throw new Error(`whereIn returned unexpected docs: ${JSON.stringify(broadcastIds)}`);
}

// 3. whereEqualTo("shareAudience", "SELECTED_FRIENDS") + whereArrayContains("sharedWithUids", friendUid) is allowed.
const selectedFilter = {
  compositeFilter: {
    op: "AND",
    filters: [
      {
        fieldFilter: {
          field: { fieldPath: "shareAudience" },
          op: "EQUAL",
          value: { stringValue: "SELECTED_FRIENDS" },
        },
      },
      {
        fieldFilter: {
          field: { fieldPath: "sharedWithUids" },
          op: "ARRAY_CONTAINS",
          value: { stringValue: friend.uid },
        },
      },
    ],
  },
};

const selectedResponse = await runSavedGuidesQuery(friend.token, guideOwner.uid, selectedFilter);
const selectedBody = await expectAllowed(
  "whereEqualTo SELECTED_FRIENDS and arrayContains friendUid by listed friend is allowed",
  selectedResponse,
);
const selectedIds = selectedBody
  .filter((r) => r.document)
  .map((r) => r.document.name.split("/").pop());
if (!selectedIds.includes("guide-selected") || selectedIds.includes("guide-none")) {
  throw new Error(`selectedQuery returned unexpected docs: ${JSON.stringify(selectedIds)}`);
}

// 4. whereIn (['ALL_FRIENDS', 'ALL_FOLLOWERS']) by stranger is denied.
await expectDenied(
  "whereIn ALL_FRIENDS/ALL_FOLLOWERS by stranger is denied",
  await runSavedGuidesQuery(strangerUser.token, guideOwner.uid, broadcastFilter),
);

// 5. whereEqualTo("shareAudience", "ALL_FOLLOWERS") by unidirectional follower is allowed.
const followersFilter = {
  fieldFilter: {
    field: { fieldPath: "shareAudience" },
    op: "EQUAL",
    value: { stringValue: "ALL_FOLLOWERS" },
  },
};

const followersResponse = await runSavedGuidesQuery(follower.token, guideOwner.uid, followersFilter);
const followersBody = await expectAllowed(
  "whereEqualTo ALL_FOLLOWERS by unidirectional follower is allowed",
  followersResponse,
);
const followersIds = followersBody
  .filter((r) => r.document)
  .map((r) => r.document.name.split("/").pop());
if (!followersIds.includes("guide-all-followers") || followersIds.includes("guide-all-friends")) {
  throw new Error(`followersQuery returned unexpected docs: ${JSON.stringify(followersIds)}`);
}

// 6. whereEqualTo("shareAudience", "ALL_FRIENDS") by unidirectional follower is denied.
const friendsFilter = {
  fieldFilter: {
    field: { fieldPath: "shareAudience" },
    op: "EQUAL",
    value: { stringValue: "ALL_FRIENDS" },
  },
};

await expectDenied(
  "whereEqualTo ALL_FRIENDS by unidirectional follower is denied",
  await runSavedGuidesQuery(follower.token, guideOwner.uid, friendsFilter),
);

// --- PR #279: Account privacy, friendships gating, follows CRUD, instant revocation, blockedUsers ---

function followWrite(ownerUid, followerUid, docId = `${ownerUid}~${followerUid}`, data = { ownerUid, followerUid }) {
  return {
    update: {
      name: documentName(`follows/${docId}`),
      fields: fields(data),
    },
  };
}

function blockedUserWrite(blockerUid, blockedUid, data = { blockedUid }) {
  return {
    update: {
      name: documentName(`users/${blockerUid}/blockedUsers/${blockedUid}`),
      fields: fields(data),
    },
  };
}

async function queryFollows(token, fieldPath, uid) {
  return firestoreRequest(":runQuery", token, {
    method: "POST",
    body: JSON.stringify({
      structuredQuery: {
        from: [{ collectionId: "follows" }],
        where: {
          fieldFilter: {
            field: { fieldPath },
            op: "EQUAL",
            value: { stringValue: uid },
          },
        },
      },
    }),
  });
}

async function queryBlockedUsers(token, blockerUid) {
  return firestoreRequest(`users/${blockerUid}:runQuery`, token, {
    method: "POST",
    body: JSON.stringify({
      structuredQuery: {
        from: [{ collectionId: "blockedUsers" }],
      },
    }),
  });
}

const privOwner = await createUser();
const privOther = await createUser();
const privLegacy = await createUser();
const privFollower = await createUser();
const privFriend = await createUser();
const privStranger = await createUser();

const privOwnerName = `POwn_${privOwner.uid.slice(0, 8)}`;
const privOtherName = `POth_${privOther.uid.slice(0, 8)}`;
const privLegacyName = `PLeg_${privLegacy.uid.slice(0, 8)}`;
const privFollowerName = `PFol_${privFollower.uid.slice(0, 8)}`;
const privFriendName = `PFrd_${privFriend.uid.slice(0, 8)}`;

await expectAllowed(
  "register privOwner profile",
  await commit(privOwner.token, [
    profileWrite(privOwner.uid, privOwnerName, { isPublic: false, allowFriendRequests: true }),
    claimWrite(privOwner.uid, privOwnerName),
  ]),
);
await expectAllowed(
  "register privOther profile",
  await commit(privOther.token, [
    profileWrite(privOther.uid, privOtherName, { isPublic: false, allowFriendRequests: true }),
    claimWrite(privOther.uid, privOtherName),
  ]),
);
await expectAllowed(
  "register legacy profile without privacy fields",
  await commit(privLegacy.token, [
    profileWrite(privLegacy.uid, privLegacyName),
    claimWrite(privLegacy.uid, privLegacyName),
  ]),
);
await expectAllowed(
  "register privFollower profile",
  await commit(privFollower.token, [
    profileWrite(privFollower.uid, privFollowerName, { isPublic: false, allowFriendRequests: true }),
    claimWrite(privFollower.uid, privFollowerName),
  ]),
);
await expectAllowed(
  "register privFriend profile",
  await commit(privFriend.token, [
    profileWrite(privFriend.uid, privFriendName, { isPublic: false, allowFriendRequests: true }),
    claimWrite(privFriend.uid, privFriendName),
  ]),
);

// 1. publicProfiles privacy fields
await expectAllowed(
  "owner can set isPublic=true and allowFriendRequests=false",
  await commit(privOwner.token, [
    profileWrite(privOwner.uid, privOwnerName, { isPublic: true, allowFriendRequests: false }),
  ]),
);
await expectAllowed(
  "owner can set private account with allowFriendRequests=false",
  await commit(privOwner.token, [
    profileWrite(privOwner.uid, privOwnerName, { isPublic: false, allowFriendRequests: false }),
  ]),
);
await expectDenied(
  "non-boolean isPublic denied",
  await commit(privOwner.token, [
    profileWrite(privOwner.uid, privOwnerName, { isPublic: "true", allowFriendRequests: true }),
  ]),
);
await expectDenied(
  "non-boolean allowFriendRequests denied",
  await commit(privOwner.token, [
    profileWrite(privOwner.uid, privOwnerName, { isPublic: false, allowFriendRequests: 1 }),
  ]),
);
await expectDenied(
  "other user cannot modify owner privacy fields",
  await commit(privOther.token, [
    profileWrite(privOwner.uid, privOwnerName, { isPublic: true, allowFriendRequests: true }),
  ]),
);

// 2. friendships gating & blacklisting
// privOwner currently has allowFriendRequests: false
await expectDenied(
  "friend request denied when recipient has allowFriendRequests=false",
  await commit(privOther.token, [friendshipWrite(privOther.uid, privOwner.uid)]),
);

// Sender with allowFriendRequests=false CAN still send a request to recipient with allowFriendRequests=true, and recipient can accept it.
await expectAllowed(
  "sender with allowFriendRequests=false can send friend request to receptive recipient",
  await commit(privOwner.token, [friendshipWrite(privOwner.uid, privOther.uid)]),
);
await expectAllowed(
  "recipient can accept friend request from sender with allowFriendRequests=false",
  await commit(privOther.token, [friendshipWrite(privOwner.uid, privOther.uid, "ACCEPTED")]),
);
// Clean up friendship between privOwner and privOther
const ownerOtherPair = `friendships/${[privOwner.uid, privOther.uid].sort().join("~")}`;
await expectAllowed(
  "remove privOwner-privOther friendship for blacklist tests",
  await firestoreRequest(ownerOtherPair, privOwner.token, { method: "DELETE" }),
);

// Re-enable allowFriendRequests on privOwner and blacklist privOther
await expectAllowed(
  "privOwner enables allowFriendRequests",
  await commit(privOwner.token, [
    profileWrite(privOwner.uid, privOwnerName, { isPublic: true, allowFriendRequests: true }),
  ]),
);
await expectAllowed(
  "privOwner blacklists privOther",
  await commit(privOwner.token, [blockedUserWrite(privOwner.uid, privOther.uid)]),
);
await expectDenied(
  "friend request denied when recipient blacklisted sender",
  await commit(privOther.token, [friendshipWrite(privOther.uid, privOwner.uid)]),
);
await expectAllowed(
  "privOwner unblocks privOther",
  await firestoreRequest(`users/${privOwner.uid}/blockedUsers/${privOther.uid}`, privOwner.token, {
    method: "DELETE",
  }),
);
await expectAllowed(
  "unblocked sender can create friend request again",
  await commit(privOther.token, [friendshipWrite(privOther.uid, privOwner.uid)]),
);
await expectAllowed(
  "clean up unblocked friend request",
  await firestoreRequest(ownerOtherPair, privOther.token, { method: "DELETE" }),
);

// 3. follows CRUD & validation
// privOwner is public (isPublic: true); privOther is private (isPublic: false); privLegacy has no isPublic
await expectDenied(
  "follow denied when target is private (isPublic=false)",
  await commit(privFollower.token, [followWrite(privOther.uid, privFollower.uid)]),
);
await expectDenied(
  "follow denied when target is missing isPublic (legacy)",
  await commit(privFollower.token, [followWrite(privLegacy.uid, privFollower.uid)]),
);
await expectDenied(
  "self-follow denied",
  await commit(privOwner.token, [followWrite(privOwner.uid, privOwner.uid)]),
);
await expectDenied(
  "follow with wrong followId denied",
  await commit(privFollower.token, [
    followWrite(privOwner.uid, privFollower.uid, `${privFollower.uid}~${privOwner.uid}`),
  ]),
);
await expectDenied(
  "follow with extra fields denied",
  await commit(privFollower.token, [
    followWrite(privOwner.uid, privFollower.uid, `${privOwner.uid}~${privFollower.uid}`, {
      ownerUid: privOwner.uid,
      followerUid: privFollower.uid,
      extra: true,
    }),
  ]),
);
await expectDenied(
  "follow spoofing another followerUid denied",
  await commit(privStranger.token, [followWrite(privOwner.uid, privFollower.uid)]),
);
await expectAllowed(
  "privOwner blacklists privStranger before follow attempt",
  await commit(privOwner.token, [blockedUserWrite(privOwner.uid, privStranger.uid)]),
);
await expectDenied(
  "follow denied when target blacklisted follower",
  await commit(privStranger.token, [followWrite(privOwner.uid, privStranger.uid)]),
);
await expectAllowed(
  "clean up privStranger block",
  await firestoreRequest(`users/${privOwner.uid}/blockedUsers/${privStranger.uid}`, privOwner.token, {
    method: "DELETE",
  }),
);

// Valid follow create
const followDocPath = `follows/${privOwner.uid}~${privFollower.uid}`;
await expectAllowed(
  "follow allowed when target isPublic=true and follower not blacklisted",
  await commit(privFollower.token, [followWrite(privOwner.uid, privFollower.uid)]),
);
await expectDenied(
  "follow update denied to follower",
  await commit(privFollower.token, [followWrite(privOwner.uid, privFollower.uid)]),
);
await expectDenied(
  "follow update denied to owner",
  await commit(privOwner.token, [followWrite(privOwner.uid, privFollower.uid)]),
);
await expectAllowed(
  "follow get allowed to follower",
  await firestoreRequest(followDocPath, privFollower.token),
);
await expectAllowed(
  "follow get allowed to owner",
  await firestoreRequest(followDocPath, privOwner.token),
);
await expectDenied(
  "follow get denied to stranger",
  await firestoreRequest(followDocPath, privStranger.token),
);
await expectAllowed(
  "follow list allowed to follower",
  await queryFollows(privFollower.token, "followerUid", privFollower.uid),
);
await expectAllowed(
  "follow list allowed to owner",
  await queryFollows(privOwner.token, "ownerUid", privOwner.uid),
);
await expectDenied(
  "follow list denied to stranger querying owner followers",
  await queryFollows(privStranger.token, "ownerUid", privOwner.uid),
);
await expectDenied(
  "follow delete denied to stranger",
  await firestoreRequest(followDocPath, privStranger.token, { method: "DELETE" }),
);
await expectAllowed(
  "follow delete allowed to follower (unfollow)",
  await firestoreRequest(followDocPath, privFollower.token, { method: "DELETE" }),
);
await expectAllowed(
  "re-create follow for owner removal test",
  await commit(privFollower.token, [followWrite(privOwner.uid, privFollower.uid)]),
);
await expectAllowed(
  "follow delete allowed to owner (remove follower)",
  await firestoreRequest(followDocPath, privOwner.token, { method: "DELETE" }),
);

// 4. Instant revocation + automatic restore on Public -> Private -> Public & blacklist enforcement
await expectAllowed(
  "re-create follow for instant revocation test",
  await commit(privFollower.token, [followWrite(privOwner.uid, privFollower.uid)]),
);
await expectAllowed(
  "create accepted friendship for privFriend",
  await commit("owner", [friendshipWrite(privOwner.uid, privFriend.uid, "ACCEPTED")]),
);
const privSharedGuidePath = `users/${privOwner.uid}/savedGuides/guide-revocation`;
await expectAllowed(
  "public owner shares ALL_FOLLOWERS guide",
  await commit(privOwner.token, [
    savedGuideWrite(privOwner.uid, "guide-revocation", {
      monumentName: "Colosseum",
      photo: "bytes",
      shareAudience: "ALL_FOLLOWERS",
    }),
  ]),
);
await expectAllowed(
  "follower can get ALL_FOLLOWERS guide while owner is public",
  await firestoreRequest(privSharedGuidePath, privFollower.token),
);
await expectAllowed(
  "follower can list ALL_FOLLOWERS guide while owner is public",
  await runSavedGuidesQuery(privFollower.token, privOwner.uid, followersFilter),
);

// Toggle Public -> Private
await expectAllowed(
  "owner toggles isPublic=false",
  await commit(privOwner.token, [
    profileWrite(privOwner.uid, privOwnerName, { isPublic: false, allowFriendRequests: true }),
  ]),
);
await expectDenied(
  "follower get immediately denied after owner becomes private",
  await firestoreRequest(privSharedGuidePath, privFollower.token),
);
await expectDenied(
  "follower list immediately denied after owner becomes private",
  await runSavedGuidesQuery(privFollower.token, privOwner.uid, followersFilter),
);
await expectAllowed(
  "follow document remains in Firestore while owner is private",
  await firestoreRequest(followDocPath, privFollower.token),
);

// Toggle Private -> Public
await expectAllowed(
  "owner toggles isPublic=true again",
  await commit(privOwner.token, [
    profileWrite(privOwner.uid, privOwnerName, { isPublic: true, allowFriendRequests: true }),
  ]),
);
await expectAllowed(
  "follower get immediately restored when owner becomes public again",
  await firestoreRequest(privSharedGuidePath, privFollower.token),
);
await expectAllowed(
  "follower list immediately restored when owner becomes public again",
  await runSavedGuidesQuery(privFollower.token, privOwner.uid, followersFilter),
);

// Owner blacklists follower -> get & list denied even while owner is public
await expectAllowed(
  "owner blacklists follower",
  await commit(privOwner.token, [blockedUserWrite(privOwner.uid, privFollower.uid)]),
);
await expectDenied(
  "blacklisted follower get denied even while owner is public",
  await firestoreRequest(privSharedGuidePath, privFollower.token),
);
await expectDenied(
  "blacklisted follower list denied even while owner is public",
  await runSavedGuidesQuery(privFollower.token, privOwner.uid, followersFilter),
);

// Owner blacklists accepted friend -> accepted friend get & list denied by !isBlockedBy
await expectAllowed(
  "accepted friend can read ALL_FOLLOWERS guide before being blacklisted",
  await firestoreRequest(privSharedGuidePath, privFriend.token),
);
await expectAllowed(
  "owner blacklists accepted friend",
  await commit(privOwner.token, [blockedUserWrite(privOwner.uid, privFriend.uid)]),
);
await expectDenied(
  "blacklisted accepted friend get denied",
  await firestoreRequest(privSharedGuidePath, privFriend.token),
);
await expectDenied(
  "blacklisted accepted friend list denied",
  await runSavedGuidesQuery(privFriend.token, privOwner.uid, broadcastFilter),
);

// 5. blockedUsers CRUD & validation
const blockPath = `users/${privOwner.uid}/blockedUsers/${privOther.uid}`;
await expectAllowed(
  "owner can create blockedUsers entry",
  await commit(privOwner.token, [blockedUserWrite(privOwner.uid, privOther.uid)]),
);
await expectAllowed(
  "owner can get own blockedUsers entry",
  await firestoreRequest(blockPath, privOwner.token),
);
await expectAllowed(
  "owner can list own blockedUsers collection",
  await queryBlockedUsers(privOwner.token, privOwner.uid),
);
await expectDenied(
  "blocked user cannot get blockedUsers entry",
  await firestoreRequest(blockPath, privOther.token),
);
await expectDenied(
  "blocked user cannot list owner blockedUsers collection",
  await queryBlockedUsers(privOther.token, privOwner.uid),
);
await expectDenied(
  "blocked user cannot delete own blockedUsers entry",
  await firestoreRequest(blockPath, privOther.token, { method: "DELETE" }),
);
await expectDenied(
  "blocked user cannot create blockedUsers entry under owner",
  await commit(privOther.token, [blockedUserWrite(privOwner.uid, privStranger.uid)]),
);
await expectDenied(
  "stranger cannot get owner blockedUsers entry",
  await firestoreRequest(blockPath, privStranger.token),
);
await expectDenied(
  "stranger cannot list owner blockedUsers collection",
  await queryBlockedUsers(privStranger.token, privOwner.uid),
);
await expectDenied(
  "stranger cannot create blockedUsers entry under owner",
  await commit(privStranger.token, [blockedUserWrite(privOwner.uid, privStranger.uid)]),
);
await expectDenied(
  "stranger cannot delete owner blockedUsers entry",
  await firestoreRequest(blockPath, privStranger.token, { method: "DELETE" }),
);
await expectDenied(
  "self-block denied",
  await commit(privOwner.token, [blockedUserWrite(privOwner.uid, privOwner.uid)]),
);
await expectDenied(
  "blockedUsers update denied",
  await commit(privOwner.token, [blockedUserWrite(privOwner.uid, privOther.uid)]),
);
await expectDenied(
  "blockedUsers with mismatched blockedUid denied",
  await commit(privOwner.token, [
    blockedUserWrite(privOwner.uid, privStranger.uid, { blockedUid: privOther.uid }),
  ]),
);
await expectDenied(
  "blockedUsers with extra fields denied",
  await commit(privOwner.token, [
    blockedUserWrite(privOwner.uid, privStranger.uid, {
      blockedUid: privStranger.uid,
      reason: "spam",
    }),
  ]),
);
await expectAllowed(
  "owner can delete own blockedUsers entry",
  await firestoreRequest(blockPath, privOwner.token, { method: "DELETE" }),
);

// 6. Blocker-direction rules: blocker cannot send friend request or follow a user they blacklisted
const alice = await createUser();
const bob = await createUser();
const aliceName = `Alce_${alice.uid.slice(0, 8)}`;
const bobName = `BobU_${bob.uid.slice(0, 8)}`;

await expectAllowed(
  "register alice profile for blocker-direction tests",
  await commit(alice.token, [
    profileWrite(alice.uid, aliceName, { isPublic: false, allowFriendRequests: true }),
    claimWrite(alice.uid, aliceName),
  ]),
);
await expectAllowed(
  "register public bob profile for blocker-direction tests",
  await commit(bob.token, [
    profileWrite(bob.uid, bobName, { isPublic: true, allowFriendRequests: true }),
    claimWrite(bob.uid, bobName),
  ]),
);
await expectAllowed(
  "alice blacklists bob",
  await commit(alice.token, [blockedUserWrite(alice.uid, bob.uid)]),
);
await expectDenied(
  "blocker alice denied creating friend request to blacklisted bob",
  await commit(alice.token, [friendshipWrite(alice.uid, bob.uid)]),
);
await expectDenied(
  "blocker alice denied following blacklisted public bob",
  await commit(alice.token, [followWrite(bob.uid, alice.uid)]),
);
await expectAllowed(
  "alice unblocks bob",
  await firestoreRequest(`users/${alice.uid}/blockedUsers/${bob.uid}`, alice.token, {
    method: "DELETE",
  }),
);
await expectAllowed(
  "alice can send friend request to bob after unblocking",
  await commit(alice.token, [friendshipWrite(alice.uid, bob.uid)]),
);
await expectAllowed(
  "alice can follow public bob after unblocking",
  await commit(alice.token, [followWrite(bob.uid, alice.uid)]),
);

// --- PR #284: users/{ownerUid}/wishlist/{monumentKey} rules tests ---

function wishlistWrite(ownerUid, monumentKey, data) {
  return {
    update: {
      name: documentName(`users/${ownerUid}/wishlist/${monumentKey}`),
      fields: fields(data),
    },
  };
}

async function queryWishlist(token, ownerUid) {
  const headers = { "Content-Type": "application/json" };
  if (token) headers.Authorization = `Bearer ${token}`;
  return fetch(`${firestoreBase}/users/${ownerUid}:runQuery`, {
    method: "POST",
    headers,
    body: JSON.stringify({
      structuredQuery: {
        from: [{ collectionId: "wishlist" }],
      },
    }),
  });
}

async function unauthFirestoreRequest(path, options = {}) {
  const url = path.startsWith(":") ? `${firestoreBase}${path}` : `${firestoreBase}/${path}`;
  return fetch(url, {
    ...options,
    headers: {
      ...(options.body ? { "Content-Type": "application/json" } : {}),
      ...options.headers,
    },
  });
}

const wlOwner = await createUser();
const wlFriend = await createUser();
const wlPending = await createUser();
const wlFollower = await createUser();
const wlStranger = await createUser();

const wlOwnerName = `WlOwn_${wlOwner.uid.slice(0, 8)}`;
const wlFriendName = `WlFrd_${wlFriend.uid.slice(0, 8)}`;
const wlPendingName = `WlPnd_${wlPending.uid.slice(0, 8)}`;
const wlFollowerName = `WlFol_${wlFollower.uid.slice(0, 8)}`;

await expectAllowed(
  "register wlOwner profile as public",
  await commit(wlOwner.token, [
    profileWrite(wlOwner.uid, wlOwnerName, { isPublic: true, allowFriendRequests: true }),
    claimWrite(wlOwner.uid, wlOwnerName),
  ]),
);
await expectAllowed(
  "register wlFriend profile",
  await commit(wlFriend.token, [
    profileWrite(wlFriend.uid, wlFriendName, { isPublic: false, allowFriendRequests: true }),
    claimWrite(wlFriend.uid, wlFriendName),
  ]),
);
await expectAllowed(
  "register wlPending profile",
  await commit(wlPending.token, [
    profileWrite(wlPending.uid, wlPendingName, { isPublic: false, allowFriendRequests: true }),
    claimWrite(wlPending.uid, wlPendingName),
  ]),
);
await expectAllowed(
  "register wlFollower profile",
  await commit(wlFollower.token, [
    profileWrite(wlFollower.uid, wlFollowerName, { isPublic: false, allowFriendRequests: true }),
    claimWrite(wlFollower.uid, wlFollowerName),
  ]),
);

// Establish accepted friendship (wlOwner <-> wlFriend), pending request (wlOwner <-> wlPending), and follow (wlFollower -> wlOwner)
await expectAllowed(
  "set up wishlist test relationships",
  await commit("owner", [
    friendshipWrite(wlOwner.uid, wlFriend.uid, "ACCEPTED"),
    friendshipWrite(wlPending.uid, wlOwner.uid, "PENDING"),
  ]),
);
await expectAllowed(
  "wlFollower follows public wlOwner",
  await commit(wlFollower.token, [followWrite(wlOwner.uid, wlFollower.uid)]),
);

const wlKeyNoLoc = `ref_${wlFriend.uid}~guide-noloc`;
const wlKeyLoc = "48858_2294";
const wlBaseItem = (monumentKey = wlKeyLoc, overrides = {}) => ({
  monumentKey,
  sourceOwnerUid: wlFriend.uid,
  sourceGuideId: "guide-eiffel",
  monumentName: "Eiffel Tower",
  addedAt: 1700000000000,
  ...overrides,
});

// 1. Owner CRUD
const wlNoLocPath = `users/${wlOwner.uid}/wishlist/${wlKeyNoLoc}`;
const wlLocPath = `users/${wlOwner.uid}/wishlist/${wlKeyLoc}`;

await expectAllowed(
  "wishlist owner can create item without location",
  await commit(wlOwner.token, [wishlistWrite(wlOwner.uid, wlKeyNoLoc, wlBaseItem(wlKeyNoLoc))]),
);
await expectAllowed(
  "wishlist owner can create item with valid location",
  await commit(wlOwner.token, [
    wishlistWrite(
      wlOwner.uid,
      wlKeyLoc,
      wlBaseItem(wlKeyLoc, { location: { latitude: 48.8584, longitude: 2.2945 } }),
    ),
  ]),
);
await expectAllowed(
  "wishlist owner can create item keyed by Wikidata QID",
  await commit(wlOwner.token, [wishlistWrite(wlOwner.uid, "Q243", wlBaseItem("Q243"))]),
);
await expectAllowed(
  "wishlist owner can update item",
  await commit(wlOwner.token, [
    wishlistWrite(
      wlOwner.uid,
      wlKeyLoc,
      wlBaseItem(wlKeyLoc, {
        monumentName: "Tour Eiffel",
        location: { latitude: 48.8584, longitude: 2.2945 },
      }),
    ),
  ]),
);
await expectAllowed(
  "wishlist owner can get own item",
  await firestoreRequest(wlLocPath, wlOwner.token),
);
await expectAllowed(
  "wishlist owner can list own wishlist",
  await queryWishlist(wlOwner.token, wlOwner.uid),
);
await expectAllowed(
  "wishlist owner can delete own item",
  await firestoreRequest(wlNoLocPath, wlOwner.token, { method: "DELETE" }),
);

// 2. Schema validation (all denied)
await expectDenied(
  "wishlist rejects extra photo bytes field",
  await commit(wlOwner.token, [
    wishlistWrite(
      wlOwner.uid,
      "schema-photo",
      wlBaseItem("schema-photo", { photo: new Uint8Array([1, 2, 3, 4]) }),
    ),
  ]),
);
await expectDenied(
  "wishlist rejects extra unknown field (history)",
  await commit(wlOwner.token, [
    wishlistWrite(
      wlOwner.uid,
      "schema-history",
      wlBaseItem("schema-history", { history: "Built in 1889." }),
    ),
  ]),
);
await expectDenied(
  "wishlist rejects missing monumentName",
  await commit(wlOwner.token, [
    wishlistWrite(wlOwner.uid, "schema-no-name", {
      monumentKey: "schema-no-name",
      sourceOwnerUid: wlFriend.uid,
      sourceGuideId: "guide-1",
      addedAt: 1700000000000,
    }),
  ]),
);
await expectDenied(
  "wishlist rejects missing addedAt",
  await commit(wlOwner.token, [
    wishlistWrite(wlOwner.uid, "schema-no-time", {
      monumentKey: "schema-no-time",
      sourceOwnerUid: wlFriend.uid,
      sourceGuideId: "guide-1",
      monumentName: "Louvre",
    }),
  ]),
);
await expectDenied(
  "wishlist rejects mismatched monumentKey field vs document ID",
  await commit(wlOwner.token, [
    wishlistWrite(wlOwner.uid, "schema-doc-id", wlBaseItem("different-key")),
  ]),
);
await expectDenied(
  "wishlist rejects invalid monumentKey document ID with dot",
  await commit(wlOwner.token, [
    wishlistWrite(wlOwner.uid, "invalid.key", wlBaseItem("invalid.key")),
  ]),
);
await expectDenied(
  "wishlist rejects invalid monumentKey document ID with space",
  await commit(wlOwner.token, [
    wishlistWrite(wlOwner.uid, "invalid key", wlBaseItem("invalid key")),
  ]),
);
await expectDenied(
  "wishlist rejects empty sourceGuideId",
  await commit(wlOwner.token, [
    wishlistWrite(wlOwner.uid, "schema-empty-gid", wlBaseItem("schema-empty-gid", { sourceGuideId: "" })),
  ]),
);
await expectDenied(
  "wishlist rejects sourceGuideId > 128 chars",
  await commit(wlOwner.token, [
    wishlistWrite(
      wlOwner.uid,
      "schema-long-gid",
      wlBaseItem("schema-long-gid", { sourceGuideId: "g".repeat(129) }),
    ),
  ]),
);
await expectDenied(
  "wishlist rejects empty monumentName",
  await commit(wlOwner.token, [
    wishlistWrite(wlOwner.uid, "schema-empty-name", wlBaseItem("schema-empty-name", { monumentName: "" })),
  ]),
);
await expectDenied(
  "wishlist rejects monumentName > 200 chars",
  await commit(wlOwner.token, [
    wishlistWrite(
      wlOwner.uid,
      "schema-long-name",
      wlBaseItem("schema-long-name", { monumentName: "M".repeat(201) }),
    ),
  ]),
);
await expectDenied(
  "wishlist rejects empty sourceOwnerUid",
  await commit(wlOwner.token, [
    wishlistWrite(wlOwner.uid, "schema-empty-owner", wlBaseItem("schema-empty-owner", { sourceOwnerUid: "" })),
  ]),
);
await expectDenied(
  "wishlist rejects invalid sourceOwnerUid characters",
  await commit(wlOwner.token, [
    wishlistWrite(
      wlOwner.uid,
      "schema-bad-owner",
      wlBaseItem("schema-bad-owner", { sourceOwnerUid: "bad/owner" }),
    ),
  ]),
);
await expectDenied(
  "wishlist rejects negative addedAt",
  await commit(wlOwner.token, [
    wishlistWrite(wlOwner.uid, "schema-neg-time", wlBaseItem("schema-neg-time", { addedAt: -1 })),
  ]),
);
await expectDenied(
  "wishlist rejects non-integer addedAt",
  await commit(wlOwner.token, [
    wishlistWrite(wlOwner.uid, "schema-str-time", wlBaseItem("schema-str-time", { addedAt: "1700000" })),
  ]),
);
await expectDenied(
  "wishlist rejects location with latitude > 90",
  await commit(wlOwner.token, [
    wishlistWrite(
      wlOwner.uid,
      "schema-bad-lat",
      wlBaseItem("schema-bad-lat", { location: { latitude: 95, longitude: 2.0 } }),
    ),
  ]),
);
await expectDenied(
  "wishlist rejects location with longitude < -180",
  await commit(wlOwner.token, [
    wishlistWrite(
      wlOwner.uid,
      "schema-bad-lng",
      wlBaseItem("schema-bad-lng", { location: { latitude: 48.0, longitude: -181 } }),
    ),
  ]),
);
await expectDenied(
  "wishlist rejects location missing longitude",
  await commit(wlOwner.token, [
    wishlistWrite(
      wlOwner.uid,
      "schema-missing-lng",
      wlBaseItem("schema-missing-lng", { location: { latitude: 48.0 } }),
    ),
  ]),
);
await expectDenied(
  "wishlist rejects location with extra key",
  await commit(wlOwner.token, [
    wishlistWrite(
      wlOwner.uid,
      "schema-extra-loc",
      wlBaseItem("schema-extra-loc", {
        location: { latitude: 48.0, longitude: 2.0, altitude: 100 },
      }),
    ),
  ]),
);

// 3. Friend & Blocklist matrix
await expectAllowed(
  "accepted non-blocked friend can get owner wishlist item",
  await firestoreRequest(wlLocPath, wlFriend.token),
);
await expectAllowed(
  "accepted non-blocked friend can list owner wishlist",
  await queryWishlist(wlFriend.token, wlOwner.uid),
);
await expectDenied(
  "accepted friend cannot create item in owner wishlist",
  await commit(wlFriend.token, [wishlistWrite(wlOwner.uid, "friend-create", wlBaseItem("friend-create"))]),
);
await expectDenied(
  "accepted friend cannot update item in owner wishlist",
  await commit(wlFriend.token, [
    wishlistWrite(wlOwner.uid, wlKeyLoc, wlBaseItem(wlKeyLoc, { monumentName: "Hijacked" })),
  ]),
);
await expectDenied(
  "accepted friend cannot delete item in owner wishlist",
  await firestoreRequest(wlLocPath, wlFriend.token, { method: "DELETE" }),
);

await expectDenied(
  "pending friend cannot get owner wishlist item",
  await firestoreRequest(wlLocPath, wlPending.token),
);
await expectDenied(
  "pending friend cannot list owner wishlist",
  await queryWishlist(wlPending.token, wlOwner.uid),
);

// Block accepted friend while friendship document still exists
await expectAllowed(
  "wlOwner blocks accepted friend",
  await commit(wlOwner.token, [blockedUserWrite(wlOwner.uid, wlFriend.uid)]),
);
await expectDenied(
  "blocked accepted friend immediately denied get on owner wishlist",
  await firestoreRequest(wlLocPath, wlFriend.token),
);
await expectDenied(
  "blocked accepted friend immediately denied list on owner wishlist",
  await queryWishlist(wlFriend.token, wlOwner.uid),
);

// 4. Public / Follower / Revocation matrix
await expectAllowed(
  "follower of public owner can get wishlist item",
  await firestoreRequest(wlLocPath, wlFollower.token),
);
await expectAllowed(
  "follower of public owner can list wishlist",
  await queryWishlist(wlFollower.token, wlOwner.uid),
);
await expectDenied(
  "follower cannot create item in owner wishlist",
  await commit(wlFollower.token, [
    wishlistWrite(wlOwner.uid, "follower-create", wlBaseItem("follower-create")),
  ]),
);
await expectDenied(
  "follower cannot update item in owner wishlist",
  await commit(wlFollower.token, [
    wishlistWrite(wlOwner.uid, wlKeyLoc, wlBaseItem(wlKeyLoc, { monumentName: "Hijacked" })),
  ]),
);
await expectDenied(
  "follower cannot delete item in owner wishlist",
  await firestoreRequest(wlLocPath, wlFollower.token, { method: "DELETE" }),
);

// Owner toggles Public -> Private -> immediately revoked
await expectAllowed(
  "wlOwner toggles account to private",
  await commit(wlOwner.token, [
    profileWrite(wlOwner.uid, wlOwnerName, { isPublic: false, allowFriendRequests: true }),
  ]),
);
await expectDenied(
  "follower immediately denied get after owner becomes private",
  await firestoreRequest(wlLocPath, wlFollower.token),
);
await expectDenied(
  "follower immediately denied list after owner becomes private",
  await queryWishlist(wlFollower.token, wlOwner.uid),
);

// Owner toggles back to Public, then blocks follower -> immediately denied
await expectAllowed(
  "wlOwner toggles account back to public",
  await commit(wlOwner.token, [
    profileWrite(wlOwner.uid, wlOwnerName, { isPublic: true, allowFriendRequests: true }),
  ]),
);
await expectAllowed(
  "wlOwner blocks follower while public",
  await commit(wlOwner.token, [blockedUserWrite(wlOwner.uid, wlFollower.uid)]),
);
await expectDenied(
  "blocked follower immediately denied get while owner is public",
  await firestoreRequest(wlLocPath, wlFollower.token),
);
await expectDenied(
  "blocked follower immediately denied list while owner is public",
  await queryWishlist(wlFollower.token, wlOwner.uid),
);

// 5. Stranger & unauthenticated
await expectDenied(
  "stranger cannot get owner wishlist item",
  await firestoreRequest(wlLocPath, wlStranger.token),
);
await expectDenied(
  "stranger cannot list owner wishlist",
  await queryWishlist(wlStranger.token, wlOwner.uid),
);
await expectDenied(
  "stranger cannot create owner wishlist item",
  await commit(wlStranger.token, [
    wishlistWrite(wlOwner.uid, "stranger-create", wlBaseItem("stranger-create")),
  ]),
);
await expectDenied(
  "stranger cannot delete owner wishlist item",
  await firestoreRequest(wlLocPath, wlStranger.token, { method: "DELETE" }),
);

await expectDenied(
  "unauthenticated client cannot get wishlist item",
  await unauthFirestoreRequest(wlLocPath),
);
await expectDenied(
  "unauthenticated client cannot list wishlist",
  await queryWishlist(null, wlOwner.uid),
);
await expectDenied(
  "unauthenticated client cannot create wishlist item",
  await unauthFirestoreRequest(":commit", {
    method: "POST",
    body: JSON.stringify({
      writes: [wishlistWrite(wlOwner.uid, "unauth-create", wlBaseItem("unauth-create"))],
    }),
  }),
);
await expectDenied(
  "unauthenticated client cannot delete wishlist item",
  await unauthFirestoreRequest(wlLocPath, { method: "DELETE" }),
);

// 6. Monument key length boundary (261-char max fallback key allowed; 262-char key denied)
const wlMaxFallbackKey = `ref_${"a".repeat(128)}~${"b".repeat(128)}`;
const wlMaxFallbackPath = `users/${wlOwner.uid}/wishlist/${wlMaxFallbackKey}`;
await expectAllowed(
  "wishlist owner can create item with 261-char max fallback key",
  await commit(wlOwner.token, [
    wishlistWrite(wlOwner.uid, wlMaxFallbackKey, wlBaseItem(wlMaxFallbackKey)),
  ]),
);
await expectAllowed(
  "wishlist owner can delete item with 261-char max fallback key",
  await firestoreRequest(wlMaxFallbackPath, wlOwner.token, { method: "DELETE" }),
);
const wlOverMaxKey = "k".repeat(262);
await expectDenied(
  "wishlist rejects 262-char monumentKey exceeding max length",
  await commit(wlOwner.token, [
    wishlistWrite(wlOwner.uid, wlOverMaxKey, wlBaseItem(wlOverMaxKey)),
  ]),
);





// --- publicProfiles verifiedMonumentCount and users/{uid}/verifiedMonuments rules tests ---

function verifiedMonumentWrite(uid, monumentId, data = {}) {
  return {
    update: {
      name: documentName(`users/${uid}/verifiedMonuments/${monumentId}`),
      fields: fields(data),
    },
  };
}

function verifiedMonumentCountWrite(uid, count) {
  return {
    update: {
      name: documentName(`publicProfiles/${uid}`),
      fields: fields({ verifiedMonumentCount: count }),
    },
    updateMask: { fieldPaths: ["verifiedMonumentCount"] },
  };
}

function leaderboardStateWrite(uid, lastVerifiedMonumentId) {
  return {
    update: {
      name: documentName(`users/${uid}/leaderboard/state`),
      fields: fields({ lastVerifiedMonumentId }),
    },
  };
}

function usernameOnlyProfileWrite(uid, username) {
  return {
    update: {
      name: documentName(`publicProfiles/${uid}`),
      fields: fields({ uid, username, usernameLower: username.toLowerCase() }),
    },
    updateMask: { fieldPaths: ["uid", "username", "usernameLower"] },
  };
}

const counter = await createUser();
const rival = await createUser();
const counterMonumentPath = `users/${counter.uid}/verifiedMonuments/48858_2294`;
const counterStatePath = `users/${counter.uid}/leaderboard/state`;

await expectAllowed(
  "counter registers a profile",
  await commit(counter.token, [profileWrite(counter.uid, "Counter"), claimWrite(counter.uid, "Counter")]),
);
await expectAllowed(
  "rival registers a profile",
  await commit(rival.token, [profileWrite(rival.uid, "Rival"), claimWrite(rival.uid, "Rival")]),
);
await expectDenied(
  "profile cannot be created with a verified monument count",
  await commit(stranger.token, [
    {
      update: {
        name: documentName(`publicProfiles/${stranger.uid}`),
        fields: fields({
          uid: stranger.uid,
          username: "Stranger",
          usernameLower: "stranger",
          verifiedMonumentCount: 100,
        }),
      },
    },
    claimWrite(stranger.uid, "Stranger"),
  ]),
);

await expectAllowed(
  "first verified monument is recorded with its pointer and an increment to 1",
  await commit(counter.token, [
    verifiedMonumentWrite(counter.uid, "48858_2294"),
    leaderboardStateWrite(counter.uid, "48858_2294"),
    verifiedMonumentCountWrite(counter.uid, 1),
  ]),
);
await expectAllowed(
  "owner can read their counted monument",
  await firestoreRequest(counterMonumentPath, counter.token),
);
await expectDenied(
  "another user cannot read a counted monument",
  await firestoreRequest(counterMonumentPath, rival.token),
);
await expectAllowed(
  "owner can read their leaderboard pointer",
  await firestoreRequest(counterStatePath, counter.token),
);
await expectDenied(
  "another user cannot read the leaderboard pointer",
  await firestoreRequest(counterStatePath, rival.token),
);
await expectDenied(
  "a counted monument cannot be recorded again",
  await commit(counter.token, [
    verifiedMonumentWrite(counter.uid, "48858_2294"),
    leaderboardStateWrite(counter.uid, "48858_2294"),
    verifiedMonumentCountWrite(counter.uid, 2),
  ]),
);
await expectDenied(
  "a counted monument cannot be created without an increment",
  await commit(counter.token, [verifiedMonumentWrite(counter.uid, "48874_2295")]),
);
await expectDenied(
  "a counted monument and its pointer cannot be created without an increment",
  await commit(counter.token, [
    verifiedMonumentWrite(counter.uid, "48874_2295"),
    leaderboardStateWrite(counter.uid, "48874_2295"),
  ]),
);
await expectDenied(
  "the count cannot be incremented without a new counted monument",
  await commit(counter.token, [verifiedMonumentCountWrite(counter.uid, 2)]),
);
await expectDenied(
  "the count and pointer cannot change without the counted monument they name",
  await commit(counter.token, [
    leaderboardStateWrite(counter.uid, "48874_2295"),
    verifiedMonumentCountWrite(counter.uid, 2),
  ]),
);
await expectDenied(
  "a pointer to an already counted monument does not allow another increment",
  await commit(counter.token, [
    leaderboardStateWrite(counter.uid, "48858_2294"),
    verifiedMonumentCountWrite(counter.uid, 2),
  ]),
);
await expectDenied(
  "a new counted monument needs the pointer to name it",
  await commit(counter.token, [
    verifiedMonumentWrite(counter.uid, "48874_2295"),
    verifiedMonumentCountWrite(counter.uid, 2),
  ]),
);
await expectDenied(
  "one increment cannot create two counted monuments",
  await commit(counter.token, [
    verifiedMonumentWrite(counter.uid, "48874_2295"),
    verifiedMonumentWrite(counter.uid, "48880_2300"),
    leaderboardStateWrite(counter.uid, "48874_2295"),
    verifiedMonumentCountWrite(counter.uid, 2),
  ]),
);
await expectDenied(
  "the pointer cannot be written on its own",
  await commit(counter.token, [leaderboardStateWrite(counter.uid, "48874_2295")]),
);
await expectDenied(
  "the pointer cannot be deleted",
  await firestoreRequest(counterStatePath, counter.token, { method: "DELETE" }),
);
await expectDenied(
  "the count cannot jump by more than one",
  await commit(counter.token, [
    verifiedMonumentWrite(counter.uid, "48874_2295"),
    leaderboardStateWrite(counter.uid, "48874_2295"),
    verifiedMonumentCountWrite(counter.uid, 3),
  ]),
);
await expectDenied(
  "a counted monument cannot hold data",
  await commit(counter.token, [
    verifiedMonumentWrite(counter.uid, "48874_2295", { latitude: 48.8738 }),
    leaderboardStateWrite(counter.uid, "48874_2295"),
    verifiedMonumentCountWrite(counter.uid, 2),
  ]),
);
await expectDenied(
  "a counted monument ID must be a monument key",
  await commit(counter.token, [
    verifiedMonumentWrite(counter.uid, "saved-guide-id"),
    leaderboardStateWrite(counter.uid, "saved-guide-id"),
    verifiedMonumentCountWrite(counter.uid, 2),
  ]),
);
await expectDenied(
  "another user cannot record a monument for the owner",
  await commit(rival.token, [
    verifiedMonumentWrite(counter.uid, "48874_2295"),
    leaderboardStateWrite(counter.uid, "48874_2295"),
    verifiedMonumentCountWrite(counter.uid, 2),
  ]),
);
await expectDenied(
  "another user cannot change the owner's count",
  await commit(rival.token, [verifiedMonumentCountWrite(counter.uid, 2)]),
);
await expectDenied(
  "a counted monument cannot be deleted",
  await firestoreRequest(counterMonumentPath, counter.token, { method: "DELETE" }),
);
await expectDenied(
  "a username change cannot reset the count",
  await commit(counter.token, [
    profileWrite(counter.uid, "CounterNew"),
    claimWrite(counter.uid, "CounterNew"),
    { delete: documentName("usernameClaims/counter") },
  ]),
);
await expectAllowed(
  "a username change keeps the count",
  await commit(counter.token, [
    usernameOnlyProfileWrite(counter.uid, "CounterNew"),
    claimWrite(counter.uid, "CounterNew"),
    { delete: documentName("usernameClaims/counter") },
  ]),
);
await expectAllowed(
  "a distinct monument with its pointer increments the count to 2",
  await commit(counter.token, [
    verifiedMonumentWrite(counter.uid, "48874_2295"),
    leaderboardStateWrite(counter.uid, "48874_2295"),
    verifiedMonumentCountWrite(counter.uid, 2),
  ]),
);
const counterProfile = await expectAllowed(
  "any signed-in user can read the verified monument count on a public profile",
  await firestoreRequest(`publicProfiles/${counter.uid}`, rival.token),
);
if (
  counterProfile.fields.verifiedMonumentCount.integerValue !== "2" ||
  counterProfile.fields.username.stringValue !== "CounterNew"
) {
  throw new Error(`Unexpected counter profile: ${JSON.stringify(counterProfile.fields)}`);
}
console.log("PASS the profile keeps the username and a count of 2");

// --- privacy hardening (#272) ---

await expectDenied(
  "removed todos collection cannot be written",
  await commit(guideOwner.token, [
    {
      update: {
        name: documentName("todos/leftover"),
        fields: fields({ ownerId: guideOwner.uid }),
      },
    },
  ]),
);

await expectDenied(
  "stranger cannot list another user's saved guides",
  await runSavedGuidesQuery(strangerUser.token, guideOwner.uid),
);

const selectedForFriendFilter = (uid) => ({
  compositeFilter: {
    op: "AND",
    filters: [
      {
        fieldFilter: {
          field: { fieldPath: "shareAudience" },
          op: "EQUAL",
          value: { stringValue: "SELECTED_FRIENDS" },
        },
      },
      {
        fieldFilter: {
          field: { fieldPath: "sharedWithUids" },
          op: "ARRAY_CONTAINS",
          value: { stringValue: uid },
        },
      },
    ],
  },
});
await expectDenied(
  "non-recipient friend cannot query another recipient's SELECTED_FRIENDS guides",
  await runSavedGuidesQuery(unlistedFriend.token, guideOwner.uid, selectedForFriendFilter(friend.uid)),
);
const ownSelectedBody = await expectAllowed(
  "friend can query the SELECTED_FRIENDS guides shared with them",
  await runSavedGuidesQuery(
    unlistedFriend.token,
    guideOwner.uid,
    selectedForFriendFilter(unlistedFriend.uid),
  ),
);
if (ownSelectedBody.some((result) => result.document?.name.endsWith("/guide-selected"))) {
  throw new Error("A non-recipient friend's query returned a guide not shared with them.");
}
console.log("PASS non-recipient friend's query omits the guide not shared with them");

const installationsPath = `notificationInstallations/${guideOwner.uid}/installations`;
await expectAllowed(
  "guide owner can register a notification installation",
  await commit(guideOwner.token, [notificationInstallationWrite(guideOwner.uid, "privacy-fid")]),
);
await expectDenied(
  "owner cannot read their notification installation",
  await firestoreRequest(`${installationsPath}/privacy-fid`, guideOwner.token),
);
await expectDenied(
  "owner cannot list their notification installations",
  await firestoreRequest(installationsPath, guideOwner.token),
);
await expectDenied(
  "friend cannot read another user's notification installation",
  await firestoreRequest(`${installationsPath}/privacy-fid`, friend.token),
);

// users/{uid} holds the email address. Seed it as admin so the reads target a real document.
const userDocumentPath = `users/${guideOwner.uid}`;
await expectAllowed(
  "admin can seed a user document",
  await commit("owner", [
    {
      update: {
        name: documentName(userDocumentPath),
        fields: fields({ email: "owner@example.test" }),
      },
    },
  ]),
);
await expectAllowed(
  "owner can read their user document",
  await firestoreRequest(userDocumentPath, guideOwner.token),
);
await expectDenied(
  "friend cannot read another user's email",
  await firestoreRequest(userDocumentPath, friend.token),
);
await expectDenied(
  "stranger cannot read another user's email",
  await firestoreRequest(userDocumentPath, strangerUser.token),
);

const guideOwnerClaim = `owner_${guideOwner.uid.slice(0, 8)}`.toLowerCase();
const unauthenticatedPaths = [
  `publicProfiles/${guideOwner.uid}`,
  `usernameClaims/${guideOwnerClaim}`,
  `friendships/${[guideOwner.uid, friend.uid].sort().join("~")}`,
  `follows/${guideOwner.uid}~${follower.uid}`,
  `${installationsPath}/privacy-fid`,
  userDocumentPath,
  `users/${guideOwner.uid}/blockedUsers/${strangerUser.uid}`,
  `users/${guideOwner.uid}/wishlist/48858_2294`,
  allFriendsGuidePath,
  counterMonumentPath,
  `users/${counter.uid}/leaderboard/state`,
];
for (const path of unauthenticatedPaths) {
  await expectDenied(
    `unauthenticated client cannot read ${path.split("/")[0]} (${path})`,
    await firestoreRequest(path, null),
  );
}
for (const collection of ["publicProfiles", "usernameClaims", "friendships"]) {
  await expectDenied(
    `unauthenticated client cannot list ${collection}`,
    await firestoreRequest(collection, null),
  );
}

// publicProfiles is readable by every signed-in user, so its fields are locked down.
const minimal = await createUser();
const minimalName = `Min_${minimal.uid.slice(0, 8)}`;
const profileWith = (extra) => ({
  update: {
    name: documentName(`publicProfiles/${minimal.uid}`),
    fields: fields({
      uid: minimal.uid,
      username: minimalName,
      usernameLower: minimalName.toLowerCase(),
      ...extra,
    }),
  },
});
for (const field of ["email", "displayName", "location"]) {
  await expectDenied(
    `public profile cannot be created with ${field}`,
    await commit(minimal.token, [
      profileWith({ [field]: "personal" }),
      claimWrite(minimal.uid, minimalName),
    ]),
  );
}
await expectAllowed(
  "public profile can be created with only the identity fields",
  await commit(minimal.token, [profileWith({}), claimWrite(minimal.uid, minimalName)]),
);
for (const field of ["email", "displayName", "location"]) {
  await expectDenied(
    `public profile cannot be updated to add ${field}`,
    await commit(minimal.token, [profileWith({ [field]: "personal" })]),
  );
}
await expectDenied(
  "public profile avatar must be bytes",
  await commit(minimal.token, [profileWith({ avatar: "https://example.test/me.jpg" })]),
);
await expectDenied(
  "public profile avatar cannot exceed 200 KB",
  await commit(minimal.token, [profileWith({ avatar: Buffer.alloc(204801) })]),
);
await expectAllowed(
  "public profile accepts an avatar of 200 KB",
  await commit(minimal.token, [profileWith({ avatar: Buffer.alloc(204800) })]),
);

// --- list access after a recipient dismissal ---

// Writes only the two fields the recipient dismissal rule allows.
function dismissalWrite(ownerUid, guideId, sharedWithUids, dismissedByUids) {
  return {
    update: {
      name: documentName(`users/${ownerUid}/savedGuides/${guideId}`),
      fields: fields({ sharedWithUids, dismissedByUids }),
    },
    updateMask: { fieldPaths: ["sharedWithUids", "dismissedByUids"] },
  };
}

async function expectListed(label, response, guideId, listed) {
  const body = await expectAllowed(`${label}: query allowed`, response);
  const found = body.some((result) => result.document?.name.endsWith(`/savedGuides/${guideId}`));
  if (found !== listed) throw new Error(`${label}: expected listed=${listed}, got ${found}.`);
  console.log(`PASS ${label}`);
}

// SELECTED_FRIENDS: dismissal removes the UID from sharedWithUids, so lists enforce it.
await expectAllowed(
  "owner can share a guide with two selected friends",
  await commit(guideOwner.token, [
    savedGuideWrite(guideOwner.uid, "list-dismiss-selected", {
      monumentName: "Dismissed Selected Monument",
      shareAudience: "SELECTED_FRIENDS",
      sharedWithUids: [friend.uid, unlistedFriend.uid],
    }),
  ]),
);
await expectAllowed(
  "selected friend can dismiss the guide",
  await commit(friend.token, [
    dismissalWrite(guideOwner.uid, "list-dismiss-selected", [unlistedFriend.uid], [friend.uid]),
  ]),
);
await expectListed(
  "dismissed SELECTED_FRIENDS guide is not listed for the dismisser",
  await runSavedGuidesQuery(friend.token, guideOwner.uid, selectedForFriendFilter(friend.uid)),
  "list-dismiss-selected",
  false,
);
await expectDenied(
  "dismisser cannot list through another recipient's filter",
  await runSavedGuidesQuery(
    friend.token,
    guideOwner.uid,
    selectedForFriendFilter(unlistedFriend.uid),
  ),
);
await expectDenied(
  "dismisser cannot list by dropping the recipient filter",
  await runSavedGuidesQuery(friend.token, guideOwner.uid, {
    fieldFilter: {
      field: { fieldPath: "shareAudience" },
      op: "EQUAL",
      value: { stringValue: "SELECTED_FRIENDS" },
    },
  }),
);
await expectListed(
  "dismissed SELECTED_FRIENDS guide is still listed for the other recipient",
  await runSavedGuidesQuery(
    unlistedFriend.token,
    guideOwner.uid,
    selectedForFriendFilter(unlistedFriend.uid),
  ),
  "list-dismiss-selected",
  true,
);

// KNOWN LIMIT, tracked in #305 (see canListSharedGuides): these audiences are still listed after
// dismissal. These checks record current behaviour. Replace them when lists enforce dismissal.
for (const [audience, recipient] of [
  ["ALL_FRIENDS", friend],
  ["ALL_FOLLOWERS", follower],
]) {
  const guideId = `list-dismiss-${audience.toLowerCase()}`;
  await expectAllowed(
    `owner can create a ${audience} guide to dismiss`,
    await commit(guideOwner.token, [
      savedGuideWrite(guideOwner.uid, guideId, {
        monumentName: "Dismissed Broadcast Monument",
        shareAudience: audience,
      }),
    ]),
  );
  await expectAllowed(
    `${audience} recipient can dismiss the guide`,
    await commit(recipient.token, [
      dismissalWrite(guideOwner.uid, guideId, [], [recipient.uid]),
    ]),
  );
  await expectDenied(
    `dismissed ${audience} guide is denied on direct read`,
    await firestoreRequest(`users/${guideOwner.uid}/savedGuides/${guideId}`, recipient.token),
  );
  await expectListed(
    `KNOWN LIMIT: dismissed ${audience} guide is still listed`,
    await runSavedGuidesQuery(recipient.token, guideOwner.uid, {
      fieldFilter: {
        field: { fieldPath: "shareAudience" },
        op: "EQUAL",
        value: { stringValue: audience },
      },
    }),
    guideId,
    true,
  );
}


// --- PR #336: users/{ownerUid}/achievements/{achievementId} rules tests ---

function achievementCreateWrite(ownerUid, achievementId, data = { id: achievementId }) {
  return {
    update: {
      name: documentName(`users/${ownerUid}/achievements/${achievementId}`),
      fields: fields(data),
    },
    updateTransforms: [{ fieldPath: "unlockedAt", setToServerValue: "REQUEST_TIME" }],
  };
}

async function queryAchievements(token, ownerUid) {
  return firestoreRequest(`users/${ownerUid}:runQuery`, token, {
    method: "POST",
    body: JSON.stringify({
      structuredQuery: {
        from: [{ collectionId: "achievements" }],
      },
    }),
  });
}

const achOwner = await createUser();
const achFriend = await createUser();
const achFollower = await createUser();
const achStranger = await createUser();

const achOwnerName = `AchOwn_${achOwner.uid.slice(0, 8)}`;
const achFriendName = `AchFrd_${achFriend.uid.slice(0, 8)}`;
const achFollowerName = `AchFol_${achFollower.uid.slice(0, 8)}`;

await expectAllowed(
  "register achOwner profile as public",
  await commit(achOwner.token, [
    profileWrite(achOwner.uid, achOwnerName, { isPublic: true, allowFriendRequests: true }),
    claimWrite(achOwner.uid, achOwnerName),
  ]),
);
await expectAllowed(
  "register achFriend profile",
  await commit(achFriend.token, [
    profileWrite(achFriend.uid, achFriendName, { isPublic: false, allowFriendRequests: true }),
    claimWrite(achFriend.uid, achFriendName),
  ]),
);
await expectAllowed(
  "register achFollower profile",
  await commit(achFollower.token, [
    profileWrite(achFollower.uid, achFollowerName, { isPublic: false, allowFriendRequests: true }),
    claimWrite(achFollower.uid, achFollowerName),
  ]),
);
await expectAllowed(
  "set up achievements accepted friendship",
  await commit("owner", [friendshipWrite(achOwner.uid, achFriend.uid, "ACCEPTED")]),
);
await expectAllowed(
  "achFollower follows public achOwner",
  await commit(achFollower.token, [followWrite(achOwner.uid, achFollower.uid)]),
);

const achFirstDiscoveryPath = `users/${achOwner.uid}/achievements/first_discovery`;

// 1. Client writes denied & server-seeded immutability
await expectDenied(
  "owner cannot create achievement directly even with valid ID and REQUEST_TIME",
  await commit(achOwner.token, [achievementCreateWrite(achOwner.uid, "first_discovery")]),
);
await expectAllowed(
  "server (admin) seeds unlocked achievement for read and immutability tests",
  await commit("owner", [achievementCreateWrite(achOwner.uid, "first_discovery")]),
);
await expectDenied(
  "owner cannot create achievement with unknown catalog ID",
  await commit(achOwner.token, [achievementCreateWrite(achOwner.uid, "unknown_badge")]),
);
await expectDenied(
  "owner cannot create achievement with client-supplied timestamp",
  await commit(achOwner.token, [
    {
      update: {
        name: documentName(`users/${achOwner.uid}/achievements/monuments_5`),
        fields: {
          id: { stringValue: "monuments_5" },
          unlockedAt: { timestampValue: "2026-01-01T00:00:00.000Z" },
        },
      },
    },
  ]),
);
await expectDenied(
  "owner cannot create achievement with mismatched id field",
  await commit(achOwner.token, [
    achievementCreateWrite(achOwner.uid, "monuments_5", { id: "monuments_10" }),
  ]),
);
await expectDenied(
  "owner cannot create achievement with extra unexpected field",
  await commit(achOwner.token, [
    achievementCreateWrite(achOwner.uid, "monuments_5", {
      id: "monuments_5",
      extra: "unexpected",
    }),
  ]),
);
await expectDenied(
  "owner cannot update an existing unlocked achievement",
  await commit(achOwner.token, [achievementCreateWrite(achOwner.uid, "first_discovery")]),
);
await expectDenied(
  "owner cannot delete an existing unlocked achievement",
  await firestoreRequest(achFirstDiscoveryPath, achOwner.token, { method: "DELETE" }),
);
await expectDenied(
  "accepted friend cannot create achievement in owner's collection",
  await commit(achFriend.token, [achievementCreateWrite(achOwner.uid, "monuments_5")]),
);

// 2. Reads (get & list)
await expectAllowed(
  "owner can get own achievement",
  await firestoreRequest(achFirstDiscoveryPath, achOwner.token),
);
await expectAllowed(
  "owner can list own achievements",
  await queryAchievements(achOwner.token, achOwner.uid),
);
await expectAllowed(
  "accepted non-blocked friend can get owner's achievement",
  await firestoreRequest(achFirstDiscoveryPath, achFriend.token),
);
await expectAllowed(
  "accepted non-blocked friend can list owner's achievements",
  await queryAchievements(achFriend.token, achOwner.uid),
);
await expectAllowed(
  "unidirectional follower of public account can get owner's achievement",
  await firestoreRequest(achFirstDiscoveryPath, achFollower.token),
);
await expectAllowed(
  "unidirectional follower of public account can list owner's achievements",
  await queryAchievements(achFollower.token, achOwner.uid),
);
await expectDenied(
  "stranger cannot get owner's achievement",
  await firestoreRequest(achFirstDiscoveryPath, achStranger.token),
);
await expectDenied(
  "stranger cannot list owner's achievements",
  await queryAchievements(achStranger.token, achOwner.uid),
);
await expectDenied(
  "unauthenticated client cannot get owner's achievement",
  await firestoreRequest(achFirstDiscoveryPath, null),
);
await expectDenied(
  "unauthenticated client cannot list owner's achievements",
  await queryAchievements(null, achOwner.uid),
);

// Follower denied once account switches to private
await expectAllowed(
  "achOwner switches account to private",
  await commit(achOwner.token, [
    profileWrite(achOwner.uid, achOwnerName, { isPublic: false, allowFriendRequests: true }),
  ]),
);
await expectDenied(
  "follower cannot get achievement after owner switches private",
  await firestoreRequest(achFirstDiscoveryPath, achFollower.token),
);
await expectDenied(
  "follower cannot list achievements after owner switches private",
  await queryAchievements(achFollower.token, achOwner.uid),
);

// Switch back to public, then block both friend and follower to verify block enforcement
await expectAllowed(
  "achOwner switches account back to public",
  await commit(achOwner.token, [
    profileWrite(achOwner.uid, achOwnerName, { isPublic: true, allowFriendRequests: true }),
  ]),
);
await expectAllowed(
  "achOwner blocks achFriend and achFollower",
  await commit(achOwner.token, [
    blockedUserWrite(achOwner.uid, achFriend.uid),
    blockedUserWrite(achOwner.uid, achFollower.uid),
  ]),
);
await expectDenied(
  "blocked friend cannot get owner's achievement",
  await firestoreRequest(achFirstDiscoveryPath, achFriend.token),
);
await expectDenied(
  "blocked friend cannot list owner's achievements",
  await queryAchievements(achFriend.token, achOwner.uid),
);
await expectDenied(
  "blocked follower cannot get owner's achievement",
  await firestoreRequest(achFirstDiscoveryPath, achFollower.token),
);
await expectDenied(
  "blocked follower cannot list owner's achievements",
  await queryAchievements(achFollower.token, achOwner.uid),
);

// XP state: private, readable by its owner even before the first award creates it (issue #497).
const xpOwner = await createUser();
const xpStranger = await createUser();
const xpStatePath = `users/${xpOwner.uid}/xp/state`;
await expectNotFound(
  "owner can read a missing XP state, which the app shows as 0 XP",
  await firestoreRequest(xpStatePath, xpOwner.token),
);
await expectDenied(
  "stranger cannot read another user's XP state",
  await firestoreRequest(xpStatePath, xpStranger.token),
);
await expectDenied(
  "unauthenticated user cannot read an XP state",
  await firestoreRequest(xpStatePath, null),
);
await expectDenied(
  "owner cannot list their XP collection",
  await firestoreRequest(`users/${xpOwner.uid}/xp`, xpOwner.token),
);
await expectDenied(
  "owner cannot write their own XP state",
  await commit(xpOwner.token, [
    {
      update: { name: documentName(xpStatePath), fields: fields({ totalXp: 1000000 }) },
    },
  ]),
);

// --- PR #546: server-owned resolvedCityKey on users/{ownerUid}/savedGuides/{guideId} ---

const cityOwner = await createUser();
const cityFriend = await createUser();
const baseCityGuideData = {
  monumentName: "Lausanne Cathedral",
  location: { latitude: 46.5226, longitude: 6.6356 },
  isFavorite: false,
};
const partialGuideWrite = (ownerUid, guideId, patch) => ({
  update: { name: documentName(`users/${ownerUid}/savedGuides/${guideId}`), fields: fields(patch) },
  updateMask: { fieldPaths: Object.keys(patch) },
});

await expectAllowed(
  "set up accepted friendship for resolvedCityKey savedGuides tests",
  await commit("owner", [friendshipWrite(cityOwner.uid, cityFriend.uid, "ACCEPTED")]),
);

const resolvedCityKeyCases = [
  [expectDenied, "owner cannot create a saved guide containing resolvedCityKey", cityOwner.token,
    savedGuideWrite(cityOwner.uid, "city-create-denied", { ...baseCityGuideData, resolvedCityKey: "lausanne|switzerland" })],
  [expectAllowed, "owner can create the same saved guide without resolvedCityKey", cityOwner.token,
    savedGuideWrite(cityOwner.uid, "city-guide", baseCityGuideData)],
  [expectDenied, "owner cannot add resolvedCityKey on full-document update when previously absent", cityOwner.token,
    savedGuideWrite(cityOwner.uid, "city-guide", { ...baseCityGuideData, resolvedCityKey: "lausanne|switzerland" })],
  [expectDenied, "owner cannot add resolvedCityKey via partial updateMask when previously absent", cityOwner.token,
    partialGuideWrite(cityOwner.uid, "city-guide", { resolvedCityKey: "lausanne|switzerland" })],
  [expectAllowed, "server (admin) seeds resolvedCityKey on owner's saved guide", "owner",
    partialGuideWrite(cityOwner.uid, "city-guide", { resolvedCityKey: "lausanne|switzerland" })],
  [expectDenied, "owner cannot modify an existing resolvedCityKey", cityOwner.token,
    savedGuideWrite(cityOwner.uid, "city-guide", { ...baseCityGuideData, resolvedCityKey: "paris|france" })],
  [expectDenied, "owner cannot delete an existing resolvedCityKey by omitting it on overwrite", cityOwner.token,
    savedGuideWrite(cityOwner.uid, "city-guide", baseCityGuideData)],
  [expectDenied, "owner cannot clear an existing resolvedCityKey by setting it to null", cityOwner.token,
    savedGuideWrite(cityOwner.uid, "city-guide", { ...baseCityGuideData, resolvedCityKey: null })],
  [expectAllowed, "owner can update isFavorite via partial updateMask while resolvedCityKey stays unchanged", cityOwner.token,
    partialGuideWrite(cityOwner.uid, "city-guide", { isFavorite: true })],
  [expectAllowed, "owner can update location on full-document write while preserving existing resolvedCityKey", cityOwner.token,
    savedGuideWrite(cityOwner.uid, "city-guide", {
      ...baseCityGuideData, isFavorite: true, location: { latitude: 48.8584, longitude: 2.2945 }, resolvedCityKey: "lausanne|switzerland",
    })],
  [expectAllowed, "server (admin) seeds shared saved guide with resolvedCityKey for recipient dismissal tests", "owner",
    savedGuideWrite(cityOwner.uid, "city-shared-guide", {
      ...baseCityGuideData, resolvedCityKey: "lausanne|switzerland", shareAudience: "SELECTED_FRIENDS",
      sharedWithUids: [cityFriend.uid], dismissedByUids: [],
    })],
  [expectDenied, "shared-guide recipient cannot modify resolvedCityKey during dismissal", cityFriend.token,
    partialGuideWrite(cityOwner.uid, "city-shared-guide", {
      sharedWithUids: [], dismissedByUids: [cityFriend.uid], resolvedCityKey: "paris|france",
    })],
  [expectAllowed, "shared-guide recipient dismissal succeeds when resolvedCityKey is untouched", cityFriend.token,
    dismissalWrite(cityOwner.uid, "city-shared-guide", [], [cityFriend.uid])],
];

for (const [assertFn, label, token, write] of resolvedCityKeyCases) {
  await assertFn(label, await commit(token, [write]));
}
