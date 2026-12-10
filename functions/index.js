/**
 * Biva Connect - Cloud Functions Reference Implementation
 *
 * Deploy with: firebase deploy --only functions
 * Provides server-side Founder custom claim enforcement, cross-device multi-phone
 * account resolution (linking +8801724708654 & +966508116463 to the Founder's single UID),
 * and real-time FCM push notification delivery for incoming calls and messages.
 */
const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const admin = require("firebase-admin");

admin.initializeApp();

const DATABASE_ID = "ai-studio-android-bivaconn-88dbb3e7-2c62-4e9d-9c9b-78ca8219a946";
const FOUNDER_EMAIL = "rsrobinvai01@gmail.com";
const FOUNDER_PHONES = new Set(["+8801724708654", "+966508116463"]);

/**
 * Grants verified Founder custom claims ONLY after verifying Firebase Auth identity.
 */
exports.syncFounderPrivileges = onCall(async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }

  const user = await admin.auth().getUser(request.auth.uid);
  const emailVerified = user.emailVerified && user.email && user.email.toLowerCase() === FOUNDER_EMAIL;
  const phoneMatch = user.phoneNumber && FOUNDER_PHONES.has(user.phoneNumber);

  if (!emailVerified && !phoneMatch) {
    throw new HttpsError("permission-denied", "Caller is not the verified Biva Connect Founder.");
  }

  await admin.auth().setCustomUserClaims(user.uid, {
    founder: true,
    verified: true,
    role: "founder",
  });

  return { ok: true, uid: user.uid, handle: "robinbro69" };
});

/**
 * Issues a custom Firebase Auth token when signing in with a secondary linked phone
 * verified by Firebase Phone Auth so multiple international numbers resolve to one UID.
 */
exports.resolveLinkedPhoneSession = onCall(async (request) => {
  if (!request.auth || !request.auth.token.phone_number) {
    throw new HttpsError("unauthenticated", "Verified phone token required.");
  }

  const verifiedPhone = request.auth.token.phone_number;
  const db = admin.firestore(DATABASE_ID);
  const crypto = require("node:crypto");
  const phoneHash = crypto.createHash("sha256").update(verifiedPhone).digest("hex");

  const hashDoc = await db.collection("phone_hashes").doc(phoneHash).get();
  if (!hashDoc.exists) {
    return { primaryUid: request.auth.uid, customToken: null };
  }

  const targetUid = hashDoc.data().userId;
  if (targetUid === request.auth.uid) {
    return { primaryUid: targetUid, customToken: null };
  }

  const customToken = await admin.auth().createCustomToken(targetUid);
  return { primaryUid: targetUid, customToken };
});

/**
 * Dispatches FCM push notifications whenever a new user notification document is created.
 */
exports.dispatchBivaPushNotification = onDocumentCreated(
  {
    document: "users/{userId}/notifications/{notificationId}",
    database: DATABASE_ID,
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;

    const { userId } = event.params;
    const notif = snap.data();
    const db = admin.firestore(DATABASE_ID);
    const securityDoc = await db.collection("users").doc(userId).collection("private").doc("security").get();
    if (!securityDoc.exists) return;

    const security = securityDoc.data();
    if (!security.pushEnabled || !security.fcmToken) return;

    await admin.messaging().send({
      token: security.fcmToken,
      notification: {
        title: notif.title || "Biva Connect",
        body: notif.body || "New notification",
      },
      data: {
        type: notif.type || "message",
        referenceId: notif.referenceId || "",
      },
      android: {
        priority: notif.type === "call_incoming" ? "high" : "normal",
      },
    });
  }
);
