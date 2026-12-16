# Kora API

This Node.js API connects the Kora Android app to PostgreSQL while using Appwrite for identity and file storage.

## Deploy

Use Node.js 20 or newer. Set the service start command to `npm start` and the health-check path to `/health`.

Configure these environment variables on the backend host:

- `DATABASE_URL`: PostgreSQL connection string.
- `PGSSL=true` when your PostgreSQL provider requires TLS.
- `APPWRITE_ENDPOINT`: Appwrite endpoint ending in `/v1`.
- `APPWRITE_PROJECT_ID`: Kora Appwrite project ID.
- `APPWRITE_API_KEY`: server-only Appwrite API key with permission to create Storage file tokens.
- `FLUTTERWAVE_SECRET_KEY`: server-only Flutterwave secret key.
- `PORT`: supplied automatically by most hosting providers.

Never put `DATABASE_URL`, `APPWRITE_API_KEY`, or `FLUTTERWAVE_SECRET_KEY` in the Android app or BuildConfig.

## PostgreSQL setup

Create a PostgreSQL database and run `postgres/schema.sql` once in its SQL editor. The schema uses Appwrite user IDs as text keys and has no Supabase auth or RLS dependencies.

## Android configuration

Set the GitHub Actions secret `KORA_API_URL` to the deployed API HTTPS base URL, without a trailing slash. Keep `APPWRITE_ENDPOINT` and `APPWRITE_PROJECT_ID` as Android build secrets. The Android app generates a short-lived Appwrite JWT for API calls; the backend validates it against Appwrite before reading or writing data.

## Storage

Kora uploads through the user's Appwrite session. Private product downloads are authorized by a paid PostgreSQL order, then the backend creates an Appwrite file token using its server-only API key.
