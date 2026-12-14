const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const CHARLIE_UID = "charlie_789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users are rejected on all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("public_profiles").where("discoverable", "==", true).get());
  await assertFails(unauthDb.collection("wholesale_products").where("status", "==", "ACTIVE").get());
  await assertFails(unauthDb.collection("messages").where("participants", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("social_posts").where("visibility", "==", "PUBLIC").get());
  await assertFails(unauthDb.collection("stories").where("status", "==", "ACTIVE").get());
  await assertFails(unauthDb.collection("typing_status").where("receiverId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("saved_posts").get());
});

test("Private user profile enforces owner-only PII isolation and wholesale activation anti-bypass rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = Date.now();
  const ts = new Date(now - 2000);

  // User starts with wholesaleStatus = NONE
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      name: "Alice Amrani",
      handle: "@alice_dz",
      accountType: "STANDARD",
      verificationStatus: "UNVERIFIED",
      phone: "+213 555 00 11 22",
      email: "alice@example.com",
      isProfileCompleted: true,
      wholesaleStatus: "NONE",
      wholesaleRequestedAt: 0,
      wholesaleActivationAt: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cannot bypass directly to ACTIVATED
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      wholesaleStatus: "ACTIVATED",
      updatedAt: new Date(now - 1000),
    })
  );

  // Cannot request with < 48h (172800000ms) activation delay
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      wholesaleStatus: "PENDING_REVIEW",
      wholesaleRequestedAt: now,
      wholesaleActivationAt: now + 60_000,
      wholesaleStoreName: "Alice Store",
      wholesaleLicenseNumber: "16B123456",
      updatedAt: new Date(now - 1000),
    })
  );

  // Valid request with >= 48 hours activation delay succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      wholesaleStatus: "PENDING_REVIEW",
      wholesaleRequestedAt: now,
      wholesaleActivationAt: now + 172_800_000,
      wholesaleStoreName: "Alice Wholesale",
      wholesaleLicenseNumber: "16B123456",
      updatedAt: new Date(now - 1000),
    })
  );

  // While PENDING_REVIEW and activation time is in future, cannot self-promote to ACTIVATED
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      wholesaleStatus: "ACTIVATED",
      updatedAt: new Date(now - 500),
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ name: "Hijacked" }));
});

test("Wholesale products block unactivated and pending sellers, allow activated sellers after 48h", async () => {
  const now = Date.now();
  const ts = new Date(now - 2000);
  const twoDaysAgo = now - 172_900_000;

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    // Alice: pending activation (2 days not yet elapsed)
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      name: "Alice Pending",
      handle: "@alice_dz",
      accountType: "BUSINESS",
      verificationStatus: "UNVERIFIED",
      isProfileCompleted: true,
      wholesaleStatus: "PENDING_REVIEW",
      wholesaleRequestedAt: now - 1000,
      wholesaleActivationAt: now + 172_000_000,
      wholesaleStoreName: "Pending Store",
      wholesaleLicenseNumber: "16B0001",
      createdAt: ts,
      updatedAt: ts,
    });

    // Bob: requested > 48h ago (activation timestamp elapsed)
    await db.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      name: "Bob Activated",
      handle: "@bob_dz",
      accountType: "BUSINESS",
      verificationStatus: "VERIFIED_BUSINESS",
      isProfileCompleted: true,
      wholesaleStatus: "ACTIVATED",
      wholesaleRequestedAt: twoDaysAgo,
      wholesaleActivationAt: twoDaysAgo + 172_800_000,
      wholesaleStoreName: "Bob Gros DZ",
      wholesaleLicenseNumber: "16B9999",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const buildProduct = (sellerId, sellerName, storeName) => ({
    sellerId,
    sellerName,
    sellerHandle: "@merchant",
    sellerAvatar: "",
    sellerPhone: "0550112233",
    storeName,
    title: "كراتين قهوة وحلويات بالجملة",
    description: "بضاعة أصلية متوفرة في المخزن للتوزيع",
    price: 15000,
    priceUnit: "د.ج / كرتونة",
    minOrderQuantity: "5 كراتين",
    imageUrl: "",
    category: "SUPERETTE",
    saleType: "WHOLESALE",
    wilaya: "الجزائر",
    availableQuantity: "50 كرتونة",
    isVerifiedStore: true,
    createdAt: now,
    status: "ACTIVE",
    serverCreatedAt: ts,
  });

  // Unactivated / pending seller Alice is REJECTED
  await assertFails(
    aliceDb.collection("wholesale_products").doc("prod_alice_1").set(
      buildProduct(ALICE_UID, "Alice Pending", "Pending Store")
    )
  );

  // Activated seller Bob SUCCEEDS
  await assertSucceeds(
    bobDb.collection("wholesale_products").doc("prod_bob_1").set(
      buildProduct(BOB_UID, "Bob Activated", "Bob Gros DZ")
    )
  );

  // Both authenticated users can list ACTIVE wholesale products; Alice cannot delete Bob's product
  await assertSucceeds(aliceDb.collection("wholesale_products").where("status", "==", "ACTIVE").get());
  await assertFails(aliceDb.collection("wholesale_products").doc("prod_bob_1").delete());
  await assertSucceeds(bobDb.collection("wholesale_products").doc("prod_bob_1").delete());
});

test("Public profiles allow filtered discoverable list and block cross-user edits", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      name: "Alice Amrani",
      handle: "@alice_dz",
      accountType: "STANDARD",
      verificationStatus: "UNVERIFIED",
      discoverable: true,
      isProfileCompleted: true,
      wholesaleStatus: "NONE",
      wholesaleRequestedAt: 0,
      wholesaleActivationAt: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(bobDb.collection("public_profiles").where("discoverable", "==", true).get());
  await assertFails(bobDb.collection("public_profiles").get());
  await assertFails(bobDb.collection("public_profiles").doc(ALICE_UID).update({ name: "Spoof" }));
});

test("Ephemeral messages enforce participant scoping and read-receipt updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = Date.now();
  const ts = new Date(now - 2000);

  await assertSucceeds(
    aliceDb.collection("messages").doc("msg_1").set({
      senderId: ALICE_UID,
      senderName: "Alice",
      receiverId: BOB_UID,
      content: "E2EE::encrypted_payload",
      mediaType: "TEXT",
      createdAt: now - 1000,
      expiresAt: now + 86400000,
      isRead: false,
      isSelfDestructed: false,
      isBurnOnRead: false,
      burnCountdownSeconds: 5,
      participants: [ALICE_UID, BOB_UID],
      serverCreatedAt: ts,
    })
  );

  await assertSucceeds(bobDb.collection("messages").where("participants", "array-contains", BOB_UID).get());
  await assertSucceeds(bobDb.collection("messages").doc("msg_1").update({ isRead: true, readAt: now }));
  await assertFails(charlieDb.collection("messages").doc("msg_1").get());
  await assertFails(bobDb.collection("messages").doc("msg_1").update({ content: "Tampered" }));

  await assertSucceeds(
    aliceDb.collection("messages").doc("msg_loc_1").set({
      senderId: ALICE_UID,
      senderName: "Alice",
      receiverId: BOB_UID,
      content: "E2EE::encrypted_loc_payload",
      mediaType: "LOCATION",
      createdAt: now - 500,
      expiresAt: now + 86400000,
      isRead: false,
      isSelfDestructed: false,
      isBurnOnRead: false,
      burnCountdownSeconds: 5,
      participants: [ALICE_UID, BOB_UID],
      serverCreatedAt: ts,
    })
  );

  await assertFails(
    aliceDb.collection("messages").doc("msg_bad_type").set({
      senderId: ALICE_UID,
      senderName: "Alice",
      receiverId: BOB_UID,
      content: "Bad payload",
      mediaType: "UNKNOWN_TYPE",
      createdAt: now - 400,
      expiresAt: now + 86400000,
      isRead: false,
      isSelfDestructed: false,
      isBurnOnRead: false,
      burnCountdownSeconds: 5,
      participants: [ALICE_UID, BOB_UID],
      serverCreatedAt: ts,
    })
  );
});

test("Stories and Social Posts match Kotlin filtered queries and ownership rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = Date.now();
  const ts = new Date(now - 2000);

  await assertSucceeds(
    aliceDb.collection("stories").doc("story_1").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      caption: "Live from Algiers",
      filterId: "WARM_SAHARA",
      musicTitle: "Track 01",
      musicArtist: "Local Artist",
      musicUri: "/data/user/0/com.example/files/story_audio/track.mp3",
      musicStartMs: 15000,
      createdAt: now - 1000,
      expiresAt: now + 86400000,
      status: "ACTIVE",
      serverCreatedAt: ts,
    })
  );

  await assertFails(
    aliceDb.collection("stories").doc("story_invalid_music").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      caption: "Invalid start offset",
      musicStartMs: -5,
      createdAt: now - 1000,
      expiresAt: now + 86400000,
      status: "ACTIVE",
      serverCreatedAt: ts,
    })
  );

  await assertSucceeds(bobDb.collection("stories").where("status", "==", "ACTIVE").get());
  await assertFails(bobDb.collection("stories").doc("story_1").delete());
  await assertSucceeds(aliceDb.collection("stories").doc("story_1").delete());

  await assertSucceeds(
    aliceDb.collection("social_posts").doc("post_1").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      content: "Hello izem!",
      likesCount: 0,
      commentsCount: 0,
      sharesCount: 0,
      timestamp: now,
      visibility: "PUBLIC",
      serverCreatedAt: ts,
    })
  );

  await assertSucceeds(bobDb.collection("social_posts").where("visibility", "==", "PUBLIC").get());
  await assertSucceeds(bobDb.collection("social_posts").doc("post_1").update({ likesCount: 1 }));
  await assertFails(bobDb.collection("social_posts").doc("post_1").delete());
});

test("Typing status enforces sender ownership, receiver scoping, and timestamp validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = Date.now();
  const ts = new Date(now - 1000);
  const typingDocId = `${ALICE_UID}_to_${BOB_UID}`;

  // Alice writes typing status to Bob
  await assertSucceeds(
    aliceDb.collection("typing_status").doc(typingDocId).set({
      senderId: ALICE_UID,
      receiverId: BOB_UID,
      isTyping: true,
      updatedAtMs: now,
      updatedAt: ts,
    })
  );

  // Alice updates typing status to false
  await assertSucceeds(
    aliceDb.collection("typing_status").doc(typingDocId).update({
      isTyping: false,
      updatedAtMs: now + 500,
      updatedAt: new Date(now - 500),
    })
  );

  // Bob can query incoming typing statuses scoped by receiverId
  await assertSucceeds(
    bobDb.collection("typing_status").where("receiverId", "==", BOB_UID).get()
  );

  // Unfiltered query or third-party read/write must fail
  await assertFails(charlieDb.collection("typing_status").get());
  await assertFails(charlieDb.collection("typing_status").doc(typingDocId).get());
  await assertFails(
    bobDb.collection("typing_status").doc(typingDocId).update({
      isTyping: true,
      updatedAtMs: now + 1000,
      updatedAt: ts,
    })
  );

  // Spoofing senderId fails
  await assertFails(
    charlieDb.collection("typing_status").doc(`${ALICE_UID}_to_${CHARLIE_UID}`).set({
      senderId: ALICE_UID,
      receiverId: CHARLIE_UID,
      isTyping: true,
      updatedAtMs: now,
      updatedAt: ts,
    })
  );
});

test("Social posts accept compressed data URI images/videos and saved_posts enforces strict owner-only access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = Date.now();
  const ts = new Date(now - 1000);
  const sampleDataUri = "data:image/jpeg;base64," + "A".repeat(4096);

  // Alice can publish a post with compressed data URI thumbnail & videoUrl
  await assertSucceeds(
    aliceDb.collection("social_posts").doc("post_media_1").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      content: "فيديو جديد",
      imageUrl: sampleDataUri,
      videoUrl: "file:///data/user/0/com.example/files/post_media/vid_1.mp4",
      thumbnailUrl: sampleDataUri,
      mediaType: "VIDEO",
      likesCount: 0,
      commentsCount: 0,
      sharesCount: 0,
      timestamp: now,
      postType: "GENERAL",
      visibility: "PUBLIC",
      serverCreatedAt: ts,
    })
  );

  // Alice can save and list her own saved posts
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("saved_posts").doc("post_media_1").set({
      userId: ALICE_UID,
      postId: "post_media_1",
      savedAt: now,
      serverCreatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("saved_posts").get()
  );

  // Bob cannot read, write, or delete Alice's saved posts
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("saved_posts").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("saved_posts").doc("post_media_1").set({
      userId: ALICE_UID,
      postId: "post_media_1",
      savedAt: now,
      serverCreatedAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("saved_posts").doc("post_media_1").delete()
  );

  // Alice can unsave her post
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("saved_posts").doc("post_media_1").delete()
  );
});

test("Messages support participant isSaved toggles, and media_chunks enforce owner-scoped video uploads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = Date.now();
  const ts = new Date(now - 1000);

  // Participant can create message with isSaved=false and toggle isSaved=true
  await assertSucceeds(
    aliceDb.collection("messages").doc("msg_save_1").set({
      senderId: ALICE_UID,
      senderName: "Alice",
      receiverId: BOB_UID,
      content: "data:image/jpeg;base64," + "B".repeat(2048),
      mediaType: "IMAGE",
      createdAt: now - 1000,
      expiresAt: now + 86400000,
      isRead: false,
      isSelfDestructed: false,
      isBurnOnRead: false,
      isSaved: false,
      burnCountdownSeconds: 5,
      participants: [ALICE_UID, BOB_UID],
      serverCreatedAt: ts,
    })
  );
  await assertSucceeds(bobDb.collection("messages").doc("msg_save_1").update({ isSaved: true }));
  await assertSucceeds(bobDb.collection("messages").doc("msg_save_1").update({ [`reactions.${BOB_UID}`]: "❤️" }));
  await assertSucceeds(aliceDb.collection("messages").doc("msg_save_1").update({ [`reactions.${ALICE_UID}`]: "😂" }));
  await assertFails(bobDb.collection("messages").doc("msg_save_1").update({ [`reactions.${CHARLIE_UID}`]: "🔥" }));
  await assertFails(charlieDb.collection("messages").doc("msg_save_1").update({ isSaved: true }));
  await assertFails(charlieDb.collection("messages").doc("msg_save_1").update({ [`reactions.${CHARLIE_UID}`]: "👍" }));

  // Alice uploads a video chunk into /media_chunks
  await assertSucceeds(
    aliceDb.collection("media_chunks").doc("vid_test_0").set({
      ownerId: ALICE_UID,
      mediaId: "vid_test",
      chunkIndex: 0,
      totalChunks: 1,
      mimeType: "video/mp4",
      data: "AAAAIGZ0eXBpc29t",
      createdAt: now,
      serverCreatedAt: ts,
    })
  );

  // Signed-in Bob can download the shared video chunk over internet, cannot spoof or delete Alice's chunk
  await assertSucceeds(bobDb.collection("media_chunks").where("mediaId", "==", "vid_test").get());
  await assertFails(bobDb.collection("media_chunks").doc("vid_test_0").delete());
  await assertFails(
    bobDb.collection("media_chunks").doc("vid_spoof_0").set({
      ownerId: ALICE_UID,
      mediaId: "vid_spoof",
      chunkIndex: 0,
      totalChunks: 1,
      mimeType: "video/mp4",
      data: "AAAA",
      createdAt: now,
      serverCreatedAt: ts,
    })
  );

  // Alice can delete her own chunk
  await assertSucceeds(aliceDb.collection("media_chunks").doc("vid_test_0").delete());
});

test("Follows and Friend Requests enforce participant scoping and status transitions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = Date.now();
  const ts = new Date(now - 1000);

  // Alice follows Bob
  const followId = `${ALICE_UID}__${BOB_UID}`;
  await assertSucceeds(
    aliceDb.collection("follows").doc(followId).set({
      followerId: ALICE_UID,
      targetUserId: BOB_UID,
      createdAt: now,
      serverCreatedAt: ts,
    })
  );
  // Idempotent repeat follow write on existing document must succeed for the owner
  await assertSucceeds(
    aliceDb.collection("follows").doc(followId).set({
      followerId: ALICE_UID,
      targetUserId: BOB_UID,
      createdAt: now + 50,
      serverCreatedAt: ts,
    })
  );
  // Another user or target swap on existing follow edge must still fail
  await assertFails(
    bobDb.collection("follows").doc(followId).set({
      followerId: ALICE_UID,
      targetUserId: BOB_UID,
      createdAt: now + 60,
      serverCreatedAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("follows").doc(followId).update({
      targetUserId: CHARLIE_UID,
      createdAt: now + 70,
      serverCreatedAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("follows").where("followerId", "==", ALICE_UID).get());
  await assertSucceeds(bobDb.collection("follows").where("targetUserId", "==", BOB_UID).get());
  await assertFails(charlieDb.collection("follows").doc(followId).get());
  await assertFails(bobDb.collection("follows").doc(followId).delete());

  // Friend request: Alice sends to Bob
  const reqId = `${ALICE_UID}_${BOB_UID}`;
  await assertSucceeds(
    aliceDb.collection("friend_requests").doc(reqId).set({
      senderId: ALICE_UID,
      receiverId: BOB_UID,
      senderName: "Alice",
      senderHandle: "@alice",
      senderAvatar: "",
      receiverName: "Bob",
      receiverAvatar: "",
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
      serverCreatedAt: ts,
    })
  );

  // Alice cannot self-accept; Bob can accept; Charlie cannot read or mutate
  await assertFails(aliceDb.collection("friend_requests").doc(reqId).update({ status: "ACCEPTED", updatedAt: now + 10 }));
  await assertFails(charlieDb.collection("friend_requests").doc(reqId).get());
  await assertSucceeds(bobDb.collection("friend_requests").where("receiverId", "==", BOB_UID).get());
  await assertSucceeds(bobDb.collection("friend_requests").doc(reqId).update({ status: "ACCEPTED", updatedAt: now + 10 }));
});

test("Video calls enforce strict participant scoping and signaling transitions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = Date.now();
  const ts = new Date(now - 1000);

  await assertSucceeds(
    aliceDb.collection("video_calls").doc("call_1").set({
      callId: "call_1",
      callerId: ALICE_UID,
      callerName: "Alice",
      callerAvatar: "",
      calleeId: BOB_UID,
      calleeName: "Bob",
      calleeAvatar: "",
      channelId: "call_ch_1",
      participants: [ALICE_UID, BOB_UID],
      status: "RINGING",
      callerMicMuted: false,
      callerCameraOn: true,
      calleeMicMuted: false,
      calleeCameraOn: true,
      createdAt: now,
      updatedAt: now,
      serverCreatedAt: ts,
    })
  );

  await assertSucceeds(bobDb.collection("video_calls").where("participants", "array-contains", BOB_UID).get());
  await assertSucceeds(bobDb.collection("video_calls").doc("call_1").update({ status: "CONNECTED", calleeCameraOn: false, updatedAt: now + 50 }));
  await assertFails(bobDb.collection("video_calls").doc("call_1").update({ callerMicMuted: true, updatedAt: now + 55 }));
  await assertFails(aliceDb.collection("video_calls").doc("call_1").update({ calleeCameraOn: true, updatedAt: now + 58 }));
  await assertFails(charlieDb.collection("video_calls").doc("call_1").get());
  await assertFails(charlieDb.collection("video_calls").doc("call_1").update({ status: "ENDED", updatedAt: now + 60 }));
});

test("Store orders, Subscriptions, and Admin Moderation enforce ownership and RBAC", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = Date.now();
  const ts = new Date(now - 1000);

  // Store order: Alice buys from Bob
  await assertSucceeds(
    aliceDb.collection("store_orders").doc("ord_1").set({
      buyerId: ALICE_UID,
      buyerName: "Alice",
      buyerPhone: "0550123456",
      buyerWilaya: "الجزائر (16)",
      shippingAddress: "حيدرة",
      sellerId: BOB_UID,
      sellerName: "Bob Store",
      productId: "prod_1",
      productTitle: "هاتف ذكي",
      unitPrice: 45000,
      quantity: 2,
      totalPrice: 90000,
      status: "PENDING",
      participants: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
      serverCreatedAt: ts,
    })
  );
  await assertSucceeds(bobDb.collection("store_orders").where("participants", "array-contains", BOB_UID).get());
  await assertSucceeds(bobDb.collection("store_orders").doc("ord_1").update({ status: "CONFIRMED", updatedAt: now + 10 }));
  await assertFails(charlieDb.collection("store_orders").doc("ord_1").get());

  // Subscriptions: owner-only
  await assertSucceeds(
    aliceDb.collection("subscriptions").doc(ALICE_UID).set({
      userId: ALICE_UID,
      planId: "PRO",
      planTitle: "izexs Pro",
      priceDzd: 1200,
      status: "ACTIVE",
      autoRenew: true,
      startedAt: now,
      expiresAt: now + 2592000000,
      updatedAt: now,
      serverCreatedAt: ts,
    })
  );
  await assertFails(bobDb.collection("subscriptions").doc(ALICE_UID).get());

  // Admins collection is locked completely; admin privilege comes strictly from Auth custom claims
  await assertFails(charlieDb.collection("admins").doc(CHARLIE_UID).set({ role: "ADMIN" }));
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("admins").doc(CHARLIE_UID).set({ role: "ADMIN" });
  });
  await assertFails(charlieDb.collection("admins").doc(CHARLIE_UID).get());

  const adminCharlieDb = testEnv.authenticatedContext(CHARLIE_UID, { admin: true }).firestore();

  // Moderation reports: Alice submits OPEN report; Bob & non-claim Charlie cannot read/update; Admin custom-claim Charlie can review and update
  await assertSucceeds(
    aliceDb.collection("moderation_reports").doc("rep_1").set({
      reporterId: ALICE_UID,
      reporterName: "Alice",
      targetType: "POST",
      targetId: "post_bad_1",
      targetAuthorId: BOB_UID,
      targetTitle: "محتوى مخالف",
      reason: "إزعاج أو احتيال",
      status: "OPEN",
      adminNotes: "",
      createdAt: now,
      updatedAt: now,
      serverCreatedAt: ts,
    })
  );
  await assertFails(bobDb.collection("moderation_reports").doc("rep_1").get());
  await assertFails(charlieDb.collection("moderation_reports").doc("rep_1").get());
  await assertFails(aliceDb.collection("moderation_reports").doc("rep_1").update({ status: "ACTION_TAKEN", adminNotes: "Self", updatedAt: now + 10 }));
  await assertSucceeds(adminCharlieDb.collection("moderation_reports").get());
  await assertSucceeds(adminCharlieDb.collection("moderation_reports").doc("rep_1").update({ status: "ACTION_TAKEN", adminNotes: "Reviewed by admin", updatedAt: now + 20 }));
});

test("Transport accounts and Yassir ride dispatch enforce ownership and state transitions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = Date.now();
  const ts = new Date(now - 1000);

  // Bob registers as an online Driver; Alice cannot overwrite Bob's transport account
  await assertSucceeds(
    bobDb.collection("transport_accounts").doc(BOB_UID).set({
      userId: BOB_UID,
      fullName: "Bob Driver",
      handle: "@bob_yassir",
      avatarUrl: "",
      phone: "0550112233",
      wilaya: "الجزائر (16)",
      role: "DRIVER",
      vehicleModel: "Renault Symbol 2023",
      vehiclePlate: "01234-123-16",
      vehicleColor: "أبيض",
      vehicleType: "ECONOMY",
      seatsCount: 4,
      isDriverOnline: true,
      isRegistered: true,
      rating: 4.9,
      completedRidesCount: 12,
      createdAt: now,
      updatedAt: now,
      serverCreatedAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("transport_accounts").doc(BOB_UID).update({
      isDriverOnline: false,
      updatedAt: now + 10,
    })
  );

  // Alice requests a ride from Algiers to Blida
  await assertSucceeds(
    aliceDb.collection("transport_rides").doc("ride_1").set({
      rideId: "ride_1",
      passengerId: ALICE_UID,
      passengerName: "Alice",
      passengerPhone: "0550998877",
      driverId: "",
      driverName: "",
      driverPhone: "",
      vehicleInfo: "",
      pickupWilaya: "الجزائر (16)",
      pickupAddress: "باب الزوار",
      destinationWilaya: "البليدة (09)",
      destinationAddress: "وسط المدينة",
      rideType: "INTERCITY",
      distanceKm: 42,
      estimatedPriceDzd: 2400,
      passengerNotes: "رحلة سريعة",
      status: "REQUESTED",
      createdAt: now,
      updatedAt: now,
      serverCreatedAt: ts,
    })
  );

  // Passenger cannot accept their own ride
  await assertFails(
    aliceDb.collection("transport_rides").doc("ride_1").update({
      driverId: ALICE_UID,
      driverName: "Alice",
      driverPhone: "",
      vehicleInfo: "Fake",
      status: "ACCEPTED",
      updatedAt: now + 10,
    })
  );

  // Driver Bob lists open REQUESTED rides and accepts ride_1
  await assertSucceeds(bobDb.collection("transport_rides").where("status", "==", "REQUESTED").get());
  await assertSucceeds(
    bobDb.collection("transport_rides").doc("ride_1").update({
      driverId: BOB_UID,
      driverName: "Bob Driver",
      driverPhone: "0550112233",
      vehicleInfo: "Renault Symbol 2023 • 01234-123-16",
      status: "ACCEPTED",
      updatedAt: now + 20,
    })
  );

  // Charlie cannot read or hijack an already ACCEPTED ride between Alice and Bob
  await assertFails(charlieDb.collection("transport_rides").doc("ride_1").get());
  await assertFails(
    charlieDb.collection("transport_rides").doc("ride_1").update({
      status: "COMPLETED",
      updatedAt: now + 30,
    })
  );

  // Bob advances trip to IN_PROGRESS and COMPLETED
  await assertSucceeds(bobDb.collection("transport_rides").doc("ride_1").update({ status: "IN_PROGRESS", updatedAt: now + 40 }));
  await assertSucceeds(bobDb.collection("transport_rides").doc("ride_1").update({ status: "COMPLETED", updatedAt: now + 50 }));
});

test("Messages support 24h ttlExpireAt field and participant deletion for expired auto-cleanup", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = Date.now();
  const ts = new Date(now - 1000);
  const expireDate = new Date(now + 86_400_000);

  await assertSucceeds(
    aliceDb.collection("messages").doc("msg_ttl_1").set({
      senderId: ALICE_UID,
      senderName: "Alice",
      receiverId: BOB_UID,
      content: "Ephemeral 24h ciphertext",
      mediaType: "TEXT",
      createdAt: now,
      expiresAt: now + 86_400_000,
      ttlExpireAt: expireDate,
      isRead: false,
      isSelfDestructed: false,
      isBurnOnRead: false,
      burnCountdownSeconds: 5,
      participants: [ALICE_UID, BOB_UID],
      serverCreatedAt: ts,
    })
  );

  // Outsider Charlie cannot delete or read the ephemeral message
  await assertFails(charlieDb.collection("messages").doc("msg_ttl_1").delete());

  // Participant Bob can delete expired message during 24h cleanup sweep
  await assertSucceeds(bobDb.collection("messages").doc("msg_ttl_1").delete());
});

test("Groups enforce Leader-only member admission and Admin / Deputy Admin roles", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = Date.now();
  const ts = new Date(now - 1000);

  // Alice creates a group as Group Leader
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_1").set({
      groupId: "grp_1",
      name: "تجار الجزائر",
      description: "مجموعة خاصة بالصفقات والنقل",
      leaderId: ALICE_UID,
      leaderName: "Alice Leader",
      adminIds: [],
      deputyAdminIds: [],
      memberIds: [ALICE_UID],
      pendingMemberIds: [],
      memberNames: { [ALICE_UID]: "Alice Leader" },
      pendingMemberNames: {},
      isDiscoverable: true,
      ephemeral24hEnabled: true,
      lastMessagePreview: "",
      lastMessageAt: now,
      createdAt: now,
      updatedAt: now,
      serverCreatedAt: ts,
    })
  );

  // Non-member Bob cannot directly inject himself into memberIds (only Leader admits!)
  await assertFails(
    bobDb.collection("groups").doc("grp_1").update({
      memberIds: [ALICE_UID, BOB_UID],
      updatedAt: now + 5,
    })
  );

  // Non-member Bob cannot read group messages before admission
  await assertFails(bobDb.collection("groups").doc("grp_1").collection("messages").get());

  // Bob requests to join by adding himself to pendingMemberIds
  await assertSucceeds(
    bobDb.collection("groups").doc("grp_1").update({
      pendingMemberIds: [BOB_UID],
      pendingMemberNames: { [BOB_UID]: "Bob" },
      updatedAt: now + 10,
    })
  );

  // Leader Alice admits Bob and appoints Bob as Admin
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_1").update({
      pendingMemberIds: [],
      pendingMemberNames: {},
      memberIds: [ALICE_UID, BOB_UID],
      memberNames: { [ALICE_UID]: "Alice Leader", [BOB_UID]: "Bob" },
      adminIds: [BOB_UID],
      updatedAt: now + 20,
    })
  );

  // Even as Admin, Bob CANNOT admit Charlie without the Group Leader!
  await assertSucceeds(
    charlieDb.collection("groups").doc("grp_1").update({
      pendingMemberIds: [CHARLIE_UID],
      pendingMemberNames: { [CHARLIE_UID]: "Charlie" },
      updatedAt: now + 25,
    })
  );
  await assertFails(
    bobDb.collection("groups").doc("grp_1").update({
      pendingMemberIds: [],
      pendingMemberNames: {},
      memberIds: [ALICE_UID, BOB_UID, CHARLIE_UID],
      updatedAt: now + 30,
    })
  );

  // Leader Alice admits Charlie and assigns him as Deputy Admin
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_1").update({
      pendingMemberIds: [],
      pendingMemberNames: {},
      memberIds: [ALICE_UID, BOB_UID, CHARLIE_UID],
      memberNames: { [ALICE_UID]: "Alice Leader", [BOB_UID]: "Bob", [CHARLIE_UID]: "Charlie" },
      deputyAdminIds: [CHARLIE_UID],
      updatedAt: now + 35,
    })
  );

  // Admitted members can send and read group messages
  await assertSucceeds(
    bobDb.collection("groups").doc("grp_1").collection("messages").doc("gm_1").set({
      messageId: "gm_1",
      groupId: "grp_1",
      senderId: BOB_UID,
      senderName: "Bob",
      senderRole: "ADMIN",
      content: "أهلاً بالجميع في الجروب",
      createdAt: now + 40,
      expiresAt: now + 86_400_040,
      serverCreatedAt: ts,
    })
  );
  await assertSucceeds(charlieDb.collection("groups").doc("grp_1").collection("messages").get());
});

test("Social post comments sync online with self-only like toggling and public profile presence updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = Date.now();
  const ts = new Date(now - 1000);

  // Public profile online presence heartbeat update allowed for owner only
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      name: "Alice Online",
      handle: "@alice_dz",
      accountType: "STANDARD",
      verificationStatus: "UNVERIFIED",
      discoverable: true,
      lastActiveAt: now,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).update({
      lastActiveAt: now + 5000,
      updatedAt: new Date(now - 500),
    })
  );
  await assertFails(
    bobDb.collection("public_profiles").doc(ALICE_UID).update({
      lastActiveAt: now + 9000,
      updatedAt: new Date(now - 400),
    })
  );

  // Alice publishes post and Bob comments on it
  await assertSucceeds(
    aliceDb.collection("social_posts").doc("post_c1").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      content: "منشور جديد مع تعليقات فورية",
      likesCount: 0,
      commentsCount: 0,
      sharesCount: 0,
      timestamp: now,
      visibility: "PUBLIC",
      serverCreatedAt: ts,
    })
  );

  await assertSucceeds(
    bobDb.collection("social_posts").doc("post_c1").collection("comments").doc("c_1").set({
      commentId: "c_1",
      postId: "post_c1",
      authorId: BOB_UID,
      authorName: "Bob",
      authorAvatar: "",
      content: "تعليق رائع جداً!",
      likedByIds: [],
      createdAt: now,
      serverCreatedAt: ts,
    })
  );

  // Bob updates post commentsCount + sharesCount safely
  await assertSucceeds(
    bobDb.collection("social_posts").doc("post_c1").update({
      commentsCount: 1,
      sharesCount: 1,
    })
  );

  // Charlie can read comments and toggle ONLY his own UID in likedByIds
  await assertSucceeds(
    charlieDb.collection("social_posts").doc("post_c1").collection("comments").get()
  );
  await assertSucceeds(
    charlieDb.collection("social_posts").doc("post_c1").collection("comments").doc("c_1").update({
      likedByIds: [CHARLIE_UID],
    })
  );

  // Charlie cannot forge Alice's like or edit Bob's comment text
  await assertFails(
    charlieDb.collection("social_posts").doc("post_c1").collection("comments").doc("c_1").update({
      likedByIds: [CHARLIE_UID, ALICE_UID],
    })
  );
  await assertFails(
    charlieDb.collection("social_posts").doc("post_c1").collection("comments").doc("c_1").update({
      content: "Tampered comment",
    })
  );

  // Bob posts a threaded reply to Charlie/Bob comment with optional parentCommentId & replyToAuthorName
  await assertSucceeds(
    charlieDb.collection("social_posts").doc("post_c1").collection("comments").doc("c_reply_1").set({
      commentId: "c_reply_1",
      postId: "post_c1",
      authorId: CHARLIE_UID,
      authorName: "Charlie",
      authorAvatar: "",
      parentCommentId: "c_1",
      replyToAuthorName: "Bob",
      content: "أوافقك الرأي تماماً!",
      likedByIds: [],
      createdAt: now + 100,
      serverCreatedAt: ts,
    })
  );

  // Oversized replyToAuthorName or invalid extra keys are rejected
  await assertFails(
    charlieDb.collection("social_posts").doc("post_c1").collection("comments").doc("c_reply_bad").set({
      commentId: "c_reply_bad",
      postId: "post_c1",
      authorId: CHARLIE_UID,
      authorName: "Charlie",
      authorAvatar: "",
      parentCommentId: "c_1",
      replyToAuthorName: "X".repeat(200),
      content: "رد غير صالح",
      likedByIds: [],
      createdAt: now + 150,
      serverCreatedAt: ts,
    })
  );

  // Charlie cannot delete Bob's comment, but post owner Alice OR comment author Bob can
  await assertFails(
    charlieDb.collection("social_posts").doc("post_c1").collection("comments").doc("c_1").delete()
  );
  await assertSucceeds(
    aliceDb.collection("social_posts").doc("post_c1").collection("comments").doc("c_1").delete()
  );
});

test("Daily snaps enforce view-once self-append, self-only emoji reactions, and owner create/delete", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = Date.now();
  const ts = new Date(now - 1000);

  // Unauthenticated cannot read or create daily snaps
  await assertFails(unauthDb.collection("daily_snaps").where("status", "==", "ACTIVE").get());
  await assertFails(
    unauthDb.collection("daily_snaps").doc("snap_1").set({
      snapId: "snap_1",
      authorId: ALICE_UID,
      authorName: "Alice",
      mediaUrl: "data:image/webp;base64,AAAA",
      viewedByIds: [],
      reactions: {},
      createdAt: now,
      expiresAt: now + 86_400_000,
      status: "ACTIVE",
      serverCreatedAt: ts,
    })
  );

  // Alice cannot spoof viewedByIds or reactions on create
  await assertFails(
    aliceDb.collection("daily_snaps").doc("snap_bad").set({
      snapId: "snap_bad",
      authorId: ALICE_UID,
      authorName: "Alice",
      authorAvatar: "",
      mediaUrl: "data:image/webp;base64,AAAA",
      caption: "لقطة اليوم",
      viewedByIds: [BOB_UID],
      reactions: {},
      createdAt: now,
      expiresAt: now + 86_400_000,
      status: "ACTIVE",
      serverCreatedAt: ts,
    })
  );

  // Valid daily snap creation by Alice
  await assertSucceeds(
    aliceDb.collection("daily_snaps").doc("snap_1").set({
      snapId: "snap_1",
      authorId: ALICE_UID,
      authorName: "Alice",
      authorAvatar: "",
      mediaUrl: "data:image/webp;base64,AAAA",
      caption: "قهوة الصباح في وهران",
      viewedByIds: [],
      reactions: {},
      createdAt: now,
      expiresAt: now + 86_400_000,
      status: "ACTIVE",
      serverCreatedAt: ts,
    })
  );

  // Signed-in Bob can list active daily snaps
  await assertSucceeds(bobDb.collection("daily_snaps").where("status", "==", "ACTIVE").get());

  // Bob marks snap viewed once and adds his own emoji reaction
  await assertSucceeds(
    bobDb.collection("daily_snaps").doc("snap_1").update({
      viewedByIds: [BOB_UID],
    })
  );
  await assertSucceeds(
    bobDb.collection("daily_snaps").doc("snap_1").update({
      [`reactions.${BOB_UID}`]: "🔥",
    })
  );

  // Bob cannot add Charlie to viewedByIds, remove his own view, tamper with Alice's mediaUrl, or forge Charlie's reaction
  await assertFails(
    bobDb.collection("daily_snaps").doc("snap_1").update({
      viewedByIds: [BOB_UID, CHARLIE_UID],
    })
  );
  await assertFails(
    bobDb.collection("daily_snaps").doc("snap_1").update({
      viewedByIds: [],
    })
  );
  await assertFails(
    bobDb.collection("daily_snaps").doc("snap_1").update({
      [`reactions.${CHARLIE_UID}`]: "❤️",
    })
  );
  await assertFails(
    bobDb.collection("daily_snaps").doc("snap_1").update({
      mediaUrl: "https://evil.example/fake.jpg",
    })
  );

  // Charlie marks his own view & reaction cleanly alongside Bob's
  await assertSucceeds(
    charlieDb.collection("daily_snaps").doc("snap_1").update({
      viewedByIds: [BOB_UID, CHARLIE_UID],
      [`reactions.${CHARLIE_UID}`]: "❤️",
    })
  );

  // Only owner Alice can delete her snap
  await assertFails(bobDb.collection("daily_snaps").doc("snap_1").delete());
  await assertSucceeds(aliceDb.collection("daily_snaps").doc("snap_1").delete());
});

test("Activity notifications enforce actor identity, target isolation, and recipient-only read/markRead", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = Date.now();
  const ts = new Date(now - 1000);

  // Unauthenticated cannot list or write activity notifications
  await assertFails(unauthDb.collection("activity_notifications").where("targetUserId", "==", ALICE_UID).get());
  await assertFails(
    unauthDb.collection("activity_notifications").doc("act_unauth").set({
      notificationId: "act_unauth",
      targetUserId: ALICE_UID,
      actorId: BOB_UID,
      actorName: "Bob",
      type: "POST_LIKE",
      message: "أعجب بمنشورك",
      isRead: false,
      createdAt: now,
      serverCreatedAt: ts,
    })
  );

  // Bob notifies Alice for POST_LIKE, MENTION, PROFILE_VISIT, GROUP_ADDED
  await assertSucceeds(
    bobDb.collection("activity_notifications").doc("act_like_1").set({
      notificationId: "act_like_1",
      targetUserId: ALICE_UID,
      actorId: BOB_UID,
      actorName: "Bob",
      actorHandle: "@bob_dz",
      actorAvatar: "",
      type: "POST_LIKE",
      message: "أعجب بمنشورك: عرض خاص",
      relatedPostId: "post_1",
      isRead: false,
      createdAt: now,
      serverCreatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("activity_notifications").doc("act_visit_1").set({
      notificationId: "act_visit_1",
      targetUserId: ALICE_UID,
      actorId: BOB_UID,
      actorName: "Bob",
      type: "PROFILE_VISIT",
      message: "قام بزيارة ملفك الشخصي",
      isRead: false,
      createdAt: now + 10,
      serverCreatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("activity_notifications").doc("act_mention_1").set({
      notificationId: "act_mention_1",
      targetUserId: ALICE_UID,
      actorId: BOB_UID,
      actorName: "Bob",
      type: "MENTION",
      message: "أشار إليك في تعليق: @alice_dz",
      relatedPostId: "post_1",
      isRead: false,
      createdAt: now + 20,
      serverCreatedAt: ts,
    })
  );

  // Cannot spoof another actorId, self-notify, use unknown type, or pre-mark isRead=true
  await assertFails(
    charlieDb.collection("activity_notifications").doc("act_spoof").set({
      notificationId: "act_spoof",
      targetUserId: ALICE_UID,
      actorId: BOB_UID,
      actorName: "Bob",
      type: "POST_LIKE",
      message: "Spoof",
      isRead: false,
      createdAt: now,
      serverCreatedAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("activity_notifications").doc("act_self").set({
      notificationId: "act_self",
      targetUserId: BOB_UID,
      actorId: BOB_UID,
      actorName: "Bob",
      type: "PROFILE_VISIT",
      message: "Self visit",
      isRead: false,
      createdAt: now,
      serverCreatedAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("activity_notifications").doc("act_badtype").set({
      notificationId: "act_badtype",
      targetUserId: ALICE_UID,
      actorId: BOB_UID,
      actorName: "Bob",
      type: "ADMIN_ALERT",
      message: "Invalid type",
      isRead: false,
      createdAt: now,
      serverCreatedAt: ts,
    })
  );

  // Only target Alice can list her notifications; Bob/Charlie/unfiltered queries are rejected
  await assertSucceeds(
    aliceDb.collection("activity_notifications").where("targetUserId", "==", ALICE_UID).get()
  );
  await assertFails(
    bobDb.collection("activity_notifications").where("targetUserId", "==", ALICE_UID).get()
  );
  await assertFails(aliceDb.collection("activity_notifications").get());

  // Target Alice can mark as read, while Bob/Charlie cannot tamper with Alice's notification
  await assertSucceeds(
    aliceDb.collection("activity_notifications").doc("act_like_1").update({
      isRead: true,
    })
  );
  await assertFails(
    aliceDb.collection("activity_notifications").doc("act_like_1").update({
      message: "Tampered",
      isRead: true,
    })
  );
  await assertFails(
    bobDb.collection("activity_notifications").doc("act_like_1").update({
      isRead: true,
    })
  );
  await assertFails(charlieDb.collection("activity_notifications").doc("act_like_1").delete());
  await assertSucceeds(aliceDb.collection("activity_notifications").doc("act_like_1").delete());
});






