const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";

const ADMIN_UID = "admin_bpk_001";
const ADMIN_EMAIL = "bapak@gmail.com";
const IBU_UID = "ibu_002";
const IBU_EMAIL = "ibu@gmail.com";
const ANAK_UID = "anak_003";
const ANAK_EMAIL = "anak@gmail.com";
const STRANGER_UID = "stranger_999";
const STRANGER_EMAIL = "stranger@gmail.com";

const FAMILY_ID = "fam_keluarga_01";
const INVITE_CODE = "KELUARGA1";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 5000) {
  return new Date(Date.now() - msOffset);
}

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

async function seedFamilyWithAdmin() {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const ts = pastDate(10000);

  await assertSucceeds(
    adminDb.collection("families").doc(FAMILY_ID).set({
      name: "Keluarga Cemara",
      inviteCode: INVITE_CODE,
      adminUid: ADMIN_UID,
      adminEmail: ADMIN_EMAIL,
      memberUids: [ADMIN_UID],
      invitedEmails: [],
      meetUrl: "https://meet.google.com/new",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    adminDb.collection("family_invites").doc(INVITE_CODE).set({
      familyId: FAMILY_ID,
      familyName: "Keluarga Cemara",
      adminUid: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    adminDb
      .collection("families")
      .doc(FAMILY_ID)
      .collection("members")
      .doc(ADMIN_UID)
      .set({
        uid: ADMIN_UID,
        familyId: FAMILY_ID,
        adminUid: ADMIN_UID,
        memberUids: [ADMIN_UID],
        invitedEmails: [],
        displayName: "Bapak Admin",
        email: ADMIN_EMAIL,
        role: "ADMIN",
        deviceModel: "Pixel 9",
        latitude: -6.5971,
        longitude: 106.806,
        accuracyMeters: 8.5,
        batteryPercent: 86,
        networkLabel: "5G",
        liveSharing: true,
        activeMember: true,
        canShareLocation: true,
        canSendChat: true,
        canStartMeet: true,
        canEditGeofences: true,
        currentZoneName: "Rumah",
        pingRequested: false,
        pingSenderName: "",
        lastSeenAt: ts,
        createdAt: ts,
        updatedAt: ts,
      })
  );
}

test("Unauthenticated users are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ADMIN_UID).get());
  await assertFails(unauthDb.collection("families").get());
  await assertFails(unauthDb.collection("email_invites").get());
  await assertFails(unauthDb.collection("family_invites").doc(INVITE_CODE).get());
  await assertFails(
    unauthDb.collection("families").doc(FAMILY_ID).collection("members").get()
  );
  await assertFails(
    unauthDb.collection("families").doc(FAMILY_ID).collection("messages").get()
  );
});

test("UserProfile CRUD is strictly scoped to owner and rejects ghost fields / future timestamps", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const strangerDb = testEnv
    .authenticatedContext(STRANGER_UID, { email: STRANGER_EMAIL, email_verified: true })
    .firestore();
  const ts = pastDate();

  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      email: ADMIN_EMAIL,
      displayName: "Bapak",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Stranger cannot read or update
  await assertFails(strangerDb.collection("users").doc(ADMIN_UID).get());
  await assertFails(
    strangerDb.collection("users").doc(ADMIN_UID).update({ displayName: "Hacked" })
  );

  // Ghost field rejected
  await assertFails(
    adminDb.collection("users").doc(ADMIN_UID).update({
      isAdmin: true,
      updatedAt: pastDate(1000),
    })
  );

  // Future timestamp rejected
  await assertFails(
    adminDb.collection("users").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      email: ADMIN_EMAIL,
      displayName: "Future",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: ts,
    })
  );
});

test("Invite lookup allows get by exact code but blocks list scraping", async () => {
  await seedFamilyWithAdmin();
  const anakDb = testEnv
    .authenticatedContext(ANAK_UID, { email: ANAK_EMAIL, email_verified: true })
    .firestore();

  await assertSucceeds(
    anakDb.collection("family_invites").doc(INVITE_CODE).get()
  );
  await assertFails(anakDb.collection("family_invites").get());
});

test("Email invite allows verified Ibu to join, blocks unverified email spoof, and enforces role limits", async () => {
  await seedFamilyWithAdmin();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const ts = pastDate(2000);

  // Admin invites ibu@gmail.com via family invitedEmails + email_invites doc
  await assertSucceeds(
    adminDb.collection("families").doc(FAMILY_ID).update({
      invitedEmails: [IBU_EMAIL],
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    adminDb.collection("email_invites").doc("inv_ibu_01").set({
      familyId: FAMILY_ID,
      familyName: "Keluarga Cemara",
      adminUid: ADMIN_UID,
      adminName: "Bapak Admin",
      invitedEmail: IBU_EMAIL,
      assignedRole: "IBU",
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    adminDb
      .collection("families")
      .doc(FAMILY_ID)
      .collection("members")
      .doc(ADMIN_UID)
      .update({
        invitedEmails: [IBU_EMAIL],
        updatedAt: ts,
      })
  );

  // Unverified spoof attempt with ibu@gmail.com MUST fail
  const spoofedIbuDb = testEnv
    .authenticatedContext(IBU_UID, { email: IBU_EMAIL, email_verified: false })
    .firestore();
  await assertFails(
    spoofedIbuDb
      .collection("email_invites")
      .where("invitedEmail", "==", IBU_EMAIL)
      .get()
  );
  await assertFails(
    spoofedIbuDb.collection("families").doc(FAMILY_ID).get()
  );

  // Verified Ibu reads invite via filtered query and joins
  const ibuDb = testEnv
    .authenticatedContext(IBU_UID, { email: IBU_EMAIL, email_verified: true })
    .firestore();
  await assertSucceeds(
    ibuDb
      .collection("email_invites")
      .where("invitedEmail", "==", IBU_EMAIL)
      .get()
  );
  await assertSucceeds(
    ibuDb.collection("families").doc(FAMILY_ID).get()
  );

  // Ibu adds herself to memberUids and accepts email invite
  await assertSucceeds(
    ibuDb.collection("families").doc(FAMILY_ID).update({
      memberUids: [ADMIN_UID, IBU_UID],
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    ibuDb.collection("email_invites").doc("inv_ibu_01").update({
      status: "ACCEPTED",
      updatedAt: pastDate(1000),
    })
  );

  // Ibu cannot create her member doc with role ADMIN
  await assertFails(
    ibuDb
      .collection("families")
      .doc(FAMILY_ID)
      .collection("members")
      .doc(IBU_UID)
      .set({
        uid: IBU_UID,
        familyId: FAMILY_ID,
        adminUid: ADMIN_UID,
        memberUids: [ADMIN_UID, IBU_UID],
        invitedEmails: [IBU_EMAIL],
        displayName: "Ibu",
        email: IBU_EMAIL,
        role: "ADMIN",
        deviceModel: "vivo 1919",
        latitude: -6.598,
        longitude: 106.807,
        accuracyMeters: 10.0,
        batteryPercent: 43,
        networkLabel: "4G",
        liveSharing: true,
        activeMember: true,
        canShareLocation: true,
        canSendChat: true,
        canStartMeet: true,
        canEditGeofences: true,
        currentZoneName: "Rumah",
        pingRequested: false,
        pingSenderName: "",
        lastSeenAt: pastDate(1000),
        createdAt: pastDate(1000),
        updatedAt: pastDate(1000),
      })
  );

  // Ibu creates her member doc with role IBU
  await assertSucceeds(
    ibuDb
      .collection("families")
      .doc(FAMILY_ID)
      .collection("members")
      .doc(IBU_UID)
      .set({
        uid: IBU_UID,
        familyId: FAMILY_ID,
        adminUid: ADMIN_UID,
        memberUids: [ADMIN_UID, IBU_UID],
        invitedEmails: [IBU_EMAIL],
        displayName: "Ibu",
        email: IBU_EMAIL,
        role: "IBU",
        deviceModel: "vivo 1919",
        latitude: -6.598,
        longitude: 106.807,
        accuracyMeters: 10.0,
        batteryPercent: 43,
        networkLabel: "4G",
        liveSharing: true,
        activeMember: true,
        canShareLocation: true,
        canSendChat: true,
        canStartMeet: true,
        canEditGeofences: false,
        currentZoneName: "Rumah",
        pingRequested: false,
        pingSenderName: "",
        lastSeenAt: pastDate(1000),
        createdAt: pastDate(1000),
        updatedAt: pastDate(1000),
      })
  );

  // Ibu reads Admin's member doc by ID and adds her UID so list query includes Admin
  await assertSucceeds(
    ibuDb
      .collection("families")
      .doc(FAMILY_ID)
      .collection("members")
      .doc(ADMIN_UID)
      .update({
        memberUids: [ADMIN_UID, IBU_UID],
        updatedAt: pastDate(800),
      })
  );

  // Ibu updates her live GPS location
  await assertSucceeds(
    ibuDb
      .collection("families")
      .doc(FAMILY_ID)
      .collection("members")
      .doc(IBU_UID)
      .update({
        latitude: -6.599,
        longitude: 106.808,
        batteryPercent: 42,
        lastSeenAt: pastDate(500),
        updatedAt: pastDate(500),
      })
  );

  // Ibu cannot elevate her own permissions
  await assertFails(
    ibuDb
      .collection("families")
      .doc(FAMILY_ID)
      .collection("members")
      .doc(IBU_UID)
      .update({
        canEditGeofences: true,
        updatedAt: pastDate(500),
      })
  );

  // Admin Utama CAN manage Ibu's access permissions
  await assertSucceeds(
    adminDb
      .collection("families")
      .doc(FAMILY_ID)
      .collection("members")
      .doc(IBU_UID)
      .update({
        canEditGeofences: true,
        canSendChat: false,
        updatedAt: pastDate(400),
      })
  );
});

test("Geofences, Chat with Google Meet, Alerts, and Join Requests enforce strict query & ownership rules", async () => {
  await seedFamilyWithAdmin();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const anakDb = testEnv
    .authenticatedContext(ANAK_UID, { email: ANAK_EMAIL, email_verified: true })
    .firestore();
  const strangerDb = testEnv
    .authenticatedContext(STRANGER_UID, { email: STRANGER_EMAIL, email_verified: true })
    .firestore();
  const ts = pastDate(2000);

  // Anak submits join request via invite code
  await assertSucceeds(
    anakDb
      .collection("families")
      .doc(FAMILY_ID)
      .collection("join_requests")
      .doc(ANAK_UID)
      .set({
        requesterUid: ANAK_UID,
        familyId: FAMILY_ID,
        adminUid: ADMIN_UID,
        email: ANAK_EMAIL,
        displayName: "Anak",
        requestedRole: "ANAK",
        status: "PENDING",
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Anak cannot self-approve
  await assertFails(
    anakDb
      .collection("families")
      .doc(FAMILY_ID)
      .collection("join_requests")
      .doc(ANAK_UID)
      .update({ status: "APPROVED", updatedAt: pastDate(1000) })
  );

  // Admin approves join request
  await assertSucceeds(
    adminDb
      .collection("families")
      .doc(FAMILY_ID)
      .collection("join_requests")
      .doc(ANAK_UID)
      .update({ status: "APPROVED", updatedAt: pastDate(1000) })
  );

  // Admin creates geofence
  await assertSucceeds(
    adminDb
      .collection("families")
      .doc(FAMILY_ID)
      .collection("geofences")
      .doc("geo_home")
      .set({
        familyId: FAMILY_ID,
        adminUid: ADMIN_UID,
        createdByUid: ADMIN_UID,
        memberUids: [ADMIN_UID],
        invitedEmails: [],
        name: "Rumah",
        latitude: -6.5971,
        longitude: 106.806,
        radiusMeters: 250,
        zoneType: "HOME",
        active: true,
        notifyOnEnter: true,
        notifyOnExit: true,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Admin sends Google Meet invite in chat
  await assertSucceeds(
    adminDb
      .collection("families")
      .doc(FAMILY_ID)
      .collection("messages")
      .doc("msg_meet_1")
      .set({
        familyId: FAMILY_ID,
        senderUid: ADMIN_UID,
        senderName: "Bapak Admin",
        senderRole: "ADMIN",
        memberUids: [ADMIN_UID],
        invitedEmails: [],
        text: "Ayo gabung Google Meet keluarga sekarang",
        messageType: "MEET_INVITE",
        meetUrl: "https://meet.google.com/abc-defg-hij",
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Admin records geofence alert
  await assertSucceeds(
    adminDb
      .collection("families")
      .doc(FAMILY_ID)
      .collection("alerts")
      .doc("alert_1")
      .set({
        familyId: FAMILY_ID,
        actorUid: ADMIN_UID,
        actorName: "Bapak Admin",
        memberUids: [ADMIN_UID],
        invitedEmails: [],
        title: "Tiba di Rumah",
        body: "Bapak Admin memasuki zona aman Rumah",
        alertType: "GEOFENCE_ENTER",
        zoneName: "Rumah",
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Filtered Kotlin queries succeed for member
  await assertSucceeds(
    adminDb
      .collection("families")
      .doc(FAMILY_ID)
      .collection("geofences")
      .where("memberUids", "array-contains", ADMIN_UID)
      .get()
  );
  await assertSucceeds(
    adminDb
      .collection("families")
      .doc(FAMILY_ID)
      .collection("messages")
      .where("memberUids", "array-contains", ADMIN_UID)
      .get()
  );
  await assertSucceeds(
    adminDb
      .collection("families")
      .doc(FAMILY_ID)
      .collection("alerts")
      .where("memberUids", "array-contains", ADMIN_UID)
      .get()
  );

  // Stranger unfiltered, cross-user filtered, and direct document reads MUST fail
  await assertFails(
    strangerDb.collection("families").doc(FAMILY_ID).collection("messages").get()
  );
  await assertFails(
    strangerDb
      .collection("families")
      .doc(FAMILY_ID)
      .collection("messages")
      .where("memberUids", "array-contains", ADMIN_UID)
      .get()
  );
  await assertFails(
    strangerDb
      .collection("families")
      .doc(FAMILY_ID)
      .collection("messages")
      .doc("msg_meet_1")
      .get()
  );
});
