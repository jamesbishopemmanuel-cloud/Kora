-- Fix legacy Supabase products tables that were created before asset_path was added.
-- Safe to run repeatedly.
ALTER TABLE public.products
  ADD COLUMN IF NOT EXISTS asset_path text;

-- Keep the product file-name field aligned with the current app model.
ALTER TABLE public.products
  ADD COLUMN IF NOT EXISTS asset_file_name text;

-- Refresh PostgREST's schema cache so the Android app can insert asset_path immediately.
NOTIFY pgrst, 'reload schema';
