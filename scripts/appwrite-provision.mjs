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
  const all = [];
  for (let offset = 0; ; offset += 100) {
    const url = new URL(`${endpoint}${path}`);
    url.searchParams.append("queries[]", `limit(100)`);
    url.searchParams.append("queries[]", `offset(${offset})`);
    const relativePath = url.pathname.startsWith("/v1") ? url.pathname.slice(3) : url.pathname;
    const page = await api("GET", relativePath + url.search, undefined);
    const items = page[key] || [];
    all.push(...items);
    if (items.length < 100) return all;
  }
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

const database = await api("GET", `/tablesdb/${encodeURIComponent(databaseId)}`);
if (database.enabled === false) throw new Error("The configured Appwrite database is disabled.");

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
