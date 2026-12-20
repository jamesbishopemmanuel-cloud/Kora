-- Kavora coupon RLS repair.
-- Works whether coupons.creator_id is TEXT or UUID.
-- Users can manage only coupons whose creator_id matches their Supabase Auth UUID.

ALTER TABLE public.coupons ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Creators can read own coupons" ON public.coupons;
DROP POLICY IF EXISTS "Creators can create own coupons" ON public.coupons;
DROP POLICY IF EXISTS "Creators can update own coupons" ON public.coupons;
DROP POLICY IF EXISTS "Creators can delete own coupons" ON public.coupons;

CREATE POLICY "Creators can read own coupons"
ON public.coupons
FOR SELECT
TO authenticated
USING (creator_id::text = (SELECT auth.uid())::text);

CREATE POLICY "Creators can create own coupons"
ON public.coupons
FOR INSERT
TO authenticated
WITH CHECK (creator_id::text = (SELECT auth.uid())::text);

CREATE POLICY "Creators can update own coupons"
ON public.coupons
FOR UPDATE
TO authenticated
USING (creator_id::text = (SELECT auth.uid())::text)
WITH CHECK (creator_id::text = (SELECT auth.uid())::text);

CREATE POLICY "Creators can delete own coupons"
ON public.coupons
FOR DELETE
TO authenticated
USING (creator_id::text = (SELECT auth.uid())::text);

GRANT SELECT, INSERT, UPDATE, DELETE ON public.coupons TO authenticated;
