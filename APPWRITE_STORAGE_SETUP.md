# Kora Appwrite Storage setup

Kora now uses Appwrite Storage for new avatar, product-cover, and digital-asset uploads. Supabase remains the marketplace database and Edge Function host.

## 1. Create three Appwrite Storage buckets

In the Appwrite Console, open **Storage** and create these buckets with these exact IDs:

| Bucket ID | Purpose |
| --- | --- |
| `avatars` | Profile pictures |
| `product-covers` | Product cover images |
| `digital-assets` | Private files attached to products |

For each bucket:
- Enable **File Security**.
- Under bucket permissions, allow the **Users** role to **Create** files.
- Do not grant public bucket-level Read access.
- Set an appropriate maximum file size and allowed file extensions for that bucket.

Kora assigns file-level permissions during upload:
- Avatar and product-cover files: public Read, so storefront images can display without a login.
- Digital assets: Read for the uploading creator only. Downloads are issued by the backend after it verifies a paid order.

## 2. Configure the Supabase Edge Function secrets

The Android APK does not contain an Appwrite API key. The private download function needs a server-side key to create short-lived Appwrite file tokens.

In the Supabase project, open **Edge Functions → Secrets** and add:

- `APPWRITE_ENDPOINT` = your Appwrite endpoint, e.g. `https://fra.cloud.appwrite.io/v1`
- `APPWRITE_PROJECT_ID` = your Appwrite project ID
- `APPWRITE_API_KEY` = your Appwrite server API key

Give that Appwrite key only the `tokens.write` scope needed by the download function. Do not place this key in Android source, Gradle BuildConfig, or the app's `.env`.

Keep the existing Supabase Edge Function secrets:
- `SUPABASE_URL`
- `SUPABASE_SERVICE_ROLE_KEY`

## 3. Deploy the updated download function

Deploy the repository function at:

`supabase/functions/get-download-url/index.ts`

The function validates the signed-in Appwrite session, checks the Supabase order is paid (or the requester is the product creator), and creates a permanent Appwrite file token with no expiry. The returned URL is a bearer link: anyone who receives it can download the file. Keep it private and revoke the token in Appwrite if access must be stopped.

## 4. Rebuild the Android app

The GitHub Actions workflow builds the Android app using the Appwrite endpoint and project ID. The Appwrite API key is not passed to Gradle and is not packaged in the APK.

## Important migration note

New uploads use Appwrite. Existing files already stored in Supabase Storage are not copied automatically. Products with old Supabase asset paths must be re-uploaded to Kora after the Appwrite buckets and download function are configured.
