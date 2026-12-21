# Supabase setup for Kora

## 1. Configure Auth

In Supabase Dashboard → Authentication → Providers, enable Email. Set the email-confirmation behavior you want. If confirmation is enabled, new users receive an email and must confirm before password sign-in works.

If using password recovery, add the exact redirect URL configured in the app to Authentication → URL Configuration → Redirect URLs.

## 2. Create Kora Storage buckets and policies

Run the Storage bucket and policy SQL already provided in this document's Storage setup section or your project migration. Keep the digital-assets bucket private. Public-read access should be limited to non-sensitive avatars and product covers.

## 3. Configure the database

Run `postgres/schema.sql` in the Supabase SQL Editor. Keep database credentials server-side; never embed a PostgreSQL connection string in the Android app or website.

## 4. GitHub Actions secrets for Android and GitHub Pages

The Android APK build and GitHub Pages website deployment now require only these two public Supabase configuration values:

- `SUPABASE_URL` — Your Supabase project URL, for example `https://project-ref.supabase.co`.
- `SUPABASE_PUBLISHABLE_KEY` — Your Supabase publishable key, beginning with `sb_publishable_`.

The workflows stop with a clear error if either value is missing or invalid. The old legacy anon-key fallback is not used by these workflows.

Do not add a Flutterwave Client ID, Flutterwave secret key, Supabase service-role/secret key, or database password to the Android or Pages secrets. Kora's payment flow creates hosted Flutterwave checkout sessions through its trusted server-side payment function. That function needs the Flutterwave secret configured as a server-side secret; it must never be placed in the APK or public website configuration.

## 5. Server-side payment and download configuration

For the Supabase Edge Function `kavora-payments`, configure these values in Supabase Edge Function Secrets:

- `SUPABASE_URL`
- `SUPABASE_PUBLISHABLE_KEYS` (or the supported legacy server-side auth key configuration)
- `SUPABASE_SECRET_KEYS` (or the supported legacy `SUPABASE_SERVICE_ROLE_KEY`)
- `FLUTTERWAVE_SECRET_KEY`

If using the separate Node.js backend, configure its database connection, Supabase server-side credentials, and Flutterwave secret on that backend host only. Never put those server credentials in GitHub Android build secrets or client-side app configuration.
