# Supabase and Flutterwave setup for Kora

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

Add these four values under Repository → Settings → Secrets and variables → Actions → New repository secret:

- `KORA_API_URL` — The HTTPS base URL of your deployed Kora Express backend (for example, your backend hosting service URL). Do not enter the Supabase project URL here.
- `SUPABASE_URL` — Your Supabase project URL, for example `https://project-ref.supabase.co`.
- `SUPABASE_PUBLISHABLE_KEY` — Your Supabase publishable key, beginning with `sb_publishable_`.
- `FLUTTERWAVE_PUBLIC_KEY` — Your Flutterwave public key, beginning with `FLWPUBK-`.

The Android APK workflow validates these values and stops with a clear error if one is missing or invalid. The app uses `KORA_API_URL` for Kora backend routes such as payment initialization and verification; it must point to the deployed Kora backend, not Supabase. The Android Gradle configuration already reads `FLUTTERWAVE_PUBLIC_KEY` from the generated `.env` file into `BuildConfig.FLUTTERWAVE_PUBLIC_KEY`. The website workflow exposes the same public key as `window.KAVORA_SUPABASE_CONFIG.flutterwavePublicKey` in its generated `config.js`.

A publishable/public key is intended for client-side configuration. Never put the Flutterwave secret key, Supabase secret/service-role key, or database password in the Android app, website config, or client-side GitHub build output.

## 5. Flutterwave secret in Supabase (required)

Kora routes Flutterwave payment initialization and verification through the Supabase Edge Function `flutterwave-payments`. The Flutterwave secret key is read only by that function and is not stored in the Android app, website, or backend host.

In Supabase Dashboard → Edge Functions → Secrets, add:

- Name: `FLUTTERWAVE_SECRET_KEY`
- Value: Your Flutterwave secret key. Live keys begin with `FLWSECK-`; test keys begin with `FLWSECK_TEST-`.

Do not add this secret to GitHub Actions, the repository, Android `.env`, or the public website. The function's status endpoint reports only whether a valid-looking secret is configured; it never returns the secret value.

Both Android APK and GitHub Pages workflows call the function's status endpoint and fail if the function is unavailable or Supabase cannot read a supported `FLWSECK-` key. The workflows do not receive the secret itself.

The backend continues to authenticate each customer with their Supabase session and delegates the Flutterwave API request to the Edge Function. Keep the Supabase URL/publishable key and Flutterwave public key in GitHub Actions secrets as described above.
