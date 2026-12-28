const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const OWNER = "owner_uid_111";
const ADMIN = "admin_uid_222";
const MEMBER = "member_uid_333";
const OUTSIDER = "outsider_uid_444";
const DIRECT_ID = ADMIN < OWNER ? `${ADMIN}_${OWNER}` : `${OWNER}_${ADMIN}`;
const GROUP_ID = "grp_testgroup1234567";
const INVITE_CODE = "AbCdEf1234567890";

const [host, portStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const port = parseInt(portStr, 10);

function past(ms = 10000) {
  return new Date(Date.now() - ms);
}

async function seedDirectChat(db, opts = {}) {
  const uids = [OWNER, ADMIN].sort();
  await db.collection("chats").doc(DIRECT_ID).set({
    memberUids: uids,
    memberProfiles: {
      [OWNER]: { displayName: "Owner" },
      [ADMIN]: { displayName: "Admin" },
    },
    lastMessageText: "Hello",
    lastMessageId: "m1",
    lastMessageSenderId: OWNER,
    lastMessageStatus: "sent",
    lastMessageAt: past(),
    unreadCounts: { [OWNER]: 0, [ADMIN]: 1 },
    typing: { [OWNER]: false, [ADMIN]: false },
    createdAt: past(),
    updatedAt: past(),
    ...opts,
  });
  await db.collection("chats").doc(DIRECT_ID).collection("messages").doc("m1").set({
    memberUids: uids,
    senderId: OWNER,
    text: "Hello",
    status: "sent",
    deleted: false,
    createdAt: past(),
    updatedAt: past(),
  });
}

async function seedGroupChat(db, opts = {}) {
  const uids = [OWNER, ADMIN, MEMBER];
  await db.collection("chats").doc(GROUP_ID).set({
    type: "group",
    ownerId: OWNER,
    groupName: "Test Squad",
    groupIconKey: "teal_groups",
    groupDescription: "Testing roles",
    onlyAdminsCanSend: false,
    whoCanAddMembers: "admins",
    requireAdminApproval: false,
    newMembersSeeHistory: true,
    whoCanEditSettings: "admins",
    disappearingDurationSec: 0,
    inviteCode: INVITE_CODE,
    adminUids: [OWNER, ADMIN],
    mutedUids: [],
    mediaHiddenUids: [],
    memberUids: uids,
    memberProfiles: {
      [OWNER]: { displayName: "Owner" },
      [ADMIN]: { displayName: "Admin" },
      [MEMBER]: { displayName: "Member" },
    },
    lastMessageText: "Welcome",
    lastMessageId: "",
    lastMessageSenderId: OWNER,
    lastMessageStatus: "",
    lastMessageAt: past(),
    unreadCounts: { [OWNER]: 0, [ADMIN]: 0, [MEMBER]: 0 },
    typing: { [OWNER]: false, [ADMIN]: false, [MEMBER]: false },
    createdAt: past(),
    updatedAt: past(),
    ...opts,
  });
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host, port },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Direct chat: members read, send, and mark read; non-member denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => seedDirectChat(ctx.firestore()));

  const ownerDb = testEnv.authenticatedContext(OWNER).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER).firestore();

  // Read messages (unfiltered & filtered)
  await assertSucceeds(adminDb.collection("chats").doc(DIRECT_ID).collection("messages").get());
  await assertSucceeds(
    adminDb.collection("chats").doc(DIRECT_ID).collection("messages")
      .where("memberUids", "array-contains", ADMIN).get()
  );
  await assertFails(outsiderDb.collection("chats").doc(DIRECT_ID).collection("messages").get());
  await assertFails(
    outsiderDb.collection("chats").doc(DIRECT_ID).collection("messages")
      .where("memberUids", "array-contains", OUTSIDER).get()
  );

  // Mark read batch
  const batch = adminDb.batch();
  batch.update(adminDb.collection("chats").doc(DIRECT_ID).collection("messages").doc("m1"), {
    status: "read",
    updatedAt: past(1000),
  });
  batch.update(adminDb.collection("chats").doc(DIRECT_ID), {
    [`unreadCounts.${ADMIN}`]: 0,
    lastMessageStatus: "read",
    updatedAt: past(1000),
  });
  await assertSucceeds(batch.commit());

  // Send message
  const msgBatch = ownerDb.batch();
  const newMsg = ownerDb.collection("chats").doc(DIRECT_ID).collection("messages").doc("m2");
  msgBatch.set(newMsg, {
    memberUids: [OWNER, ADMIN].sort(),
    senderId: OWNER,
    messageType: "text",
    text: "How are you?",
    status: "sent",
    deleted: false,
    createdAt: past(500),
    updatedAt: past(500),
  });
  msgBatch.update(ownerDb.collection("chats").doc(DIRECT_ID), {
    lastMessageText: "How are you?",
    lastMessageId: "m2",
    lastMessageSenderId: OWNER,
    lastMessageStatus: "sent",
    lastMessageAt: past(500),
    [`unreadCounts.${OWNER}`]: 0,
    [`unreadCounts.${ADMIN}`]: 1,
    [`typing.${OWNER}`]: false,
    updatedAt: past(500),
  });
  await assertSucceeds(msgBatch.commit());
});

test("Legacy direct chat: missing lastMessageStatus & message missing memberUids", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("chats").doc(DIRECT_ID).set({
      memberUids: [OWNER, ADMIN].sort(),
      lastMessageText: "legacy",
      unreadCounts: { [OWNER]: 0, [ADMIN]: 3 },
      createdAt: past(),
      updatedAt: past(),
    });
    await db.collection("chats").doc(DIRECT_ID).collection("messages").doc("m_old").set({
      senderId: OWNER,
      text: "legacy message",
      status: "sent",
      deleted: false,
      createdAt: past(),
      updatedAt: past(),
    });
  });

  const adminDb = testEnv.authenticatedContext(ADMIN).firestore();
  // Read messages works
  await assertSucceeds(adminDb.collection("chats").doc(DIRECT_ID).collection("messages").get());
  // Mark read works on legacy message without memberUids
  await assertSucceeds(
    adminDb.collection("chats").doc(DIRECT_ID).collection("messages").doc("m_old").update({
      status: "read",
      updatedAt: past(1000),
    })
  );
  // Reset unread works on legacy chat without lastMessageStatus
  await assertSucceeds(
    adminDb.collection("chats").doc(DIRECT_ID).update({
      [`unreadCounts.${ADMIN}`]: 0,
      lastMessageStatus: "read",
      updatedAt: past(1000),
    })
  );
  // Backfill missing memberUids on legacy message works
  await assertSucceeds(
    adminDb.collection("chats").doc(DIRECT_ID).collection("messages").doc("m_old").update({
      memberUids: [OWNER, ADMIN].sort(),
      updatedAt: past(500),
    })
  );
});

test("Legacy chat with `members` array can be read and migrated to `memberUids`", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("chats").doc(DIRECT_ID).set({
      members: [OWNER, ADMIN].sort(),
      lastMessageText: "very old",
      createdAt: past(),
      updatedAt: past(),
    });
  });

  const adminDb = testEnv.authenticatedContext(ADMIN).firestore();
  await assertSucceeds(adminDb.collection("chats").doc(DIRECT_ID).get());
  await assertSucceeds(
    adminDb.collection("chats").doc(DIRECT_ID).update({
      memberUids: [OWNER, ADMIN].sort(),
      unreadCounts: { [OWNER]: 0, [ADMIN]: 0 },
      typing: { [OWNER]: false, [ADMIN]: false },
      lastMessageStatus: "",
      updatedAt: past(500),
    })
  );
});

test("Group roles: owner cannot be removed or demoted; admin manages others; member blocked", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => seedGroupChat(ctx.firestore()));

  const ownerDb = testEnv.authenticatedContext(OWNER).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN).firestore();
  const memberDb = testEnv.authenticatedContext(MEMBER).firestore();

  // Admin CANNOT demote owner
  await assertFails(
    adminDb.collection("chats").doc(GROUP_ID).update({
      adminUids: [ADMIN],
      updatedAt: past(500),
    })
  );

  // Admin CANNOT remove owner
  await assertFails(
    adminDb.collection("chats").doc(GROUP_ID).update({
      memberUids: [ADMIN, MEMBER],
      adminUids: [ADMIN],
      updatedAt: past(500),
    })
  );

  // Member CANNOT promote self
  await assertFails(
    memberDb.collection("chats").doc(GROUP_ID).update({
      adminUids: [OWNER, ADMIN, MEMBER],
      updatedAt: past(500),
    })
  );

  // Admin CAN promote member
  await assertSucceeds(
    adminDb.collection("chats").doc(GROUP_ID).update({
      adminUids: [OWNER, ADMIN, MEMBER],
      updatedAt: past(500),
    })
  );

  // Admin CAN demote another admin (MEMBER)
  await assertSucceeds(
    adminDb.collection("chats").doc(GROUP_ID).update({
      adminUids: [OWNER, ADMIN],
      updatedAt: past(400),
    })
  );

  // Owner CANNOT leave while others remain without transferring ownership
  await assertFails(
    ownerDb.collection("chats").doc(GROUP_ID).update({
      memberUids: [ADMIN, MEMBER],
      adminUids: [ADMIN],
      updatedAt: past(300),
    })
  );

  // Owner transfers ownership to ADMIN
  await assertSucceeds(
    ownerDb.collection("chats").doc(GROUP_ID).update({
      ownerId: ADMIN,
      adminUids: [OWNER, ADMIN],
      updatedAt: past(200),
    })
  );

  // Former owner can now leave
  await assertSucceeds(
    ownerDb.collection("chats").doc(GROUP_ID).update({
      memberUids: [ADMIN, MEMBER],
      adminUids: [ADMIN],
      updatedAt: past(100),
    })
  );
});

test("Group permissions: add members, admin approval, only admins send, edit settings, invite links", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => seedGroupChat(ctx.firestore()));

  const adminDb = testEnv.authenticatedContext(ADMIN).firestore();
  const memberDb = testEnv.authenticatedContext(MEMBER).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER).firestore();

  // Member cannot add when whoCanAddMembers == 'admins'
  await assertFails(
    memberDb.collection("chats").doc(GROUP_ID).update({
      memberUids: [OWNER, ADMIN, MEMBER, OUTSIDER],
      updatedAt: past(500),
    })
  );

  // Member cannot edit group name when whoCanEditSettings == 'admins'
  await assertFails(
    memberDb.collection("chats").doc(GROUP_ID).update({
      groupName: "Hacked",
      updatedAt: past(500),
    })
  );

  // Admin enables Everyone can add members + Everyone can edit settings + Only admins send
  await assertSucceeds(
    adminDb.collection("chats").doc(GROUP_ID).update({
      whoCanAddMembers: "everyone",
      whoCanEditSettings: "everyone",
      onlyAdminsCanSend: true,
      updatedAt: past(400),
    })
  );

  // Member can now edit name and disappearing timer
  await assertSucceeds(
    memberDb.collection("chats").doc(GROUP_ID).update({
      groupName: "Renamed by Member",
      disappearingDurationSec: 86400,
      updatedAt: past(350),
    })
  );

  // Invalid disappearing timer rejected
  await assertFails(
    memberDb.collection("chats").doc(GROUP_ID).update({
      disappearingDurationSec: 999,
      updatedAt: past(300),
    })
  );

  // Member CANNOT send regular message when onlyAdminsCanSend == true
  await assertFails(
    memberDb.collection("chats").doc(GROUP_ID).collection("messages").doc("m_blocked").set({
      memberUids: [OWNER, ADMIN, MEMBER],
      senderId: MEMBER,
      messageType: "text",
      text: "Not allowed",
      status: "sent",
      deleted: false,
      createdAt: past(250),
      updatedAt: past(250),
    })
  );

  // Admin CAN create invite link; outsider can GET it, NOT LIST it
  await assertSucceeds(
    adminDb.collection("group_invites").doc(INVITE_CODE).set({
      chatId: GROUP_ID,
      groupName: "Test Squad",
      groupIconKey: "teal_groups",
      requireAdminApproval: false,
      createdBy: ADMIN,
      createdAt: past(200),
    })
  );
  await assertSucceeds(outsiderDb.collection("group_invites").doc(INVITE_CODE).get());
  await assertFails(outsiderDb.collection("group_invites").get());

  // Self-join works when approval OFF
  await assertSucceeds(
    outsiderDb.collection("chats").doc(GROUP_ID).update({
      memberUids: [OWNER, ADMIN, MEMBER, OUTSIDER],
      [`memberProfiles.${OUTSIDER}`]: { displayName: "New Guy" },
      [`unreadCounts.${OUTSIDER}`]: 0,
      [`typing.${OUTSIDER}`]: false,
      updatedAt: past(150),
    })
  );
});

test("Join requests & reports & per-user toggles", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await seedGroupChat(ctx.firestore(), { requireAdminApproval: true, whoCanAddMembers: "everyone" });
  });

  const adminDb = testEnv.authenticatedContext(ADMIN).firestore();
  const memberDb = testEnv.authenticatedContext(MEMBER).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER).firestore();

  // Self-join blocked when approval ON
  await assertFails(
    outsiderDb.collection("chats").doc(GROUP_ID).update({
      memberUids: [OWNER, ADMIN, MEMBER, OUTSIDER],
      updatedAt: past(500),
    })
  );

  // Outsider creates join request via invite link
  await assertSucceeds(
    outsiderDb.collection("chats").doc(GROUP_ID).collection("join_requests").doc(OUTSIDER).set({
      userId: OUTSIDER,
      displayName: "Outsider",
      requestedBy: OUTSIDER,
      source: "invite_link",
      createdAt: past(400),
    })
  );

  // Member cannot list join requests; Admin can
  await assertFails(memberDb.collection("chats").doc(GROUP_ID).collection("join_requests").get());
  await assertSucceeds(adminDb.collection("chats").doc(GROUP_ID).collection("join_requests").get());

  // Member can toggle own mediaHiddenUids, NOT others
  await assertSucceeds(
    memberDb.collection("chats").doc(GROUP_ID).update({
      mediaHiddenUids: [MEMBER],
      updatedAt: past(300),
    })
  );
  await assertFails(
    memberDb.collection("chats").doc(GROUP_ID).update({
      mediaHiddenUids: [MEMBER, ADMIN],
      updatedAt: past(250),
    })
  );

  // Report group: member can file & read own; outsider denied
  await assertSucceeds(
    memberDb.collection("reports").doc("rep_1").set({
      reporterId: MEMBER,
      chatId: GROUP_ID,
      reason: "Spam",
      details: "Too many links",
      createdAt: past(200),
    })
  );
  await assertFails(adminDb.collection("reports").doc("rep_1").get());
  await assertFails(
    outsiderDb.collection("reports").doc("rep_2").set({
      reporterId: OUTSIDER,
      chatId: GROUP_ID,
      reason: "Spam",
      createdAt: past(200),
    })
  );
});

test("Status privacy & per-user private prefs (clear chat, starred, lists)", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER).firestore();
  const memberDb = testEnv.authenticatedContext(MEMBER).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER).firestore();

  // Privacy config is strictly owner-only
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER).collection("privacy").doc("status").set({
      mode: "only_share_with",
      exceptUids: [],
      onlyShareWithUids: [MEMBER],
      closeFriendsUids: [],
      allowSharing: false,
      updatedAt: past(1000),
    })
  );
  await assertFails(memberDb.collection("users").doc(OWNER).collection("privacy").doc("status").get());
  await assertFails(outsiderDb.collection("users").doc(OWNER).collection("privacy").doc("status").get());

  // Status restricted to OWNER and MEMBER only
  const futureExp = new Date(Date.now() + 20 * 60 * 60 * 1000);
  await assertSucceeds(
    ownerDb.collection("statuses").doc("st_priv_1").set({
      authorId: OWNER,
      authorName: "Owner",
      kind: "text",
      text: "Secret update",
      bgColorHex: "#0F6967",
      fontStyle: "sans",
      privacyMode: "only_share_with",
      allowSharing: false,
      allowedViewerUids: [OWNER, MEMBER],
      viewers: {},
      createdAt: past(500),
      expiresAt: futureExp,
    })
  );
  await assertSucceeds(memberDb.collection("statuses").doc("st_priv_1").get());
  await assertFails(outsiderDb.collection("statuses").doc("st_priv_1").get());

  // Clear-chat pref, starred messages, and chat lists are strictly owner-only
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER).collection("chat_prefs").doc(DIRECT_ID).set({
      clearedAt: past(500),
      updatedAt: past(500),
    })
  );
  await assertFails(memberDb.collection("users").doc(OWNER).collection("chat_prefs").doc(DIRECT_ID).get());

  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER).collection("starred_messages").doc("star_1").set({
      chatId: DIRECT_ID,
      messageId: "m1",
      chatTitle: "Admin",
      senderName: "Admin",
      text: "Keep this",
      starredAt: past(500),
    })
  );
  await assertFails(outsiderDb.collection("users").doc(OWNER).collection("starred_messages").doc("star_1").get());

  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER).collection("chat_lists").doc("list_1").set({
      name: "Work",
      chatIds: [DIRECT_ID],
      createdAt: past(500),
      updatedAt: past(500),
    })
  );
  await assertFails(memberDb.collection("users").doc(OWNER).collection("chat_lists").doc("list_1").get());
});

test("Direct chat disappearing messages timer allowed for members, denied for outsiders", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => seedDirectChat(ctx.firestore()));
  const adminDb = testEnv.authenticatedContext(ADMIN).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER).firestore();

  await assertSucceeds(
    adminDb.collection("chats").doc(DIRECT_ID).update({
      disappearingDurationSec: 604800,
      updatedAt: past(500),
    })
  );
  await assertFails(
    outsiderDb.collection("chats").doc(DIRECT_ID).update({
      disappearingDurationSec: 86400,
      updatedAt: past(400),
    })
  );
});

test("Channels: admin-only posts, private roles/followers/reactions, follow count, and reporting", async () => {
  const chId = "ch_technews123456";
  const ownerDb = testEnv.authenticatedContext(OWNER).firestore();
  const followerDb = testEnv.authenticatedContext(MEMBER).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER).firestore();

  // Owner atomically creates channel + private owner role + initial follower doc
  const createBatch = ownerDb.batch();
  createBatch.set(ownerDb.collection("channels").doc(chId), {
    channelId: chId,
    name: "Tech Updates",
    nameLower: "tech updates",
    description: "Daily highlights",
    iconKey: "teal_groups",
    followerCount: 1,
    createdAt: past(2000),
    updatedAt: past(2000),
  });
  createBatch.set(ownerDb.collection("channels").doc(chId).collection("roles").doc(OWNER), {
    role: "owner",
    createdAt: past(2000),
  });
  createBatch.set(ownerDb.collection("channels").doc(chId).collection("followers").doc(OWNER), {
    followedAt: past(2000),
  });
  await assertSucceeds(createBatch.commit());

  // Followers/outsiders can read/list public channel metadata
  await assertSucceeds(outsiderDb.collection("channels").doc(chId).get());
  await assertSucceeds(outsiderDb.collection("channels").get());

  // Followers CANNOT read/list admin roles or other followers
  await assertFails(followerDb.collection("channels").doc(chId).collection("roles").doc(OWNER).get());
  await assertFails(followerDb.collection("channels").doc(chId).collection("roles").get());
  await assertFails(followerDb.collection("channels").doc(chId).collection("followers").doc(OWNER).get());
  await assertFails(followerDb.collection("channels").doc(chId).collection("followers").get());

  // Non-admin CANNOT post
  await assertFails(
    followerDb.collection("channels").doc(chId).collection("posts").doc("p_bad").set({
      channelName: "Tech Updates",
      text: "Unauthorized",
      reactionCounts: {},
      createdAt: past(1500),
      updatedAt: past(1500),
    })
  );

  // Admin CAN post (with no personal author details)
  await assertSucceeds(
    ownerDb.collection("channels").doc(chId).collection("posts").doc("p1").set({
      channelName: "Tech Updates",
      text: "Welcome to our channel!",
      reactionCounts: {},
      createdAt: past(1500),
      updatedAt: past(1500),
    })
  );

  // Follower atomically follows channel (+1 followerCount + own follower doc)
  const followBatch = followerDb.batch();
  followBatch.set(followerDb.collection("channels").doc(chId).collection("followers").doc(MEMBER), {
    followedAt: past(1000),
  });
  followBatch.update(followerDb.collection("channels").doc(chId), {
    followerCount: 2,
    updatedAt: past(1000),
  });
  await assertSucceeds(followBatch.commit());

  // Follower cannot spoof followerCount directly
  await assertFails(
    outsiderDb.collection("channels").doc(chId).update({
      followerCount: 99,
      updatedAt: past(900),
    })
  );

  // Follower CAN react (aggregate count + own private my_reactions doc); outsider CANNOT list my_reactions
  const reactBatch = followerDb.batch();
  reactBatch.set(
    followerDb.collection("channels").doc(chId).collection("posts").doc("p1").collection("my_reactions").doc(MEMBER),
    { emoji: "❤️", updatedAt: past(800) }
  );
  reactBatch.update(
    followerDb.collection("channels").doc(chId).collection("posts").doc("p1"),
    { reactionCounts: { "❤️": 1 }, updatedAt: past(800) }
  );
  await assertSucceeds(reactBatch.commit());
  await assertFails(
    outsiderDb.collection("channels").doc(chId).collection("posts").doc("p1").collection("my_reactions").doc(MEMBER).get()
  );
  await assertFails(
    outsiderDb.collection("channels").doc(chId).collection("posts").doc("p1").collection("my_reactions").get()
  );

  // Any signed-in user can report a channel; only reporter can read own report
  await assertSucceeds(
    followerDb.collection("reports").doc("rep_ch_1").set({
      reporterId: MEMBER,
      targetType: "channel",
      channelId: chId,
      channelName: "Tech Updates",
      reason: "Spam or scams",
      details: "Suspicious promo",
      status: "open",
      createdAt: past(500),
    })
  );
  await assertFails(ownerDb.collection("reports").doc("rep_ch_1").get());
});

test("Section 1 Account: shortNote, photoBase64, owner-only delete, hashed two-step PIN, and security events", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("usernames").doc("huz_1234567").set({
      userId: OWNER,
      createdAt: past(),
    });
    await db.collection("users").doc(OWNER).set({
      userId: OWNER,
      username: "huz_1234567",
      displayName: "Owner",
      about: "Hello",
      online: true,
      lastSeen: past(),
      createdAt: past(),
      updatedAt: past(),
    });
  });

  const ownerDb = testEnv.authenticatedContext(OWNER).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER).firestore();

  // Owner updates shortNote & photoBase64
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER).update({
      shortNote: "Coffee break",
      photoBase64: "abcd1234",
      updatedAt: past(1000),
    })
  );

  // Outsider cannot update or delete owner's profile
  await assertFails(
    outsiderDb.collection("users").doc(OWNER).update({
      shortNote: "Hacked",
      updatedAt: past(900),
    })
  );
  await assertFails(outsiderDb.collection("users").doc(OWNER).delete());

  // Plaintext PIN is strictly rejected
  await assertFails(
    ownerDb.collection("users").doc(OWNER).collection("security").doc("account").set({
      twoStepEnabled: true,
      pin: "123456",
      securityNotificationsEnabled: true,
      updatedAt: past(800),
    })
  );

  // Salted SHA-256 hash succeeds for owner; denied for outsider
  const salt = "a".repeat(32);
  const hash = "b".repeat(64);
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER).collection("security").doc("account").set({
      twoStepEnabled: true,
      pinHash: hash,
      pinSalt: salt,
      pinHint: "Birth year",
      securityNotificationsEnabled: true,
      updatedAt: past(700),
    })
  );
  await assertFails(
    outsiderDb.collection("users").doc(OWNER).collection("security").doc("account").get()
  );

  // Security events: owner only
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER).collection("security_events").doc("ev_1").set({
      type: "pin_enabled",
      summary: "Two-step PIN turned on",
      createdAt: past(600),
    })
  );
  await assertFails(
    outsiderDb.collection("users").doc(OWNER).collection("security_events").doc("ev_1").get()
  );

  // Owner can delete their own user profile doc (username remains permanently locked)
  await assertSucceeds(ownerDb.collection("users").doc(OWNER).delete());
  await assertFails(ownerDb.collection("usernames").doc("huz_1234567").delete());
});

test("Section 2 Privacy: profile_fields, locks, read receipts, and group-add enforcement", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await seedDirectChat(db); // OWNER & ADMIN are contacts; OUTSIDER is NOT
    await seedGroupChat(db, { memberUids: [OWNER, ADMIN], adminUids: [OWNER, ADMIN] });
  });

  const ownerDb = testEnv.authenticatedContext(OWNER).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER).firestore();

  // Save owner privacy settings:
  // - lastSeen: contacts_except [ADMIN]
  // - online: same_as_last_seen
  // - photo: my_contacts
  // - about: nobody
  // - links: everyone
  // - groups: my_contacts
  // - readReceiptsEnabled: false
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER).collection("privacy").doc("settings").set({
      lastSeenMode: "contacts_except",
      lastSeenExceptUids: [ADMIN],
      onlineMode: "same_as_last_seen",
      photoMode: "my_contacts",
      photoExceptUids: [],
      aboutMode: "nobody",
      aboutExceptUids: [],
      linksMode: "everyone",
      linksExceptUids: [],
      groupsMode: "my_contacts",
      groupsExceptUids: [],
      readReceiptsEnabled: false,
      defaultDisappearingSec: 86400,
      disableLinkPreviews: true,
      updatedAt: past(500),
    })
  );

  // Other users can never read privacy/settings (exceptUids never leaked)
  await assertFails(adminDb.collection("users").doc(OWNER).collection("privacy").doc("settings").get());
  await assertFails(outsiderDb.collection("users").doc(OWNER).collection("privacy").doc("settings").get());

  // Populate profile_fields sections
  await assertSucceeds(ownerDb.collection("users").doc(OWNER).collection("profile_fields").doc("photo").set({ photoUrl: "https://example.com/p.jpg", updatedAt: past(400) }));
  await assertSucceeds(ownerDb.collection("users").doc(OWNER).collection("profile_fields").doc("about").set({ about: "Secret bio", updatedAt: past(400) }));
  await assertSucceeds(ownerDb.collection("users").doc(OWNER).collection("profile_fields").doc("last_seen").set({ lastSeen: past(400), updatedAt: past(400) }));
  await assertSucceeds(ownerDb.collection("users").doc(OWNER).collection("profile_fields").doc("links").set({ links: "https://huzaifchat.app", updatedAt: past(400) }));

  // Photo (my_contacts): contact allowed, outsider denied
  await assertSucceeds(adminDb.collection("users").doc(OWNER).collection("profile_fields").doc("photo").get());
  await assertFails(outsiderDb.collection("users").doc(OWNER).collection("profile_fields").doc("photo").get());

  // About (nobody): both contact & outsider denied, owner allowed
  await assertSucceeds(ownerDb.collection("users").doc(OWNER).collection("profile_fields").doc("about").get());
  await assertFails(adminDb.collection("users").doc(OWNER).collection("profile_fields").doc("about").get());
  await assertFails(outsiderDb.collection("users").doc(OWNER).collection("profile_fields").doc("about").get());

  // Last seen (contacts_except ADMIN): excluded contact & outsider denied
  await assertFails(adminDb.collection("users").doc(OWNER).collection("profile_fields").doc("last_seen").get());
  await assertFails(outsiderDb.collection("users").doc(OWNER).collection("profile_fields").doc("last_seen").get());

  // Links (everyone): everyone allowed
  await assertSucceeds(outsiderDb.collection("users").doc(OWNER).collection("profile_fields").doc("links").get());

  // Never listable
  await assertFails(adminDb.collection("users").doc(OWNER).collection("profile_fields").get());

  // Locks: plaintext PIN rejected, salted SHA-256 accepted, owner-only
  await assertFails(
    ownerDb.collection("users").doc(OWNER).collection("privacy").doc("locks").set({
      appLockEnabled: true,
      pin: "123456",
      lockedChatIds: [],
      updatedAt: past(400),
    })
  );
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER).collection("privacy").doc("locks").set({
      appLockEnabled: true,
      pinHash: "c".repeat(64),
      pinSalt: "d".repeat(32),
      pinHint: "Test",
      lockedChatIds: [DIRECT_ID],
      updatedAt: past(400),
    })
  );
  await assertFails(adminDb.collection("users").doc(OWNER).collection("privacy").doc("locks").get());

  // Read receipts OFF by OWNER: ADMIN can mark 'delivered' but NOT 'read' in direct chat
  await assertSucceeds(
    adminDb.collection("chats").doc(DIRECT_ID).collection("messages").doc("m1").update({
      status: "delivered",
      updatedAt: past(200),
    })
  );
  await assertFails(
    adminDb.collection("chats").doc(DIRECT_ID).collection("messages").doc("m1").update({
      status: "read",
      updatedAt: past(100),
    })
  );

  // Group add privacy: OWNER allows my_contacts only
  // MEMBER is NOT a contact of OWNER, so MEMBER cannot add OWNER to a group
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("chats").doc("grp_privacy_test1").set({
      type: "group",
      ownerId: MEMBER,
      groupName: "New Group",
      groupIconKey: "teal_groups",
      whoCanAddMembers: "admins",
      requireAdminApproval: false,
      memberUids: [MEMBER],
      adminUids: [MEMBER],
      memberProfiles: { [MEMBER]: { displayName: "Member" } },
      unreadCounts: { [MEMBER]: 0 },
      typing: { [MEMBER]: false },
      lastMessageText: "",
      lastMessageId: "",
      lastMessageSenderId: "",
      lastMessageStatus: "",
      lastMessageAt: past(),
      createdAt: past(),
      updatedAt: past(),
    });
  });
  const memberDb = testEnv.authenticatedContext(MEMBER).firestore();
  await assertFails(
    memberDb.collection("chats").doc("grp_privacy_test1").update({
      memberUids: [MEMBER, OWNER],
      updatedAt: past(100),
    })
  );
  // ADMIN IS a contact of OWNER, so ADMIN can add OWNER
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("chats").doc("grp_privacy_test2").set({
      type: "group",
      ownerId: ADMIN,
      groupName: "Admin Group",
      groupIconKey: "teal_groups",
      whoCanAddMembers: "admins",
      requireAdminApproval: false,
      memberUids: [ADMIN],
      adminUids: [ADMIN],
      memberProfiles: { [ADMIN]: { displayName: "Admin" } },
      unreadCounts: { [ADMIN]: 0 },
      typing: { [ADMIN]: false },
      lastMessageText: "",
      lastMessageId: "",
      lastMessageSenderId: "",
      lastMessageStatus: "",
      lastMessageAt: past(),
      createdAt: past(),
      updatedAt: past(),
    });
  });
  await assertSucceeds(
    adminDb.collection("chats").doc("grp_privacy_test2").update({
      memberUids: [ADMIN, OWNER],
      updatedAt: past(100),
    })
  );
});

test("Section 3 & 4: archive/backup, private lists, broadcast lists, and events RSVP", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER).firestore();
  const memberDb = testEnv.authenticatedContext(MEMBER).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER).firestore();

  // Section 3: chat_prefs archive & backup (owner only)
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER).collection("chat_prefs").doc(DIRECT_ID).set({
      archived: true,
      clearedAt: past(500),
      updatedAt: past(500),
    })
  );
  await assertFails(memberDb.collection("users").doc(OWNER).collection("chat_prefs").doc(DIRECT_ID).get());

  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER).collection("backups").doc("latest").set({
      payloadJson: JSON.stringify({ lists: [], archived: [DIRECT_ID] }),
      chatCount: 1,
      listCount: 0,
      createdAt: past(500),
    })
  );
  await assertFails(outsiderDb.collection("users").doc(OWNER).collection("backups").doc("latest").get());

  // Section 4: private chat list with presetKey
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER).collection("chat_lists").doc("lst_fav").set({
      name: "Favorites",
      chatIds: [DIRECT_ID],
      isPreset: true,
      presetKey: "favorites",
      iconKey: "heart",
      createdAt: past(500),
      updatedAt: past(500),
    })
  );
  await assertFails(memberDb.collection("users").doc(OWNER).collection("chat_lists").doc("lst_fav").get());

  // Section 4: private broadcast list
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER).collection("broadcast_lists").doc("bc_1").set({
      name: "Family Updates",
      recipientUids: [ADMIN, MEMBER],
      sentCount: 0,
      createdAt: past(500),
      updatedAt: past(500),
    })
  );
  await assertFails(memberDb.collection("users").doc(OWNER).collection("broadcast_lists").doc("bc_1").get());

  // Section 4: events with RSVP (member-scoped, self-only RSVP update)
  await assertSucceeds(
    ownerDb.collection("events").doc("evt_1").set({
      creatorId: OWNER,
      chatId: GROUP_ID,
      title: "Team Dinner",
      description: "Friday night",
      location: "Downtown Cafe",
      eventTimeMillis: Date.now() + 86400000,
      memberUids: [OWNER, MEMBER],
      rsvps: { [OWNER]: "going" },
      createdAt: past(500),
      updatedAt: past(500),
    })
  );
  // Outsider cannot read or RSVP
  await assertFails(outsiderDb.collection("events").doc("evt_1").get());
  await assertFails(outsiderDb.collection("events").doc("evt_1").update({ rsvps: { [OWNER]: "going", [OUTSIDER]: "going" }, updatedAt: past(200) }));
  // Invited member can read & update ONLY their own RSVP
  await assertSucceeds(memberDb.collection("events").doc("evt_1").get());
  await assertSucceeds(memberDb.collection("events").doc("evt_1").update({ rsvps: { [OWNER]: "going", [MEMBER]: "maybe" }, updatedAt: past(200) }));
  // Member cannot spoof OWNER's RSVP or edit event title
  await assertFails(memberDb.collection("events").doc("evt_1").update({ rsvps: { [OWNER]: "declined", [MEMBER]: "maybe" }, updatedAt: past(100) }));
  await assertFails(memberDb.collection("events").doc("evt_1").update({ title: "Hacked", updatedAt: past(100) }));
});



