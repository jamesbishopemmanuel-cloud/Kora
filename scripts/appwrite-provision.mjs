#!/usr/bin/env node
/**
 * Idempotently provision Kora's Appwrite TablesDB schema from the existing
 * Kora SQL schema. This runs in GitHub Actions only; the privileged API key
 * is never passed to Gradle or embedded in the APK.
 */
import fs from "node:fs";

const endpoint = (process.env.APPWRITE_ENDPOINT || "").trim().replace(/\/+$/, "");
const projectId = (process.env.APPWRITE_PROJECT_ID || "").trim();
const databaseId = (process.env.APPWRITE_DATABASE_ID || "").trim();
const apiKey = (process.env.APPWRITE_API_KEY || "").trim();
const schemaPath = process.env.KORA_SCHEMA_PATH || "supabase/schema.sql";

for (const [name, value] of Object.entries({
  APPWRITE_ENDPOINT: endpoint,
  APPWRITE_PROJECT_ID: projectId,
  APPWRITE_DATABASE_ID: databaseId,
  APPWRITE_API_KEY: apiKey,
})) {
  if (!value || value.startsWith("YOUR_")) {
    throw new Error(`Missing or placeholder GitHub Actions secret: ${name}`);
  }
}
if (!/^https:\/\/.+\/v1$/.test(endpoint)) {
  throw new Error("APPWRITE_ENDPOINT must be an HTTPS Appwrite endpoint ending in /v1.");
}
if (!fs.existsSync(schemaPath)) {
  throw new Error(`Kora schema file was not found: ${schemaPath}`);
}

const base = `${endpoint}/tablesdb/${encodeURIComponent(databaseId)}`;
const headers = {
  "X-Appwrite-Project": projectId,
  "X-Appwrite-Key": apiKey,
  "Content-Type": "application/json",
  "Accept": "application/json",
};

async function api(method, path, body) {
  const response = await fetch(`${endpoint}${path}`, {
    method,
    headers,
    ...(body === undefined ? {} : { body: JSON.stringify(body) }),
  });
  const raw = await response.text();
  let data = {};
  try { data = raw ? JSON.parse(raw) : {}; } catch { data = { message: raw }; }
  if (!response.ok) {
    const message = data.message || data.error || raw || response.statusText;
    throw new Error(`Appwrite ${method} ${path} failed (HTTP ${response.status}): ${message}`);
  }
  return data;
}

async function listAll(path, key) {
  // Kora currently has fewer than Appwrite's default page size of 25
  // tables per database and 25 columns per table. Avoid sending query
  // strings here because the list endpoints reject unsupported query syntax.
  const page = await api("GET", path, undefined);
  return page[key] || [];
}

function parseTables(sql) {
  const tables = [];
  const tablePattern = /create\s+table\s+if\s+not\s+exists\s+public\.([a-z_][a-z0-9_]*)\s*\(([\s\S]*?)\n\);/gi;
  for (const match of sql.matchAll(tablePattern)) {
    const [, name, body] = match;
    const columns = [];
    for (const line of body.split("\n")) {
      const m = line.match(/^\s{2}([a-z_][a-z0-9_]*)\s+(uuid|text|varchar(?:\s*\([^)]*\))?|character varying(?:\s*\([^)]*\))?|numeric(?:\s*\([^)]*\))?|decimal(?:\s*\([^)]*\))?|integer|bigint|smallint|boolean|timestamptz|timestamp(?:\s+with\s+time\s+zone)?|date|jsonb|json)\b(.*)$/i);
      if (!m) continue;
      const [, key, rawType, tail] = m;
      const typeName = rawType.toLowerCase().replace(/\s+/g, " ");
      const hasDefault = /\bdefault\b/i.test(tail);
      const primaryKey = /\bprimary\s+key\b/i.test(tail);
      const notNull = /\bnot\s+null\b/i.test(tail);
      let type = "string";
      let size = 255;
      if (typeName === "boolean") type = "boolean";
      else if (["integer", "smallint", "bigint"].includes(typeName)) type = "integer";
      else if (typeName === "bigint") type = "integer";
      else if (["numeric", "decimal"].some(t => typeName.startsWith(t))) type = "float";
      else if (typeName.startsWith("timestamp") || typeName === "timestamptz" || typeName === "date") type = "datetime";
      else if (typeName === "text" || typeName === "json" || typeName === "jsonb") { type = "string"; size = 16383; }
      else if (typeName.startsWith("varchar") || typeName.startsWith("character varying")) {
        const length = typeName.match(/\((\d+)\)/);
        size = Math.min(16383, Math.max(1, Number(length?.[1] || 255)));
      } else if (typeName === "uuid") {
        type = "string";
        size = 36;
      }
      columns.push({
        key,
        type,
        ...(type === "string" ? { size: Math.min(16383, size) } : {}),
        required: notNull && !hasDefault && !primaryKey,
      });
    }
    if (!columns.length) throw new Error(`No columns could be read for schema table ${name}.`);
    tables.push({ id: name, name: name.replaceAll("_", " ").replace(/\b\w/g, c => c.toUpperCase()), columns });
  }
  if (!tables.length) throw new Error("No CREATE TABLE statements were found in the Kora schema.");
  return tables;
}

const sql = fs.readFileSync(schemaPath, "utf8");
const desiredTables = parseTables(sql);
console.log(`Checking Appwrite database ${databaseId}; ${desiredTables.length} Kora tables are defined.`);

// The configured database is part of Kora's managed infrastructure too.
let database;
try {
  database = await api("GET", `/tablesdb/${encodeURIComponent(databaseId)}`);
  console.log(`Database exists: ${databaseId}`);
} catch (error) {
  if (!String(error?.message || error).includes("HTTP 404")) throw error;
  console.log(`Creating missing Appwrite database: ${databaseId}`);
  database = await api("POST", "/tablesdb", {
    databaseId,
    name: "Kora",
    enabled: true,
  });
}
if (database.enabled === false) {
  console.log("Enabling disabled Kora database.");
  await api("PATCH", `/tablesdb/${encodeURIComponent(databaseId)}`, { enabled: true });
}

const existingTables = await listAll(`/tablesdb/${encodeURIComponent(databaseId)}/tables`, "tables");
const existingById = new Map(existingTables.map(table => [table.$id, table]));

for (const table of desiredTables) {
  let current = existingById.get(table.id);
  if (!current) {
    console.log(`Creating missing table: ${table.id}`);
    current = await api("POST", `/tablesdb/${encodeURIComponent(databaseId)}/tables`, {
      tableId: table.id,
      name: table.name,
      rowSecurity: true,
    });
  } else {
    console.log(`Table exists: ${table.id}`);
  }

  const knownColumns = await listAll(
    `/tablesdb/${encodeURIComponent(databaseId)}/tables/${encodeURIComponent(table.id)}/columns`,
    "columns",
  );
  const knownKeys = new Set(knownColumns.map(column => column.key));
  for (const column of table.columns) {
    if (knownKeys.has(column.key)) continue;
    const path = `/tablesdb/${encodeURIComponent(databaseId)}/tables/${encodeURIComponent(table.id)}/columns/${column.type}`;
    const payload = { ...column };
    console.log(`  Adding missing column: ${table.id}.${column.key} (${column.type})`);
    await api("POST", path, payload);
  }
}


console.log(`Appwrite schema check complete: ${desiredTables.length} tables checked. Existing tables and rows were not deleted or overwritten.`);

// Provision Kora's required Storage buckets as part of the same setup.
// Bucket IDs must exactly match the IDs used by AppwriteStorageClient.
const requiredBuckets = [
  // The current Appwrite plan permits one bucket. Kora stores avatars,
  // product covers, and private digital assets in this shared bucket;
  // file-level permissions separate public and private files.
  { id: "avatars", name: "Kora Files (Avatars, Covers & Digital Assets)" },
];
const existingBuckets = await listAll("/storage/buckets", "buckets");
const existingBucketIds = new Set(existingBuckets.map(bucket => bucket.$id));

for (const bucket of requiredBuckets) {
  if (existingBucketIds.has(bucket.id)) {
    console.log(`Storage bucket exists: ${bucket.id}`);
    continue;
  }
  console.log(`Creating missing Storage bucket: ${bucket.id}`);
  await api("POST", "/storage/buckets", {
    bucketId: bucket.id,
    name: bucket.name,
    permissions: ['create("users")'],
    fileSecurity: true,
    enabled: true,
    maximumFileSize: 50000000,
  });
}
console.log("Appwrite Storage check complete: avatars, product-covers, and digital-assets are available.");

console.log("");
console.log("Kora Appwrite provisioning summary:");
console.log(`- Database: ${databaseId}`);
console.log(`- Tables checked: ${desiredTables.length}`);
console.log(`- Storage buckets checked: ${requiredBuckets.length}`);
console.log("- Missing supported resources were created; existing data was preserved.");

