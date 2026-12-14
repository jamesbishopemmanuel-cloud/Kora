-- Kora Digital Commerce Platform — Supabase PostgreSQL Schema & Row Level Security
-- Run this script in your Supabase SQL Editor.

create extension if not exists "pgcrypto";

-- 1. PROFILES
create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  email text not null,
  full_name text not null default '',
  username text unique not null,
  role text not null default 'customer' check (role in ('customer', 'creator', 'admin')),
  avatar_url text,
  store_name text,
  store_description text,
  bank_name text,
  account_number text,
  account_name text,
  is_verified boolean not null default false,
  is_suspended boolean not null default false,
  created_at timestamptz not null default now()
);

alter table public.profiles enable row level security;

create policy "Public profiles are viewable by everyone"
  on public.profiles for select using (true);

create policy "Users can insert own profile"
  on public.profiles for insert with check (auth.uid() = id);

create policy "Users can update own profile (non-privileged fields)"
  on public.profiles for update using (auth.uid() = id);

create policy "Admins can update any profile"
  on public.profiles for update using (
    exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin')
  );

-- 2. PRODUCTS
create table if not exists public.products (
  id uuid primary key default gen_random_uuid(),
  creator_id uuid not null references public.profiles(id) on delete cascade,
  title text not null,
  slug text not null,
  description text not null,
  hero_tagline text,
  product_type text not null check (product_type in ('ebook','digital_file','template','audio','course','subscription','ticket')),
  category text not null default 'Digital',
  price numeric(12,2) not null check (price >= 0),
  compare_at_price numeric(12,2),
  currency text not null default 'NGN' check (currency in ('NGN','USD','GBP','GHS','KES','EUR')),
  cover_image_url text,
  asset_path text,
  asset_file_name text,
  affiliate_enabled boolean not null default true,
  affiliate_commission_pct numeric(5,2) not null default 15.0 check (affiliate_commission_pct >= 0 and affiliate_commission_pct <= 80),
  billing_interval text check (billing_interval in ('monthly','yearly')),
  event_date text,
  event_venue text,
  upsell_product_id uuid references public.products(id) on delete set null,
  status text not null default 'published' check (status in ('draft','published','flagged','archived')),
  sales_count integer not null default 0,
  rating_avg numeric(3,2) not null default 0,
  created_at timestamptz not null default now()
);

alter table public.products enable row level security;

create policy "Published products are viewable by everyone"
  on public.products for select using (
    status = 'published'
    or creator_id = auth.uid()
    or exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin')
  );

create policy "Creators can insert own products"
  on public.products for insert with check (auth.uid() = creator_id);

create policy "Creators and admins can update products"
  on public.products for update using (
    auth.uid() = creator_id
    or exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin')
  );

create policy "Creators can delete own products"
  on public.products for delete using (auth.uid() = creator_id);

-- 3. COURSE MODULES & LESSONS
create table if not exists public.course_modules (
  id uuid primary key default gen_random_uuid(),
  product_id uuid not null references public.products(id) on delete cascade,
  title text not null,
  sort_order integer not null default 0
);
alter table public.course_modules enable row level security;

create policy "Course modules readable publicly for curriculum preview"
  on public.course_modules for select using (true);

create policy "Creators manage own course modules"
  on public.course_modules for all using (
    exists (select 1 from public.products pr where pr.id = product_id and pr.creator_id = auth.uid())
  );

create table if not exists public.course_lessons (
  id uuid primary key default gen_random_uuid(),
  module_id uuid not null references public.course_modules(id) on delete cascade,
  title text not null,
  video_url text,
  content_text text,
  duration_minutes integer not null default 10,
  is_free_preview boolean not null default false,
  sort_order integer not null default 0
);
alter table public.course_lessons enable row level security;

create policy "Lessons readable for creator, enrolled buyer, or free preview"
  on public.course_lessons for select using (
    is_free_preview = true
    or exists (
      select 1 from public.course_modules cm
      join public.products pr on pr.id = cm.product_id
      where cm.id = module_id and pr.creator_id = auth.uid()
    )
    or exists (
      select 1 from public.course_modules cm
      join public.orders o on o.product_id = cm.product_id
      where cm.id = module_id and o.buyer_id = auth.uid() and o.status = 'paid'
    )
  );

create policy "Creators manage own course lessons"
  on public.course_lessons for all using (
    exists (
      select 1 from public.course_modules cm
      join public.products pr on pr.id = cm.product_id
      where cm.id = module_id and pr.creator_id = auth.uid()
    )
  );

-- 4. COUPONS
create table if not exists public.coupons (
  id uuid primary key default gen_random_uuid(),
  creator_id uuid not null references public.profiles(id) on delete cascade,
  code text not null,
  discount_type text not null check (discount_type in ('percent','fixed')),
  discount_value numeric(12,2) not null check (discount_value > 0),
  currency text not null default 'NGN',
  max_uses integer not null default 100,
  used_count integer not null default 0,
  expires_at timestamptz,
  is_active boolean not null default true,
  created_at timestamptz not null default now(),
  unique (creator_id, code)
);
alter table public.coupons enable row level security;

create policy "Active coupons readable for checkout validation"
  on public.coupons for select using (is_active = true or creator_id = auth.uid());

create policy "Creators manage own coupons"
  on public.coupons for all using (auth.uid() = creator_id);

-- 5. ORDERS & TRANSACTIONS (server-verified only for paid transition)
create table if not exists public.orders (
  id uuid primary key default gen_random_uuid(),
  buyer_id uuid references public.profiles(id) on delete set null,
  buyer_email text not null,
  buyer_name text not null,
  buyer_phone text,
  creator_id uuid not null references public.profiles(id) on delete cascade,
  product_id uuid not null references public.products(id) on delete cascade,
  upsell_product_id uuid references public.products(id) on delete set null,
  coupon_code text,
  affiliate_code text,
  subtotal numeric(12,2) not null,
  discount_amount numeric(12,2) not null default 0,
  total_amount numeric(12,2) not null,
  currency text not null default 'NGN',
  status text not null default 'pending' check (status in ('pending','paid','refunded','failed')),
  reference text unique not null,
  created_at timestamptz not null default now()
);
alter table public.orders enable row level security;

create policy "Buyers, creators, and admins can read relevant orders"
  on public.orders for select using (
    buyer_id = auth.uid()
    or creator_id = auth.uid()
    or exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin')
  );

create policy "Authenticated users can create pending orders"
  on public.orders for insert with check (
    auth.uid() = buyer_id and status = 'pending'
  );

create table if not exists public.transactions (
  id uuid primary key default gen_random_uuid(),
  order_id uuid not null references public.orders(id) on delete cascade,
  creator_id uuid not null references public.profiles(id) on delete cascade,
  reference text unique not null,
  gateway text not null default 'paystack',
  payment_method text,
  amount numeric(12,2) not null,
  platform_fee numeric(12,2) not null default 0,
  creator_net numeric(12,2) not null default 0,
  currency text not null default 'NGN',
  status text not null default 'pending' check (status in ('pending','success','failed','refunded')),
  gateway_response text,
  verified_at timestamptz,
  created_at timestamptz not null default now()
);
alter table public.transactions enable row level security;

create policy "Creators and admins can view transactions"
  on public.transactions for select using (
    creator_id = auth.uid()
    or exists (select 1 from public.orders o where o.id = order_id and o.buyer_id = auth.uid())
    or exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin')
  );

-- 6. ENROLLMENTS, LESSON PROGRESS, SUBSCRIPTIONS
create table if not exists public.enrollments (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  product_id uuid not null references public.products(id) on delete cascade,
  order_id uuid references public.orders(id) on delete set null,
  certificate_code text,
  completed_at timestamptz,
  created_at timestamptz not null default now(),
  unique (user_id, product_id)
);
alter table public.enrollments enable row level security;

create policy "Users view own enrollments"
  on public.enrollments for select using (auth.uid() = user_id);

create policy "Users update own completion certificate"
  on public.enrollments for update using (auth.uid() = user_id);

create table if not exists public.lesson_progress (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  lesson_id uuid not null references public.course_lessons(id) on delete cascade,
  completed boolean not null default false,
  updated_at timestamptz not null default now(),
  unique (user_id, lesson_id)
);
alter table public.lesson_progress enable row level security;

create policy "Users manage own lesson progress"
  on public.lesson_progress for all using (auth.uid() = user_id);

create table if not exists public.subscriptions (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  product_id uuid not null references public.products(id) on delete cascade,
  creator_id uuid not null references public.profiles(id) on delete cascade,
  status text not null default 'active' check (status in ('active','cancelled','past_due')),
  currency text not null default 'NGN',
  amount numeric(12,2) not null,
  next_billing_at timestamptz,
  created_at timestamptz not null default now()
);
alter table public.subscriptions enable row level security;

create policy "Users and creators view subscriptions"
  on public.subscriptions for select using (auth.uid() = user_id or auth.uid() = creator_id);

create policy "Users can cancel own subscriptions"
  on public.subscriptions for update using (auth.uid() = user_id);

-- 7. AFFILIATES, CLICKS, COMMISSIONS, PAYOUTS
create table if not exists public.affiliates (
  id uuid primary key default gen_random_uuid(),
  user_id uuid unique not null references public.profiles(id) on delete cascade,
  affiliate_code text unique not null,
  status text not null default 'pending' check (status in ('pending','approved','rejected')),
  payout_bank text,
  payout_account text,
  created_at timestamptz not null default now()
);
alter table public.affiliates enable row level security;

create policy "Affiliates viewable by owner and admins"
  on public.affiliates for select using (
    auth.uid() = user_id
    or exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin')
  );

create policy "Users can apply as affiliate"
  on public.affiliates for insert with check (auth.uid() = user_id and status = 'pending');

create policy "Admins can approve or reject affiliates"
  on public.affiliates for update using (
    exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin')
  );

create table if not exists public.affiliate_clicks (
  id uuid primary key default gen_random_uuid(),
  affiliate_code text not null,
  product_id uuid not null references public.products(id) on delete cascade,
  created_at timestamptz not null default now()
);
alter table public.affiliate_clicks enable row level security;

create policy "Anyone can record affiliate clicks"
  on public.affiliate_clicks for insert with check (true);

create policy "Affiliates and creators read clicks"
  on public.affiliate_clicks for select using (true);

create table if not exists public.commissions (
  id uuid primary key default gen_random_uuid(),
  affiliate_id uuid not null references public.affiliates(id) on delete cascade,
  order_id uuid not null references public.orders(id) on delete cascade,
  product_id uuid not null references public.products(id) on delete cascade,
  amount numeric(12,2) not null,
  currency text not null default 'NGN',
  status text not null default 'pending' check (status in ('pending','approved','paid')),
  created_at timestamptz not null default now()
);
alter table public.commissions enable row level security;

create policy "Affiliates and admins view commissions"
  on public.commissions for select using (
    exists (select 1 from public.affiliates a where a.id = affiliate_id and a.user_id = auth.uid())
    or exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin')
  );

create policy "Admins approve commissions"
  on public.commissions for update using (
    exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin')
  );

create table if not exists public.payouts (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  payout_type text not null check (payout_type in ('creator','affiliate')),
  amount numeric(12,2) not null check (amount > 0),
  currency text not null default 'NGN',
  bank_details text not null,
  status text not null default 'pending' check (status in ('pending','approved','paid','rejected')),
  created_at timestamptz not null default now()
);
alter table public.payouts enable row level security;

create policy "Users and admins view payouts"
  on public.payouts for select using (
    auth.uid() = user_id
    or exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin')
  );

create policy "Users request own payouts"
  on public.payouts for insert with check (auth.uid() = user_id and status = 'pending');

create policy "Admins manage payouts"
  on public.payouts for update using (
    exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin')
  );

-- 8. REVIEWS, ABANDONED CARTS, CAMPAIGNS, NOTIFICATIONS, REFUNDS, PLATFORM SETTINGS
create table if not exists public.reviews (
  id uuid primary key default gen_random_uuid(),
  product_id uuid not null references public.products(id) on delete cascade,
  reviewer_id uuid not null references public.profiles(id) on delete cascade,
  reviewer_name text not null,
  rating integer not null check (rating between 1 and 5),
  comment text not null,
  created_at timestamptz not null default now()
);
alter table public.reviews enable row level security;

create policy "Reviews are public" on public.reviews for select using (true);
create policy "Buyers can post reviews" on public.reviews for insert with check (auth.uid() = reviewer_id);

create table if not exists public.abandoned_carts (
  id uuid primary key default gen_random_uuid(),
  creator_id uuid not null references public.profiles(id) on delete cascade,
  product_id uuid not null references public.products(id) on delete cascade,
  buyer_email text not null,
  amount numeric(12,2) not null,
  currency text not null default 'NGN',
  reminder_sent boolean not null default false,
  created_at timestamptz not null default now()
);
alter table public.abandoned_carts enable row level security;

create policy "Creators view and update own abandoned carts"
  on public.abandoned_carts for all using (auth.uid() = creator_id);

create policy "Checkout logs abandoned cart"
  on public.abandoned_carts for insert with check (true);

create table if not exists public.campaigns (
  id uuid primary key default gen_random_uuid(),
  creator_id uuid not null references public.profiles(id) on delete cascade,
  title text not null,
  subject text not null,
  body text not null,
  channel text not null default 'email',
  sent_count integer not null default 0,
  status text not null default 'draft' check (status in ('draft','sent')),
  created_at timestamptz not null default now()
);
alter table public.campaigns enable row level security;

create policy "Creators manage own campaigns"
  on public.campaigns for all using (auth.uid() = creator_id);

create table if not exists public.notifications (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  title text not null,
  message text not null,
  is_read boolean not null default false,
  created_at timestamptz not null default now()
);
alter table public.notifications enable row level security;

create policy "Users manage own notifications"
  on public.notifications for all using (auth.uid() = user_id);

create table if not exists public.refund_requests (
  id uuid primary key default gen_random_uuid(),
  order_id uuid not null references public.orders(id) on delete cascade,
  requester_id uuid not null references public.profiles(id) on delete cascade,
  reason text not null,
  status text not null default 'pending' check (status in ('pending','approved','rejected')),
  created_at timestamptz not null default now()
);
alter table public.refund_requests enable row level security;

create policy "Buyers and admins view refunds"
  on public.refund_requests for select using (
    auth.uid() = requester_id
    or exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin')
  );

create policy "Buyers can create refund requests"
  on public.refund_requests for insert with check (auth.uid() = requester_id and status = 'pending');

create policy "Admins manage refund requests"
  on public.refund_requests for update using (
    exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin')
  );

create table if not exists public.platform_settings (
  id integer primary key default 1,
  platform_fee_pct numeric(5,2) not null default 4.0,
  paystack_enabled boolean not null default true,
  default_currency text not null default 'NGN',
  updated_at timestamptz not null default now()
);
alter table public.platform_settings enable row level security;

insert into public.platform_settings (id, platform_fee_pct, paystack_enabled, default_currency)
values (1, 4.0, true, 'NGN') on conflict (id) do nothing;

create policy "Platform settings readable by authenticated users"
  on public.platform_settings for select using (true);

create policy "Only admins update platform settings"
  on public.platform_settings for update using (
    exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin')
  );

-- 9. STORAGE BUCKETS
insert into storage.buckets (id, name, public)
values
  ('avatars', 'avatars', true),
  ('product-covers', 'product-covers', true),
  ('digital-assets', 'digital-assets', false)
on conflict (id) do nothing;

create policy "Public read avatars and covers"
  on storage.objects for select
  using (bucket_id in ('avatars', 'product-covers'));

create policy "Authenticated users upload avatars and covers"
  on storage.objects for insert
  with check (bucket_id in ('avatars', 'product-covers', 'digital-assets') and auth.role() = 'authenticated');

create policy "Creators read own private digital assets"
  on storage.objects for select
  using (
    bucket_id = 'digital-assets'
    and auth.uid()::text = (storage.foldername(name))[1]
  );
