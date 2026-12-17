# Kavora API

The Kavora Android app uses Supabase Auth for identity, Supabase Storage for files, and a PostgreSQL database for marketplace data. This Node.js API connects to the PostgreSQL database, validates Supabase access tokens, and creates short-lived signed download URLs after checking paid orders.

## Deploy

Use Node.js 20 or newer. Set the service start command to `npm start` and the health-check path to `/health`.

Configure these environment variables on the backend host:

- `DATABASE_URL`: Supabase PostgreSQL connection string from Project Settings → Database. Use the pooler connection string if required by your host.
- `PGSSL=true` when your PostgreSQL provider requires TLS.
- `SUPABASE_URL`: Supabase project URL.
- `SUPABASE_PUBLISHABLE_KEY`: Supabase publishable key used to validate access tokens through Auth.
- `SUPABASE_SERVICE_ROLE_KEY`: server-only service-role key used only to create signed URLs for paid digital downloads.
- `FLUTTERWAVE_SECRET_KEY`: server-only Flutterwave secret key.
- `PORT`: supplied automatically by most hosting providers.

Never put `DATABASE_URL`, `SUPABASE_SERVICE_ROLE_KEY`, or `FLUTTERWAVE_SECRET_KEY` in the Android app, BuildConfig, or GitHub Android build secrets. The Android app only needs `SUPABASE_URL` and `SUPABASE_PUBLISHABLE_KEY`.

## PostgreSQL setup

Run `postgres/schema.sql` once in the Supabase SQL Editor. Kavora stores the Supabase Auth UUID as the profile ID and uses its API to enforce marketplace ownership and access rules. Keep the Kavora API deployed and do not expose the database connection string to Android clients.

## Supabase Auth and Storage

Enable Email provider in Supabase Authentication. Choose whether email confirmation is required. If enabled, users must confirm their email before signing in.

Run the bucket and Storage policy SQL in `SUPABASE_SETUP.md`. The `avatars` and `product-covers` buckets are public-read; `digital-assets` is private. Upload policies restrict each signed-in user to objects inside their own user-ID folder. Paid downloads are delivered through short-lived signed URLs created by this backend after verifying a paid order.

## Android configuration

Add these GitHub Actions repository secrets for the APK workflow:

- `KORA_API_URL`: deployed Kavora API HTTPS base URL, without a trailing slash.
- `SUPABASE_URL`: Supabase project URL.
- `SUPABASE_PUBLISHABLE_KEY`: Supabase publishable key.
- `SUPABASE_REDIRECT_URL`: optional redirect URL allowlisted in Supabase Auth for password recovery.
- `FLUTTERWAVE_PUBLIC_KEY`: public Flutterwave key.

The backend host also needs the server-only variables listed above. Android sessions use Supabase access and refresh tokens; the Kavora API validates the access token with Supabase Auth before serving protected data.
