# Supabase setup for Kavora

## 1. Configure Auth

In Supabase Dashboard → Authentication → Providers, enable Email. Set the email-confirmation behavior you want. If confirmation is enabled, new users receive an email and must confirm before password sign-in works.

If using password recovery, add the exact value of `SUPABASE_REDIRECT_URL` to Authentication → URL Configuration → Redirect URLs. The Android build workflow passes this value to the app.

## 2. Create Kavora Storage buckets and policies

Run this SQL in Supabase SQL Editor. It creates public avatar and cover buckets and a private digital-assets bucket. Each authenticated user can upload, update, and delete only objects inside a folder named with their own Supabase Auth user ID.

```sql
insert into storage.buckets (id, name, public)
values
  ('avatars', 'avatars', true),
  ('product-covers', 'product-covers', true),
  ('digital-assets', 'digital-assets', false)
on conflict (id) do update
set public = excluded.public;

drop policy if exists "Kora users upload to own folders" on storage.objects;
create policy "Kora users upload to own folders"
on storage.objects for insert to authenticated
with check (
  bucket_id in ('avatars', 'product-covers', 'digital-assets')
  and (storage.foldername(name))[1] = (select auth.uid())::text
);

drop policy if exists "Kora users update own files" on storage.objects;
create policy "Kora users update own files"
on storage.objects for update to authenticated
using (
  bucket_id in ('avatars', 'product-covers', 'digital-assets')
  and (storage.foldername(name))[1] = (select auth.uid())::text
)
with check (
  bucket_id in ('avatars', 'product-covers', 'digital-assets')
  and (storage.foldername(name))[1] = (select auth.uid())::text
);

drop policy if exists "Kora users delete own files" on storage.objects;
create policy "Kora users delete own files"
on storage.objects for delete to authenticated
using (
  bucket_id in ('avatars', 'product-covers', 'digital-assets')
  and (storage.foldername(name))[1] = (select auth.uid())::text
);

drop policy if exists "Kora users read own private assets" on storage.objects;
create policy "Kora users read own private assets"
on storage.objects for select to authenticated
using (
  bucket_id = 'digital-assets'
  and (storage.foldername(name))[1] = (select auth.uid())::text
);
```

Public buckets allow public object URLs for avatars and product covers. The `digital-assets` bucket stays private. Kavora's backend checks that an order is paid before generating a signed URL that expires after ten minutes.

## 3. Configure the database

Run `postgres/schema.sql` in the Supabase SQL Editor. The Kavora Node API uses the Supabase PostgreSQL connection string through its private `DATABASE_URL` environment variable.

## 4. Android GitHub Actions secrets

Add these repository secrets. `SUPABASE_URL` is required, plus at least one of `SUPABASE_PUBLISHABLE_KEY` or `SUPABASE_ANON_KEY`. `KORA_API_URL` is optional:

- `SUPABASE_URL` — Project URL, for example `https://project-ref.supabase.co`.
- `SUPABASE_PUBLISHABLE_KEY` — Current publishable key from the Supabase API keys page (recommended).
- `SUPABASE_ANON_KEY` — Legacy anon/public key. The app accepts this when the publishable key is not set; you may set both, and the publishable key takes priority.
- `SUPABASE_REDIRECT_URL` — Optional password recovery redirect URL.
- `KORA_API_URL` — Optional override for the API base URL. Leave it unset to use `SUPABASE_URL` automatically for Supabase REST and Edge Function requests.
- `FLUTTERWAVE_PUBLIC_KEY` — Public Flutterwave key.

The Android app sends the selected public Supabase key in the `apikey` header. It prefers `SUPABASE_PUBLISHABLE_KEY` and falls back to `SUPABASE_ANON_KEY`; neither key replaces the private server-side service-role key.

The app calls the Kavora Node API for marketplace records, checkout, payment verification, and protected downloads. If `KORA_API_URL` is empty, Kavora now automatically uses `SUPABASE_URL` instead of the invalid placeholder host `unconfigured.kora.invalid`. This removes the need for a separate API URL for Supabase REST and Edge Function endpoints. Payment and secure-download features still require their corresponding Supabase Edge Functions or a separately deployed trusted backend.

## 5. Kavora API host environment

Deploy the `backend` directory as a Node.js 20+ service. Set the service start command to `npm start` and health-check path to `/health`.

Set these variables on the backend host, not in the Android app:

- `DATABASE_URL` — Supabase PostgreSQL connection string.
- `PGSSL=true` — Enable TLS if required by the selected connection string.
- `SUPABASE_URL`
- `SUPABASE_PUBLISHABLE_KEY`
- `SUPABASE_SERVICE_ROLE_KEY` — Server-only key. Never add it to Android build secrets or the APK.
- `FLUTTERWAVE_SECRET_KEY` — Server-only Flutterwave secret.

If you deploy a separate Kavora Node API for custom server routes, set its HTTPS address as the optional `KORA_API_URL` override. Otherwise, leave it unset and use Supabase as the API base.

Never put `DATABASE_URL`, `SUPABASE_SERVICE_ROLE_KEY`, or `FLUTTERWAVE_SECRET_KEY` in the Android app, BuildConfig, or GitHub Android build secrets.
