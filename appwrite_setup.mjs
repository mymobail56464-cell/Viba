// Biva Connect — Automated Appwrite Cloud Database & Storage Provisioning Script
// Usage (Node.js 18+ required, zero npm dependencies):
//   export APPWRITE_API_KEY="your_temporary_server_api_key"
//   node appwrite_setup.mjs
//
// Security note: Create a temporary API key in Appwrite Console (Overview -> Integrations -> API Keys)
// with databases.write, collections.write, attributes.write, indexes.write, buckets.write scopes,
// run this script once from your computer, and then revoke/delete the temporary key.

const ENDPOINT = "https://fra.cloud.appwrite.io/v1";
const PROJECT_ID = "6b1914a50037ef671131";
const DATABASE_ID = "biva_db";
const BUCKET_ID = "biva-media";
const API_KEY = process.env.APPWRITE_API_KEY;

if (!API_KEY) {
  console.error("Error: Set APPWRITE_API_KEY environment variable first.");
  process.exit(1);
}

const headers = {
  "Content-Type": "application/json",
  "X-Appwrite-Project": PROJECT_ID,
  "X-Appwrite-Key": API_KEY,
};

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

async function api(method, path, body) {
  const res = await fetch(`${ENDPOINT}${path}`, {
    method,
    headers,
    body: body ? JSON.stringify(body) : undefined,
  });
  const text = await res.text();
  const data = text ? JSON.parse(text) : {};
  if (!res.ok) {
    if (res.status === 409) return { alreadyExists: true, data };
    throw new Error(`${method} ${path} -> ${res.status}: ${data.message || text}`);
  }
  return { alreadyExists: false, data };
}

async function ensureAttribute(colId, attr) {
  const base = `/databases/${DATABASE_ID}/collections/${colId}/attributes`;
  if (attr.type === "string") {
    await api("POST", `${base}/string`, {
      key: attr.key,
      size: attr.size,
      required: !!attr.required,
      default: attr.required ? undefined : (attr.default ?? ""),
      array: !!attr.array,
    });
  } else if (attr.type === "boolean") {
    await api("POST", `${base}/boolean`, {
      key: attr.key,
      required: !!attr.required,
      default: attr.required ? undefined : (attr.default ?? false),
      array: !!attr.array,
    });
  } else if (attr.type === "integer") {
    await api("POST", `${base}/integer`, {
      key: attr.key,
      required: !!attr.required,
      default: attr.required ? undefined : (attr.default ?? 0),
      array: !!attr.array,
    });
  }
}

async function ensureIndex(colId, idx) {
  for (let attempt = 0; attempt < 8; attempt++) {
    try {
      await api("POST", `/databases/${DATABASE_ID}/collections/${colId}/indexes`, {
        key: idx.key,
        type: "key",
        attributes: idx.attributes,
      });
      return;
    } catch (err) {
      if (err.message.includes("not available") || err.message.includes("processing")) {
        await sleep(1000);
      } else {
        throw err;
      }
    }
  }
}

const collections = [
  {
    id: "profiles",
    permissions: ['create("users")', 'read("users")'],
    documentSecurity: true,
    attributes: [
      { type: "string", key: "user_id", size: 64, required: true },
      { type: "string", key: "display_name", size: 100 },
      { type: "string", key: "biva_id", size: 32 },
      { type: "string", key: "bio", size: 400 },
      { type: "string", key: "avatar_url", size: 1500 },
      { type: "string", key: "cover_url", size: 1500 },
      { type: "string", key: "country_code", size: 12, default: "BD" },
      { type: "boolean", key: "discoverable", default: true },
      { type: "boolean", key: "founder", default: false },
      { type: "boolean", key: "verified", default: false },
      { type: "string", key: "role", size: 24, default: "user" },
      { type: "string", key: "creator_attribution", size: 120 },
      { type: "string", key: "presence_status", size: 24, default: "online" },
      { type: "integer", key: "followers_count", default: 0 },
      { type: "integer", key: "following_count", default: 0 },
    ],
    indexes: [
      { key: "idx_biva_id", attributes: ["biva_id"] },
      { key: "idx_discoverable", attributes: ["discoverable"] },
    ],
  },
  {
    id: "private_user_info",
    permissions: ['create("users")'],
    documentSecurity: true,
    attributes: [
      { type: "string", key: "user_id", size: 64, required: true },
      { type: "string", key: "email", size: 255 },
      { type: "string", key: "primary_phone", size: 32 },
      { type: "string", key: "linked_phones", size: 32, array: true, default: undefined },
      { type: "boolean", key: "read_receipts_enabled", default: true },
      { type: "boolean", key: "low_data_mode", default: false },
      { type: "string", key: "language", size: 16, default: "en" },
      { type: "string", key: "theme_mode", size: 16, default: "system" },
      { type: "boolean", key: "push_enabled", default: true },
      { type: "string", key: "fcm_token", size: 512 },
    ],
    indexes: [],
  },
  {
    id: "phone_hashes",
    permissions: ['create("users")', 'read("users")'],
    documentSecurity: true,
    attributes: [
      { type: "string", key: "phone_hash", size: 64, required: true },
      { type: "string", key: "user_id", size: 64, required: true },
      { type: "string", key: "biva_id", size: 32 },
      { type: "string", key: "display_name", size: 100 },
      { type: "boolean", key: "discoverable_by_phone", default: true },
    ],
    indexes: [
      { key: "idx_phone_hash", attributes: ["phone_hash"] },
      { key: "idx_ph_user", attributes: ["user_id"] },
      { key: "idx_ph_disc", attributes: ["discoverable_by_phone"] },
    ],
  },
  {
    id: "follow_edges",
    permissions: ['create("users")', 'read("users")'],
    documentSecurity: true,
    attributes: [
      { type: "string", key: "follower_uid", size: 64, required: true },
      { type: "string", key: "target_uid", size: 64, required: true },
      { type: "string", key: "follower_name", size: 100 },
      { type: "string", key: "follower_biva_id", size: 32 },
    ],
    indexes: [
      { key: "idx_follower", attributes: ["follower_uid"] },
      { key: "idx_target", attributes: ["target_uid"] },
    ],
  },
  {
    id: "friend_contacts",
    permissions: ['create("users")'],
    documentSecurity: true,
    attributes: [
      { type: "string", key: "owner_uid", size: 64, required: true },
      { type: "string", key: "friend_uid", size: 64, required: true },
      { type: "string", key: "display_name", size: 100 },
      { type: "string", key: "biva_id", size: 32 },
      { type: "string", key: "avatar_url", size: 1500 },
    ],
    indexes: [{ key: "idx_fr_owner", attributes: ["owner_uid"] }],
  },
  {
    id: "blocked_users",
    permissions: ['create("users")'],
    documentSecurity: true,
    attributes: [
      { type: "string", key: "owner_uid", size: 64, required: true },
      { type: "string", key: "blocked_uid", size: 64, required: true },
      { type: "string", key: "biva_id", size: 32 },
      { type: "string", key: "display_name", size: 100 },
    ],
    indexes: [{ key: "idx_bl_owner", attributes: ["owner_uid"] }],
  },
  {
    id: "notifications",
    permissions: ['create("users")'],
    documentSecurity: true,
    attributes: [
      { type: "string", key: "recipient_id", size: 64, required: true },
      { type: "string", key: "sender_id", size: 64, required: true },
      { type: "string", key: "sender_name", size: 100, default: "Biva User" },
      { type: "string", key: "type", size: 32, default: "message" },
      { type: "string", key: "title", size: 120, default: "New Notification" },
      { type: "string", key: "body", size: 500 },
      { type: "string", key: "reference_id", size: 128 },
      { type: "boolean", key: "read", default: false },
    ],
    indexes: [{ key: "idx_notif_recip", attributes: ["recipient_id"] }],
  },
  {
    id: "conversations",
    permissions: ['create("users")'],
    documentSecurity: true,
    attributes: [
      { type: "string", key: "title", size: 100 },
      { type: "string", key: "type", size: 24, default: "direct" },
      { type: "string", key: "participant_uids", size: 64, array: true, required: true },
      { type: "string", key: "created_by", size: 64, required: true },
      { type: "string", key: "last_message_text", size: 200 },
      { type: "string", key: "last_sender_id", size: 64 },
      { type: "string", key: "typing_uids", size: 64, array: true, default: undefined },
      { type: "string", key: "last_message_at", size: 64 },
    ],
    indexes: [{ key: "idx_conv_part", attributes: ["participant_uids"] }],
  },
  {
    id: "messages",
    permissions: ['create("users")'],
    documentSecurity: true,
    attributes: [
      { type: "string", key: "conversation_id", size: 64, required: true },
      { type: "string", key: "sender_id", size: 64, required: true },
      { type: "string", key: "sender_name", size: 100 },
      { type: "string", key: "participant_uids", size: 64, array: true, required: true },
      { type: "string", key: "text", size: 4000 },
      { type: "string", key: "type", size: 24, default: "text" },
      { type: "string", key: "media_url", size: 1500 },
      { type: "string", key: "media_thumb_url", size: 1500 },
      { type: "string", key: "reply_to_id", size: 128 },
      { type: "string", key: "reply_preview", size: 220 },
      { type: "string", key: "read_by_uids", size: 64, array: true, default: undefined },
      { type: "string", key: "delivered_to_uids", size: 64, array: true, default: undefined },
      { type: "boolean", key: "deleted", default: false },
      { type: "integer", key: "duration_sec", default: 0 },
    ],
    indexes: [
      { key: "idx_msg_conv", attributes: ["conversation_id"] },
      { key: "idx_msg_part", attributes: ["participant_uids"] },
    ],
  },
  {
    id: "stories",
    permissions: ['create("users")', 'read("users")'],
    documentSecurity: true,
    attributes: [
      { type: "string", key: "author_id", size: 64, required: true },
      { type: "string", key: "author_name", size: 100 },
      { type: "string", key: "author_biva_id", size: 32 },
      { type: "boolean", key: "author_verified", default: false },
      { type: "boolean", key: "author_founder", default: false },
      { type: "string", key: "caption", size: 350 },
      { type: "string", key: "media_type", size: 24, default: "text" },
      { type: "string", key: "media_url", size: 1500 },
      { type: "string", key: "background_hex", size: 16, default: "#162466" },
      { type: "string", key: "visibility", size: 24, default: "public" },
      { type: "integer", key: "reactions_count", default: 0 },
    ],
    indexes: [{ key: "idx_st_vis", attributes: ["visibility"] }],
  },
  {
    id: "story_reactions",
    permissions: ['create("users")', 'read("users")'],
    documentSecurity: true,
    attributes: [
      { type: "string", key: "story_id", size: 64, required: true },
      { type: "string", key: "reactor_uid", size: 64, required: true },
      { type: "string", key: "emoji", size: 16, default: "❤️" },
    ],
    indexes: [{ key: "idx_sr_story", attributes: ["story_id"] }],
  },
  {
    id: "posts",
    permissions: ['create("users")', 'read("users")'],
    documentSecurity: true,
    attributes: [
      { type: "string", key: "author_id", size: 64, required: true },
      { type: "string", key: "author_name", size: 100 },
      { type: "string", key: "author_biva_id", size: 32 },
      { type: "boolean", key: "author_verified", default: false },
      { type: "boolean", key: "author_founder", default: false },
      { type: "string", key: "caption", size: 1000 },
      { type: "string", key: "media_type", size: 24, default: "photo" },
      { type: "string", key: "media_url", size: 1500 },
      { type: "string", key: "thumbnail_url", size: 1500 },
      { type: "string", key: "visibility", size: 24, default: "public" },
      { type: "integer", key: "likes_count", default: 0 },
      { type: "integer", key: "comments_count", default: 0 },
    ],
    indexes: [
      { key: "idx_post_vis", attributes: ["visibility"] },
      { key: "idx_post_auth", attributes: ["author_id"] },
    ],
  },
  {
    id: "post_likes",
    permissions: ['create("users")', 'read("users")'],
    documentSecurity: true,
    attributes: [
      { type: "string", key: "post_id", size: 64, required: true },
      { type: "string", key: "liker_uid", size: 64, required: true },
    ],
    indexes: [{ key: "idx_pl_post", attributes: ["post_id"] }],
  },
  {
    id: "post_comments",
    permissions: ['create("users")', 'read("users")'],
    documentSecurity: true,
    attributes: [
      { type: "string", key: "post_id", size: 64, required: true },
      { type: "string", key: "author_id", size: 64, required: true },
      { type: "string", key: "author_name", size: 100 },
      { type: "string", key: "author_biva_id", size: 32 },
      { type: "string", key: "text", size: 500, required: true },
      { type: "string", key: "post_visibility", size: 24, default: "public" },
    ],
    indexes: [
      { key: "idx_pc_post", attributes: ["post_id"] },
      { key: "idx_pc_vis", attributes: ["post_visibility"] },
    ],
  },
  {
    id: "call_sessions",
    permissions: ['create("users")'],
    documentSecurity: true,
    attributes: [
      { type: "string", key: "caller_id", size: 64, required: true },
      { type: "string", key: "caller_name", size: 100 },
      { type: "string", key: "caller_biva_id", size: 32 },
      { type: "string", key: "participant_uids", size: 64, array: true, required: true },
      { type: "string", key: "call_type", size: 16, default: "voice" },
      { type: "string", key: "status", size: 24, default: "ringing" },
      { type: "string", key: "offer_sdp", size: 30000 },
      { type: "string", key: "answer_sdp", size: 30000 },
      { type: "string", key: "quality_mode", size: 24, default: "hd" },
      { type: "integer", key: "duration_sec", default: 0 },
    ],
    indexes: [{ key: "idx_cs_part", attributes: ["participant_uids"] }],
  },
  {
    id: "call_candidates",
    permissions: ['create("users")'],
    documentSecurity: true,
    attributes: [
      { type: "string", key: "call_id", size: 64, required: true },
      { type: "string", key: "sender_id", size: 64, required: true },
      { type: "string", key: "participant_uids", size: 64, array: true, required: true },
      { type: "string", key: "sdp_mid", size: 64 },
      { type: "integer", key: "sdp_m_line_index", default: 0 },
      { type: "string", key: "candidate", size: 2048, required: true },
    ],
    indexes: [
      { key: "idx_cc_call", attributes: ["call_id"] },
      { key: "idx_cc_part", attributes: ["participant_uids"] },
    ],
  },
  {
    id: "admins",
    permissions: [],
    documentSecurity: true,
    attributes: [{ type: "string", key: "user_id", size: 64, required: true }],
    indexes: [],
  },
  {
    id: "reports",
    permissions: ['create("users")'],
    documentSecurity: true,
    attributes: [
      { type: "string", key: "reporter_id", size: 64, required: true },
      { type: "string", key: "target_user_id", size: 128 },
      { type: "string", key: "target_content_id", size: 128 },
      { type: "string", key: "reason", size: 120 },
      { type: "string", key: "details", size: 1000 },
      { type: "string", key: "status", size: 24, default: "open" },
    ],
    indexes: [],
  },
];

async function main() {
  console.log("Creating Appwrite Database:", DATABASE_ID);
  await api("POST", "/databases", { databaseId: DATABASE_ID, name: "Biva Connect DB", enabled: true });

  for (const col of collections) {
    console.log("Setting up collection:", col.id);
    await api("POST", `/databases/${DATABASE_ID}/collections`, {
      collectionId: col.id,
      name: col.id,
      permissions: col.permissions,
      documentSecurity: col.documentSecurity,
      enabled: true,
    });
    for (const attr of col.attributes) {
      await ensureAttribute(col.id, attr);
    }
    if (col.indexes.length > 0) {
      await sleep(1500);
      for (const idx of col.indexes) {
        await ensureIndex(col.id, idx);
      }
    }
  }

  console.log("Creating Storage Bucket:", BUCKET_ID);
  await api("POST", "/storage/buckets", {
    bucketId: BUCKET_ID,
    name: BUCKET_ID,
    permissions: ['create("users")', 'read("any")'],
    fileSecurity: true,
    enabled: true,
    maximumFileSize: 52428800,
    allowedFileExtensions: ["jpg", "jpeg", "png", "webp", "mp4", "m4a", "aac"],
  });

  console.log("Appwrite setup complete!");
}

main().catch((err) => {
  console.error("Setup failed:", err.message);
  process.exit(1);
});
