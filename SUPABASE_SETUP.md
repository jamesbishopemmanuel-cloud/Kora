# Supabase setup for Kora

## 1. Configure Auth

In Supabase Dashboard → Authentication → Providers, enable Email. Set the email-confirmation behavior you want. If confirmation is enabled, new users receive an email and must confirm before password sign-in works.

If using password recovery, add the exact value of `SUPABASE_REDIRECT_URL` to Authentication → URL Configuration → Redirect URLs. The Android build workflow passes this value to the app.

## 2. Create Kora Storage buckets and policies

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

Public buckets allow public object URLs for avatars and product covers. The `digital-assets` bucket stays private. Kora's backend checks that an order is paid before generating a signed URL that expires after ten minutes.

## 3. Configure the database

Run `postgres/schema.sql` in the Supabase SQL Editor. Kora's Node API uses the Supabase PostgreSQL connection string through its private `DATABASE_URL` environment variable.

## 4. Android GitHub Actions secrets

Add:

- `SUPABASE_URL` — Project URL, for example `https://project-ref.supabase.co`.
- `SUPABASE_PUBLISHABLE_KEY` — Publishable key from the Supabase API keys page.
- `SUPABASE_REDIRECT_URL` — Optional password recovery redirect URL, allowlisted in Supabase Auth.
- `KORA_API_URL` — HTTPS URL of the deployed Kora API.
- `FLUTTERWAVE_PUBLIC_KEY` — Public Flutterwave key.

## 5. Kora API host environment

Set these on the server hosting Kora's Node API, not in the Android app:

- `DATABASE_URL` — Supabase PostgreSQL connection string.
- `PGSSL=true` — Enable TLS for the database connection if required by the selected Supabase connection string.
- `SUPABASE_URL`
- `SUPABASE_PUBLISHABLE_KEY`
- `SUPABASE_SERVICE_ROLE_KEY` — Server-only key. Never add it to GitHub Android build secrets or the APK.
- `FLUTTERWAVE_SECRET_KEY` — Server-only Flutterwave secret.

After configuring both the Android build secrets and the API host variables, trigger the Android APK workflow.
