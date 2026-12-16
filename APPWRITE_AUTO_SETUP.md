# Kora Appwrite schema provisioning

The Android build runs an idempotent Appwrite provisioner using the server-side API key. It checks for the configured TablesDB database, creates it if missing, creates missing Kora tables and columns from the checked-in schema, and creates the required Storage buckets. Existing tables, columns, buckets, and rows are preserved.

## GitHub Actions secrets

Configure these repository secrets:

- `APPWRITE_ENDPOINT`: `https://fra.cloud.appwrite.io/v1`
- `APPWRITE_PROJECT_ID`: your Appwrite project ID
- `APPWRITE_DATABASE_ID`: the ID of the existing Appwrite TablesDB database
- `APPWRITE_API_KEY`: a server API key with the read/write scopes required for databases, tables, columns, and Storage buckets

The provisioner runs in GitHub Actions before Gradle. The API key is only exposed to the provisioning step. It is not written to `.env`, Gradle BuildConfig, source code, or the APK.

## Automatic behavior

The script reads `supabase/schema.sql` as the current Kora schema definition, checks TablesDB for the configured database, then creates missing tables and columns. It also checks and creates the `avatars`, `product-covers`, and `digital-assets` buckets. It does not delete tables, columns, buckets, or rows. Schema constraints and SQL foreign-key behavior are not automatically converted to Appwrite permissions or relationship columns; review Appwrite permissions before enabling production access.

The provisioning step is skipped for pull requests because GitHub does not expose repository secrets to untrusted fork pull requests.

## Important migration note

Provisioning creates the Appwrite schema; it does not itself migrate application data access. The current marketplace repository still contains Supabase REST calls and Supabase Edge Function references. Those must be migrated to Appwrite TablesDB/Functions before Supabase can be removed safely.


## What cannot be auto-created by this project provisioner

Appwrite project creation, API-key creation/rotation, account email settings, OAuth provider setup, custom domains, and billing/plan changes are project-owner or Console-level tasks and are not created by this script. The provisioner also cannot infer arbitrary new app features that are not declared in Kora's checked-in schema/configuration. Add those definitions to the repository first, and the next provisioning run can create the supported resources.
