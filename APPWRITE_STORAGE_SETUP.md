# Kora Appwrite Storage setup

Kora uses Appwrite for authentication and file storage. PostgreSQL stores marketplace records. The Android app does not connect directly to PostgreSQL.

## 1. Create the Appwrite Storage bucket

Create one Appwrite Storage bucket with this exact ID:

- `avatars`

Kora maps its logical categories (avatars, product covers, and private digital assets) to this shared physical bucket to support Appwrite projects with a one-bucket limit.

Uploads use the signed-in user's Appwrite session:
- Avatar and product-cover files are uploaded with public-read permissions.
- Digital product files are private and readable by the uploading creator.

## 2. Configure the Kora backend

Deploy the Node.js service in `backend/` with Node.js 20 or newer. Set the start command to `npm start` and health-check path to `/health`.

Configure these backend-only environment variables:

- `DATABASE_URL`: PostgreSQL connection string.
- `APPWRITE_ENDPOINT`: Appwrite endpoint ending in `/v1`.
- `APPWRITE_PROJECT_ID`: Appwrite project ID.
- `APPWRITE_API_KEY`: server-only Appwrite API key with Storage permissions needed to create file tokens.
- `FLUTTERWAVE_SECRET_KEY`: server-only Flutterwave secret key.
- `PGSSL=true` if your PostgreSQL provider requires TLS.

Never put `DATABASE_URL`, `APPWRITE_API_KEY`, or `FLUTTERWAVE_SECRET_KEY` in Android BuildConfig, the app's `.env`, or a publicly accessible repository file.

## 3. Configure GitHub Actions

In GitHub repository **Settings → Secrets and variables → Actions**, set:

- `KORA_API_URL`: deployed Kora backend HTTPS URL, without a trailing slash.
- `APPWRITE_ENDPOINT`
- `APPWRITE_PROJECT_ID`
- `APPWRITE_RECOVERY_URL` (optional)
- `APPWRITE_VERIFICATION_URL` (optional)
- `FLUTTERWAVE_PUBLIC_KEY` (optional)

The Appwrite API key and PostgreSQL connection string are backend secrets only. They are not passed to the Android build.

## 4. Create the PostgreSQL schema

Create a PostgreSQL database and run `postgres/schema.sql` once in its SQL editor. The schema uses Appwrite user IDs as text keys and does not depend on Supabase Auth or Supabase Row Level Security.

## 5. Private downloads

The app stores private digital product files in Appwrite. When a buyer requests a download, the Kora backend checks for a paid order in PostgreSQL and then creates an Appwrite file token. The resulting URL is a bearer link; treat it as private.

## Migration note

Existing files in Supabase Storage are not copied automatically. Products with old Supabase asset paths must be uploaded again through Kora's Appwrite upload flow and their product records updated to the new `appwrite://digital-assets/{fileId}` format.
