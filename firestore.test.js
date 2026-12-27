const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_creator_1";
const BOB_UID = "bob_creator_2";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfilePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    channelName: "Dev Pulse Studio",
    niche: "AI & Open Source",
    defaultTone: "Energetic & Clear",
    targetAudience: "Developers and tech founders",
    speechRate: 1.0,
    speechPitch: 1.0,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validProjectPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    title: "Automate YouTube Videos with Open Source AI Agents",
    sourceType: "GITHUB",
    sourceInput: "https://github.com/darkzOGx/youtube-automation-agent",
    format: "VIDEO_16_9",
    tone: "Educational",
    status: "REVIEW",
    hookScore: 88,
    estimatedDurationSec: 185,
    strategySummary: "Walk viewers through the 7-agent automation architecture with a live workflow demo.",
    targetAudience: "Indie creators and Python developers",
    angle: "Zero-to-published pipeline in under 5 minutes",
    retentionTips: ["Open with the finished Short in the first 3 seconds", "Show scene approval UI"],
    altTitles: ["7 AI Agents That Run a YouTube Channel", "Turn Any GitHub Repo Into a Video"],
    seoDescription: "Full breakdown of the open-source YouTube automation agent pipeline.",
    seoTags: ["youtube automation", "ai agents", "github"],
    hashtags: ["#YouTubeAutomation", "#AIAgents"],
    thumbnailHeadline: "7 AI AGENTS",
    thumbnailPrompt: "Glowing dark studio desk with 7 connected neon crimson agent nodes",
    thumbnailMood: "High-contrast obsidian and crimson",
    cta: "Subscribe for weekly open-source AI workflows.",
    scenes: [
      {
        label: "Hook",
        durationSec: 12,
        narration: "What if a single GitHub link could write, storyboard, and prep your next video?",
        visualPrompt: "Fast zoom into GitHub repo turning into timeline scenes",
        caption: "ONE LINK -> FULL VIDEO",
      },
    ],
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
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

test("Unauthenticated users cannot read or write profiles or projects", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").set(validProjectPayload(ALICE_UID))
  );
});

test("Owner can create, read, and update ChannelProfile while cross-user is denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      channelName: "TubeAgent Official",
      speechRate: 1.15,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user access denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ channelName: "Hijack", updatedAt: new Date(Date.now() - 500) }));

  // Ghost field and invalid speechRate denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      speechRate: 5.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can create, list, edit, schedule, publish, and delete VideoProject", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceProjects = aliceDb.collection("users").doc(ALICE_UID).collection("projects");

  // Empty subcollection list succeeds
  await assertSucceeds(aliceProjects.get());

  // Create valid Kotlin-aligned payload (no @DocumentId `id` field)
  await assertSucceeds(aliceProjects.doc("proj_1").set(validProjectPayload(ALICE_UID)));

  // Reject payload containing forbidden `id` field
  await assertFails(aliceProjects.doc("proj_bad_id").set(validProjectPayload(ALICE_UID, { id: "proj_bad_id" })));

  // Reject future createdAt timestamp
  await assertFails(
    aliceProjects.doc("proj_future").set(validProjectPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) }))
  );

  // Reject cross-user read and list
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").get());

  // Valid partial edit: approve and schedule
  await assertSucceeds(
    aliceProjects.doc("proj_1").update({
      status: "SCHEDULED",
      scheduledAtEpochMs: Date.now() + 86400000,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Immutable createdAt mutation fails
  await assertFails(
    aliceProjects.doc("proj_1").update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Mark PUBLISHED (terminal state)
  await assertSucceeds(
    aliceProjects.doc("proj_1").update({
      status: "PUBLISHED",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Once PUBLISHED, reverting status or editing title must fail
  await assertFails(
    aliceProjects.doc("proj_1").update({
      status: "DRAFT",
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(
    aliceProjects.doc("proj_1").update({
      title: "Changed After Publish",
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Updating notes on PUBLISHED project succeeds
  await assertSucceeds(
    aliceProjects.doc("proj_1").update({
      notes: "Strong CTR in first 24 hours.",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Delete succeeds for owner, fails for other user
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").delete());
  await assertSucceeds(aliceProjects.doc("proj_1").delete());
});

test("Validation rejects invalid enums, oversized tags, and ghost fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const aliceProjects = aliceDb.collection("users").doc(ALICE_UID).collection("projects");

  await assertFails(aliceProjects.doc("bad_enum").set(validProjectPayload(ALICE_UID, { sourceType: "PODCAST" })));
  await assertFails(aliceProjects.doc("bad_format").set(validProjectPayload(ALICE_UID, { format: "SQUARE_1_1" })));
  await assertFails(aliceProjects.doc("bad_score").set(validProjectPayload(ALICE_UID, { hookScore: 150 })));
  await assertFails(
    aliceProjects.doc("bad_tags").set(
      validProjectPayload(ALICE_UID, { seoTags: Array.from({ length: 30 }, (_, i) => `tag${i}`) })
    )
  );
  await assertFails(aliceProjects.doc("ghost_field").set(validProjectPayload(ALICE_UID, { isVerified: true })));
});
