const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { onDocumentCreated, onDocumentUpdated } = require("firebase-functions/v2/firestore");
const { defineSecret } = require("firebase-functions/params");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { getAuth } = require("firebase-admin/auth");
const { getMessaging } = require("firebase-admin/messaging");
const { createHash, randomInt } = require("node:crypto");
const { RtcTokenBuilder, RtcRole } = require("agora-token");

const app = initializeApp();
const FIRESTORE_DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-bizconne-6db69475-d578-4e04-83f2-357032fad999";

const agoraAppId = defineSecret("AGORA_APP_ID");
const agoraAppCertificate = defineSecret("AGORA_APP_CERTIFICATE");

const TOKEN_TTL_SECONDS = 3600; // 1 hour expiring token
const RESET_WINDOW_MS = 15 * 60 * 1000;
const RESET_MIN_COOLDOWN_MS = 60 * 1000;
const MAX_RESET_SEND_ATTEMPTS = 3;
const MAX_RESET_VERIFY_ATTEMPTS = 5;

/**
 * Generates an expiring Agora RTC token for authenticated participants.
 * Supports 1-to-1 video calls (verifying caller/callee membership in `video_calls/{callId}`)
 * as well as live voice rooms (`voice_rooms/{roomId}`).
 */
exports.generateAgoraRtcToken = onCall(
  {
    secrets: [agoraAppId, agoraAppCertificate],
    enforceAppCheck: false,
    cors: false,
  },
  async (request) => {
    if (!request.auth || !request.auth.uid) {
      throw new HttpsError(
        "unauthenticated",
        "Authentication is required to obtain an Agora RTC token."
      );
    }

    const uidString = request.auth.uid;
    const data = request.data || {};
    const channelId =
      typeof data.channelId === "string" ? data.channelId.trim() : "";
    const callId = typeof data.callId === "string" ? data.callId.trim() : "";
    const numericUid = Number.isInteger(data.uid) && data.uid > 0 ? data.uid : 0;

    if (!channelId || channelId.length > 128) {
      throw new HttpsError(
        "invalid-argument",
        "A valid channelId (1..128 characters) is required."
      );
    }

    const db = getFirestore(app, FIRESTORE_DATABASE_ID);

    if (callId) {
      const callSnap = await db.collection("video_calls").doc(callId).get();
      if (!callSnap.exists) {
        throw new HttpsError("not-found", "Video call session does not exist.");
      }
      const callData = callSnap.data() || {};
      const participants = Array.isArray(callData.participants)
        ? callData.participants
        : [];
      if (!participants.includes(uidString)) {
        throw new HttpsError(
          "permission-denied",
          "Caller or callee membership is required for this call."
        );
      }
      if (callData.channelId !== channelId) {
        throw new HttpsError(
          "invalid-argument",
          "channelId does not match the call session."
        );
      }
      if (
        callData.status &&
        !["RINGING", "CONNECTED"].includes(callData.status)
      ) {
        throw new HttpsError(
          "failed-precondition",
          `Call is already in terminal state: ${callData.status}`
        );
      }
    }

    const appId = (agoraAppId.value() || "").trim();
    const appCertificate = (agoraAppCertificate.value() || "").trim();
    if (!appId || !appCertificate) {
      throw new HttpsError(
        "failed-precondition",
        "Agora server secrets (AGORA_APP_ID / AGORA_APP_CERTIFICATE) are not configured."
      );
    }

    const nowSeconds = Math.floor(Date.now() / 1000);
    const privilegeExpiredTs = nowSeconds + TOKEN_TTL_SECONDS;
    const token = RtcTokenBuilder.buildTokenWithUid(
      appId,
      appCertificate,
      channelId,
      numericUid,
      RtcRole.PUBLISHER,
      privilegeExpiredTs,
      privilegeExpiredTs
    );

    return {
      token,
      appId,
      channelId,
      uid: numericUid,
      expiresAtMs: privilegeExpiredTs * 1000,
    };
  }
);

/**
 * Enforces server-side sliding-window rate limiting on password reset / OTP requests and verification attempts.
 */
exports.checkPasswordResetRateLimit = onCall(
  {
    enforceAppCheck: false,
    cors: false,
  },
  async (request) => {
    const data = request.data || {};
    const emailRaw =
      typeof data.email === "string" ? data.email.trim().toLowerCase() : "";
    const action = data.action === "VERIFY" ? "VERIFY" : "SEND";
    const keySeed = emailRaw || request.rawRequest?.ip || "global";
    const limitDocId = createHash("sha256").update(`${action}:${keySeed}`).digest("hex").slice(0, 40);

    const db = getFirestore(app, FIRESTORE_DATABASE_ID);
    const docRef = db.collection("otp_rate_limits").doc(limitDocId);
    const now = Date.now();

    const result = await db.runTransaction(async (tx) => {
      const snap = await tx.get(docRef);
      const current = snap.exists ? snap.data() || {} : {};
      const existingTimestamps = Array.isArray(current.timestamps)
        ? current.timestamps.filter((ts) => typeof ts === "number" && now - ts < RESET_WINDOW_MS)
        : [];

      if (action === "SEND") {
        const lastSentAt = existingTimestamps.length > 0 ? Math.max(...existingTimestamps) : 0;
        const sinceLastMs = now - lastSentAt;
        if (lastSentAt > 0 && sinceLastMs < RESET_MIN_COOLDOWN_MS) {
          const waitSec = Math.ceil((RESET_MIN_COOLDOWN_MS - sinceLastMs) / 1000);
          throw new HttpsError(
            "resource-exhausted",
            `يرجى الانتظار ${waitSec} ثانية قبل إعادة إرسال رمز التحقق.`
          );
        }
        if (existingTimestamps.length >= MAX_RESET_SEND_ATTEMPTS) {
          const oldest = Math.min(...existingTimestamps);
          const waitSec = Math.max(1, Math.ceil((RESET_WINDOW_MS - (now - oldest)) / 1000));
          throw new HttpsError(
            "resource-exhausted",
            `تم تجاوز الحد الأقصى لطلبات الاستعادة. حاول مجدداً بعد ${waitSec} ثانية.`
          );
        }
      } else {
        if (existingTimestamps.length >= MAX_RESET_VERIFY_ATTEMPTS) {
          const oldest = Math.min(...existingTimestamps);
          const waitSec = Math.max(1, Math.ceil((RESET_WINDOW_MS - (now - oldest)) / 1000));
          throw new HttpsError(
            "resource-exhausted",
            `تم قفل التحقق من الرمز مؤقتاً بسبب كثرة المحاولات. حاول بعد ${waitSec} ثانية.`
          );
        }
      }

      const nextTimestamps = [...existingTimestamps, now];
      tx.set(
        docRef,
        {
          action,
          timestamps: nextTimestamps,
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
      return {
        allowed: true,
        remainingAttempts:
          (action === "SEND" ? MAX_RESET_SEND_ATTEMPTS : MAX_RESET_VERIFY_ATTEMPTS) -
          nextTimestamps.length,
      };
    });

    return result;
  }
);

async function fetchUserFcmToken(db, uid) {
  if (!uid) return "";
  try {
    const snap = await db.collection("users").doc(uid).get();
    if (!snap.exists) return "";
    const token = snap.data()?.fcmToken;
    return typeof token === "string" ? token.trim() : "";
  } catch (err) {
    console.warn(`Failed reading fcmToken for ${uid}:`, err.message);
    return "";
  }
}

async function fetchUserDisplayName(db, uid, fallback = "") {
  if (typeof fallback === "string" && fallback.trim()) {
    return fallback.trim().slice(0, 80);
  }
  if (!uid) return "";
  try {
    const pubSnap = await db.collection("public_profiles").doc(uid).get();
    const pubName = pubSnap.exists ? pubSnap.data()?.name : "";
    if (typeof pubName === "string" && pubName.trim()) {
      return pubName.trim().slice(0, 80);
    }
    const userSnap = await db.collection("users").doc(uid).get();
    const userName = userSnap.exists ? userSnap.data()?.name : "";
    if (typeof userName === "string" && userName.trim()) {
      return userName.trim().slice(0, 80);
    }
  } catch (err) {
    console.warn(`Failed resolving display name for ${uid}:`, err.message);
  }
  return "";
}

async function clearStaleFcmTokenIfUnregistered(db, uid, err) {
  const code = String(err?.code || err?.errorInfo?.code || "");
  if (
    code === "messaging/registration-token-not-registered" ||
    code === "messaging/invalid-registration-token"
  ) {
    try {
      await db.collection("users").doc(uid).update({
        fcmToken: FieldValue.delete(),
      });
    } catch (cleanupErr) {
      console.warn(`Failed clearing stale fcmToken for ${uid}:`, cleanupErr.message);
    }
  }
}

exports.onMessageCreatedSendPush = onDocumentCreated(
  {
    document: "messages/{messageId}",
    database: FIRESTORE_DATABASE_ID,
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const msg = snap.data() || {};
    const receiverId = typeof msg.receiverId === "string" ? msg.receiverId.trim() : "";
    const senderId = typeof msg.senderId === "string" ? msg.senderId.trim() : "";
    if (!receiverId || !senderId || receiverId === senderId) return;

    const db = getFirestore(app, FIRESTORE_DATABASE_ID);
    const token = await fetchUserFcmToken(db, receiverId);
    if (!token) return;

    const senderName =
      (await fetchUserDisplayName(db, senderId, msg.senderName)) || "رسالة جديدة";
    const mediaType = typeof msg.mediaType === "string" ? msg.mediaType : "TEXT";
    let preview = "لديك رسالة جديدة مشفرة";
    if (mediaType === "VOICE") {
      preview = "رسالة صوتية جديدة 🎙️";
    } else if (mediaType === "IMAGE") {
      preview = "أرسل لك صورة 📷";
    } else if (mediaType === "VIDEO") {
      preview = "أرسل لك فيديو 🎬";
    } else if (mediaType === "BURN_ON_READ") {
      preview = "رسالة سريعة مؤقتة 🔥";
    } else if (mediaType === "LOCATION") {
      preview = "📍 أرسل لك موقعه الجغرافي على الخريطة";
    }

    const messageId = String(event.params.messageId || "");
    try {
      await getMessaging(app).send({
        token,
        android: {
          priority: "high",
        },
        data: {
          type: "MESSAGE",
          messageId,
          eventId: `msg_${messageId}`,
          senderId,
          senderName,
          mediaType,
          preview,
          title: senderName,
          body: preview,
        },
      });
    } catch (err) {
      console.warn("FCM message push failed:", err.message);
      await clearStaleFcmTokenIfUnregistered(db, receiverId, err);
    }
  }
);

exports.onActivityNotificationCreatedSendPush = onDocumentCreated(
  {
    document: "activity_notifications/{notificationId}",
    database: FIRESTORE_DATABASE_ID,
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const item = snap.data() || {};
    const targetUserId = typeof item.targetUserId === "string" ? item.targetUserId.trim() : "";
    const actorId = typeof item.actorId === "string" ? item.actorId.trim() : "";
    if (!targetUserId || !actorId || targetUserId === actorId) return;

    const db = getFirestore(app, FIRESTORE_DATABASE_ID);
    const token = await fetchUserFcmToken(db, targetUserId);
    if (!token) return;

    const notificationId = String(item.notificationId || event.params.notificationId || "");
    const type = typeof item.type === "string" && item.type.trim()
      ? item.type.trim().toUpperCase()
      : "POST_LIKE";
    const actorName =
      (await fetchUserDisplayName(db, actorId, item.actorName)) || "مستخدم LAIT PRO";
    const actorAvatar = typeof item.actorAvatar === "string" && !item.actorAvatar.startsWith("data:")
      ? item.actorAvatar.trim().slice(0, 500)
      : "";
    const defaultBody =
      type === "PROFILE_VISIT"
        ? "قام بزيارة ملفك الشخصي 👀"
        : "تفاعل جديد على حسابك";
    const body =
      typeof item.message === "string" && item.message.trim()
        ? item.message.trim().slice(0, 220)
        : defaultBody;
    const title =
      type === "PROFILE_VISIT"
        ? `${actorName} زار ملفك الشخصي 👀`
        : actorName;

    try {
      await getMessaging(app).send({
        token,
        android: {
          priority: "high",
        },
        data: {
          type,
          notificationId,
          eventId: `act_${notificationId}`,
          actorId,
          actorName,
          actorAvatar,
          senderId: actorId,
          senderName: actorName,
          relatedPostId: String(item.relatedPostId || "").slice(0, 128),
          relatedGroupId: String(item.relatedGroupId || "").slice(0, 128),
          title,
          body,
          preview: body,
        },
      });
    } catch (err) {
      console.warn("FCM activity/profile-visit push failed:", err.message);
      await clearStaleFcmTokenIfUnregistered(db, targetUserId, err);
    }
  }
);

exports.onVideoCallCreatedSendPush = onDocumentCreated(
  {
    document: "video_calls/{callId}",
    database: FIRESTORE_DATABASE_ID,
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const call = snap.data() || {};
    if (call.status !== "RINGING") return;

    const calleeId = typeof call.calleeId === "string" ? call.calleeId.trim() : "";
    const callerId = typeof call.callerId === "string" ? call.callerId.trim() : "";
    if (!calleeId || !callerId || calleeId === callerId) return;

    const db = getFirestore(app, FIRESTORE_DATABASE_ID);
    const token = await fetchUserFcmToken(db, calleeId);
    if (!token) return;

    try {
      await getMessaging(app).send({
        token,
        android: {
          priority: "high",
          ttl: 30000,
        },
        data: {
          type: "INCOMING_CALL",
          callId: String(call.callId || event.params.callId || ""),
          channelId: String(call.channelId || event.params.callId || ""),
          callerId,
          callerName: String(call.callerName || "مستخدم litpro").slice(0, 80),
          callerAvatar: String(call.callerAvatar || "").slice(0, 500),
          calleeId,
          calleeName: String(call.calleeName || "").slice(0, 80),
          createdAt: String(call.createdAt || Date.now()),
        },
      });
    } catch (err) {
      console.warn("FCM incoming call push failed:", err.message);
    }
  }
);

exports.onVideoCallUpdatedSendCancel = onDocumentUpdated(
  {
    document: "video_calls/{callId}",
    database: FIRESTORE_DATABASE_ID,
  },
  async (event) => {
    const after = event.data?.after?.data();
    if (!after) return;
    if (!["DECLINED", "ENDED", "MISSED", "CONNECTED"].includes(after.status)) return;

    const calleeId = typeof after.calleeId === "string" ? after.calleeId.trim() : "";
    if (!calleeId) return;

    const db = getFirestore(app, FIRESTORE_DATABASE_ID);
    const token = await fetchUserFcmToken(db, calleeId);
    if (!token) return;

    try {
      await getMessaging(app).send({
        token,
        android: {
          priority: "high",
        },
        data: {
          type: "CALL_ENDED",
          callId: String(after.callId || event.params.callId || ""),
          status: String(after.status),
        },
      });
    } catch (err) {
      console.warn("FCM call cancel push failed:", err.message);
    }
  }
);

exports.onFriendRequestCreatedSendPush = onDocumentCreated(
  {
    document: "friend_requests/{requestId}",
    database: FIRESTORE_DATABASE_ID,
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const req = snap.data() || {};
    if (req.status && req.status !== "PENDING") return;

    const receiverId = typeof req.receiverId === "string" ? req.receiverId.trim() : "";
    const senderId = typeof req.senderId === "string" ? req.senderId.trim() : "";
    if (!receiverId || !senderId || receiverId === senderId) return;

    const db = getFirestore(app, FIRESTORE_DATABASE_ID);
    const token = await fetchUserFcmToken(db, receiverId);
    if (!token) return;

    const senderName =
      typeof req.senderName === "string" && req.senderName.trim()
        ? req.senderName.trim().slice(0, 80)
        : "مستخدم litpro";

    try {
      await getMessaging(app).send({
        token,
        android: {
          priority: "high",
        },
        data: {
          type: "FRIEND_REQUEST",
          requestId: String(event.params.requestId || ""),
          senderId,
          senderName,
          preview: "أرسل لك طلب صداقة جديد على litpro",
        },
      });
    } catch (err) {
      console.warn("FCM friend request push failed:", err.message);
    }
  }
);

const EMAIL_VERIFY_TTL_MS = 15 * 60 * 1000;
const EMAIL_VERIFY_COOLDOWN_MS = 60 * 1000;
const EMAIL_VERIFY_MAX_SEND_PER_HOUR = 5;
const EMAIL_VERIFY_MAX_ATTEMPTS = 5;

function hashEmailVerifyCode(uid, code) {
  return createHash("sha256").update(`${uid}:${code}`).digest("hex");
}

function buildVerificationEmailHtml(code, purpose = "REGISTER") {
  const isLogin = purpose === "LOGIN";
  const heading = isLogin
    ? "رمز التحقق لتسجيل الدخول في LAIT PRO"
    : "تأكيد بريدك الإلكتروني في LAIT PRO";
  const subtitle = isLogin
    ? "أدخل رمز التحقق المكون من 6 أرقام لإتمام تسجيل الدخول إلى حسابك:"
    : "أدخل رمز التأكيد المكون من 6 أرقام لتفعيل حسابك:";
  return `<div dir="rtl" style="font-family:sans-serif;padding:20px;background:#f8fafc;border-radius:12px;color:#0f172a">
    <h2 style="margin:0 0 12px">${heading}</h2>
    <p style="margin:0 0 12px">${subtitle}</p>
    <p style="font-size:30px;font-weight:bold;letter-spacing:8px;background:#ffffff;padding:14px 20px;border-radius:10px;display:inline-block;border:1px solid #cbd5e1">${code}</p>
    <p style="margin:12px 0 0;color:#475569;font-size:13px">هذا الرمز صالح لمدة 15 دقيقة. إذا لم تطلب هذا الرمز يمكنك تجاهل الرسالة.</p>
  </div>`;
}

async function dispatchSixDigitVerificationEmail(db, email, code, purpose = "REGISTER") {
  const isLogin = purpose === "LOGIN";
  const subject = isLogin
    ? "رمز التحقق لتسجيل الدخول في LAIT PRO"
    : "رمز تأكيد حسابك في LAIT PRO";
  const html = buildVerificationEmailHtml(code, purpose);

  const resendApiKey = (process.env.RESEND_API_KEY || "").trim();
  if (resendApiKey) {
    try {
      const resp = await fetch("https://api.resend.com/emails", {
        method: "POST",
        headers: {
          Authorization: `Bearer ${resendApiKey}`,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          from: process.env.RESEND_FROM_EMAIL || "litpro <onboarding@resend.dev>",
          to: [email],
          subject,
          html,
        }),
      });
      if (resp.ok) return "RESEND";
      console.warn("Resend returned non-OK status:", resp.status);
    } catch (mailErr) {
      console.warn("Resend email delivery failed:", mailErr.message);
    }
  }

  const sendGridApiKey = (process.env.SENDGRID_API_KEY || "").trim();
  if (sendGridApiKey) {
    try {
      const resp = await fetch("https://api.sendgrid.com/v3/mail/send", {
        method: "POST",
        headers: {
          Authorization: `Bearer ${sendGridApiKey}`,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          personalizations: [{ to: [{ email }] }],
          from: { email: process.env.SENDGRID_FROM_EMAIL || "noreply@litpro.app", name: "litpro" },
          subject,
          content: [{ type: "text/html", value: html }],
        }),
      });
      if (resp.ok) return "SENDGRID";
      console.warn("SendGrid returned non-OK status:", resp.status);
    } catch (mailErr) {
      console.warn("SendGrid email delivery failed:", mailErr.message);
    }
  }

  const brevoApiKey = (process.env.BREVO_API_KEY || "").trim();
  if (brevoApiKey) {
    try {
      const resp = await fetch("https://api.brevo.com/v3/smtp/email", {
        method: "POST",
        headers: {
          "api-key": brevoApiKey,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          sender: { name: "litpro", email: process.env.BREVO_FROM_EMAIL || "noreply@litpro.app" },
          to: [{ email }],
          subject,
          htmlContent: html,
        }),
      });
      if (resp.ok) return "BREVO";
      console.warn("Brevo returned non-OK status:", resp.status);
    } catch (mailErr) {
      console.warn("Brevo email delivery failed:", mailErr.message);
    }
  }

  // Fallback queue compatible with Firebase Trigger Email extension (`mail` collection)
  try {
    await db.collection("mail").add({
      to: [email],
      message: {
        subject,
        html,
      },
      createdAt: FieldValue.serverTimestamp(),
    });
    return "FIRESTORE_MAIL_QUEUE";
  } catch (queueErr) {
    console.warn("Firestore mail queue write failed:", queueErr.message);
    return "STORED_HASH_ONLY";
  }
}

/**
 * Generates and stores a hashed 6-digit email verification code in `email_verification_codes/{uid}`
 * with rate limiting and transactional HTTPS email delivery (Resend / SendGrid / Brevo / Firestore mail queue).
 */
exports.sendEmailVerificationCode = onCall(
  {
    enforceAppCheck: false,
    cors: false,
  },
  async (request) => {
    if (!request.auth || !request.auth.uid) {
      throw new HttpsError(
        "unauthenticated",
        "يجب تسجيل الدخول لإرسال رمز تأكيد البريد الإلكتروني."
      );
    }

    const uid = request.auth.uid;
    const data = request.data || {};
    const purpose = data.purpose === "LOGIN" ? "LOGIN" : "REGISTER";
    const forceSend = data.forceSend === true || purpose === "LOGIN";

    const authUser = await getAuth(app).getUser(uid);
    const email = typeof authUser.email === "string" ? authUser.email.trim().toLowerCase() : "";
    if (!email) {
      throw new HttpsError(
        "failed-precondition",
        "لا يوجد بريد إلكتروني مرتبط بهذا الحساب."
      );
    }
    if (authUser.emailVerified && !forceSend) {
      return { alreadyVerified: true, email };
    }

    const db = getFirestore(app, FIRESTORE_DATABASE_ID);
    const docRef = db.collection("email_verification_codes").doc(uid);
    const now = Date.now();
    const oneHourAgo = now - 60 * 60 * 1000;

    const code = String(randomInt(100000, 1000000));
    const codeHash = hashEmailVerifyCode(uid, code);

    await db.runTransaction(async (tx) => {
      const snap = await tx.get(docRef);
      const current = snap.exists ? snap.data() || {} : {};
      const sentHistory = Array.isArray(current.sentTimestamps)
        ? current.sentTimestamps.filter((ts) => typeof ts === "number" && ts > oneHourAgo)
        : [];
      const lastSentAt = sentHistory.length > 0 ? Math.max(...sentHistory) : 0;
      const isInitialLoginDispatch = purpose === "LOGIN" && forceSend && lastSentAt > 0 && (now - lastSentAt >= 10 * 1000);

      if (lastSentAt > 0 && now - lastSentAt < EMAIL_VERIFY_COOLDOWN_MS && !isInitialLoginDispatch) {
        const waitSec = Math.ceil((EMAIL_VERIFY_COOLDOWN_MS - (now - lastSentAt)) / 1000);
        throw new HttpsError(
          "resource-exhausted",
          `يرجى الانتظار ${waitSec} ثانية قبل إعادة إرسال رمز التأكيد.`
        );
      }
      if (sentHistory.length >= EMAIL_VERIFY_MAX_SEND_PER_HOUR && !isInitialLoginDispatch) {
        throw new HttpsError(
          "resource-exhausted",
          "تم بلوغ الحد الأقصى لطلبات تأكيد البريد. حاول مجدداً بعد ساعة."
        );
      }

      tx.set(docRef, {
        uid,
        email,
        purpose,
        codeHash,
        createdAtMs: now,
        expiresAtMs: now + EMAIL_VERIFY_TTL_MS,
        attempts: 0,
        sentTimestamps: [...sentHistory, now],
      });
    });

    const deliveryChannel = await dispatchSixDigitVerificationEmail(db, email, code, purpose);

    return {
      sent: true,
      email,
      purpose,
      expiresInMinutes: 15,
      deliveryChannel,
    };
  }
);

/**
 * Verifies the 6-digit email confirmation code for the signed-in user
 * and marks `emailVerified = true` via Firebase Admin Auth on match.
 */
exports.verifyEmailVerificationCode = onCall(
  {
    enforceAppCheck: false,
    cors: false,
  },
  async (request) => {
    if (!request.auth || !request.auth.uid) {
      throw new HttpsError(
        "unauthenticated",
        "يجب تسجيل الدخول أولاً للتحقق من الرمز."
      );
    }

    const uid = request.auth.uid;
    const rawCode = typeof request.data?.code === "string" ? request.data.code : "";
    const cleanCode = rawCode.replace(/\D/g, "").slice(0, 6);
    if (cleanCode.length !== 6) {
      throw new HttpsError(
        "invalid-argument",
        "يرجى إدخال رمز تأكيد مكون من 6 أرقام."
      );
    }

    const db = getFirestore(app, FIRESTORE_DATABASE_ID);
    const docRef = db.collection("email_verification_codes").doc(uid);
    const now = Date.now();
    const candidateHash = hashEmailVerifyCode(uid, cleanCode);

    const outcome = await db.runTransaction(async (tx) => {
      const snap = await tx.get(docRef);
      if (!snap.exists) {
        throw new HttpsError(
          "not-found",
          "لم يتم العثور على رمز تأكيد نشط. اطلب إرسال رمز جديد."
        );
      }
      const data = snap.data() || {};
      if (typeof data.expiresAtMs !== "number" || now > data.expiresAtMs) {
        tx.delete(docRef);
        return { status: "EXPIRED" };
      }
      const attempts = typeof data.attempts === "number" ? data.attempts : 0;
      if (attempts >= EMAIL_VERIFY_MAX_ATTEMPTS) {
        return { status: "LOCKED" };
      }
      if (data.codeHash !== candidateHash) {
        tx.update(docRef, { attempts: attempts + 1 });
        return { status: "MISMATCH", remaining: EMAIL_VERIFY_MAX_ATTEMPTS - (attempts + 1) };
      }
      tx.delete(docRef);
      return { status: "MATCH" };
    });

    if (outcome.status === "EXPIRED") {
      throw new HttpsError(
        "deadline-exceeded",
        "انتهت صلاحية رمز التأكيد. يرجى طلب رمز جديد."
      );
    }
    if (outcome.status === "LOCKED") {
      throw new HttpsError(
        "resource-exhausted",
        "تم استنفاد محاولات التحقق. يرجى طلب رمز جديد."
      );
    }
    if (outcome.status === "MISMATCH") {
      throw new HttpsError(
        "invalid-argument",
        `رمز التأكيد غير صحيح. المحاولات المتبقية: ${outcome.remaining}`
      );
    }

    await getAuth(app).updateUser(uid, { emailVerified: true });
    return { verified: true };
  }
);

