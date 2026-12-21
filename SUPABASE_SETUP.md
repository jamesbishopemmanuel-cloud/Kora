# Supabase setup for Kora

## 1. Configure Auth

In Supabase Dashboard → Authentication → Providers, enable Email. Set the email-confirmation behavior you want. If confirmation is enabled, new users receive an email and must confirm before password sign-in works.

If using password recovery, add the exact value of `SUPABASE_REDIRECT_URL` to Authentication → URL Configuration → Redirect URLs.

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

Public buckets allow public object URLs for avatars and product covers. The `digital-assets` bucket stays private. Paid downloads must be delivered only after the server verifies the order.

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
