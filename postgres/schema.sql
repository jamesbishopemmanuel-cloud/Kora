-- Kora Digital Commerce Platform — PostgreSQL schema for Supabase Auth identities
-- Run once in the PostgreSQL database SQL editor.

create extension if not exists "pgcrypto";

-- 1. PROFILES (id is the Supabase Auth user UUID stored as text)
create table if not exists public.profiles (
  id text primary key,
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

-- 2. PRODUCTS
create table if not exists public.products (
  id text primary key default gen_random_uuid()::text,
  creator_id text not null references public.profiles(id) on delete cascade,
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
  upsell_product_id text references public.products(id) on delete set null,
  status text not null default 'published' check (status in ('draft','published','flagged','archived')),
  sales_count integer not null default 0,
  rating_avg numeric(3,2) not null default 0,
  created_at timestamptz not null default now()
);

-- Upgrade existing installations too: CREATE TABLE IF NOT EXISTS does not add new columns.
ALTER TABLE public.products
  ADD COLUMN IF NOT EXISTS asset_path text;
ALTER TABLE public.products
  ADD COLUMN IF NOT EXISTS asset_file_name text;

-- 3. COURSE MODULES & LESSONS
create table if not exists public.course_modules (
  id text primary key default gen_random_uuid()::text,
  product_id text not null references public.products(id) on delete cascade,
  title text not null,
  sort_order integer not null default 0
);

create table if not exists public.course_lessons (
  id text primary key default gen_random_uuid()::text,
  module_id text not null references public.course_modules(id) on delete cascade,
  title text not null,
  video_url text,
  content_text text,
  duration_minutes integer not null default 10,
  is_free_preview boolean not null default false,
  sort_order integer not null default 0
);

-- 4. COUPONS
create table if not exists public.coupons (
  id text primary key default gen_random_uuid()::text,
  creator_id text not null references public.profiles(id) on delete cascade,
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

-- 5. ORDERS & TRANSACTIONS (server-verified only for paid transition)
create table if not exists public.orders (
  id text primary key default gen_random_uuid()::text,
  buyer_id text references public.profiles(id) on delete set null,
  buyer_email text not null,
  buyer_name text not null,
  buyer_phone text,
  creator_id text not null references public.profiles(id) on delete cascade,
  product_id text not null references public.products(id) on delete cascade,
  upsell_product_id text references public.products(id) on delete set null,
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

create table if not exists public.transactions (
  id text primary key default gen_random_uuid()::text,
  order_id text not null references public.orders(id) on delete cascade,
  creator_id text not null references public.profiles(id) on delete cascade,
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

-- 6. ENROLLMENTS, LESSON PROGRESS, SUBSCRIPTIONS
create table if not exists public.enrollments (
  id text primary key default gen_random_uuid()::text,
  user_id text not null references public.profiles(id) on delete cascade,
  product_id text not null references public.products(id) on delete cascade,
  order_id text references public.orders(id) on delete set null,
  certificate_code text,
  completed_at timestamptz,
  created_at timestamptz not null default now(),
  unique (user_id, product_id)
);

create table if not exists public.lesson_progress (
  id text primary key default gen_random_uuid()::text,
  user_id text not null references public.profiles(id) on delete cascade,
  lesson_id text not null references public.course_lessons(id) on delete cascade,
  completed boolean not null default false,
  updated_at timestamptz not null default now(),
  unique (user_id, lesson_id)
);

create table if not exists public.subscriptions (
  id text primary key default gen_random_uuid()::text,
  user_id text not null references public.profiles(id) on delete cascade,
  product_id text not null references public.products(id) on delete cascade,
  creator_id text not null references public.profiles(id) on delete cascade,
  status text not null default 'active' check (status in ('active','cancelled','past_due')),
  currency text not null default 'NGN',
  amount numeric(12,2) not null,
  next_billing_at timestamptz,
  created_at timestamptz not null default now()
);

-- 7. AFFILIATES, CLICKS, COMMISSIONS, PAYOUTS
create table if not exists public.affiliates (
  id text primary key default gen_random_uuid()::text,
  user_id text unique not null references public.profiles(id) on delete cascade,
  affiliate_code text unique not null,
  status text not null default 'pending' check (status in ('pending','approved','rejected')),
  payout_bank text,
  payout_account text,
  created_at timestamptz not null default now()
);

create table if not exists public.affiliate_clicks (
  id text primary key default gen_random_uuid()::text,
  affiliate_code text not null,
  product_id text not null references public.products(id) on delete cascade,
  created_at timestamptz not null default now()
);

create table if not exists public.commissions (
  id text primary key default gen_random_uuid()::text,
  affiliate_id text not null references public.affiliates(id) on delete cascade,
  order_id text not null references public.orders(id) on delete cascade,
  product_id text not null references public.products(id) on delete cascade,
  amount numeric(12,2) not null,
  currency text not null default 'NGN',
  status text not null default 'pending' check (status in ('pending','approved','paid')),
  created_at timestamptz not null default now()
);

create table if not exists public.payouts (
  id text primary key default gen_random_uuid()::text,
  user_id text not null references public.profiles(id) on delete cascade,
  payout_type text not null check (payout_type in ('creator','affiliate')),
  amount numeric(12,2) not null check (amount > 0),
  currency text not null default 'NGN',
  bank_details text not null,
  status text not null default 'pending' check (status in ('pending','approved','paid','rejected')),
  created_at timestamptz not null default now()
);

-- 8. REVIEWS, ABANDONED CARTS, CAMPAIGNS, NOTIFICATIONS, REFUNDS, PLATFORM SETTINGS
create table if not exists public.reviews (
  id text primary key default gen_random_uuid()::text,
  product_id text not null references public.products(id) on delete cascade,
  reviewer_id text not null references public.profiles(id) on delete cascade,
  reviewer_name text not null,
  rating integer not null check (rating between 1 and 5),
  comment text not null,
  created_at timestamptz not null default now()
);


create table if not exists public.abandoned_carts (
  id text primary key default gen_random_uuid()::text,
  creator_id text not null references public.profiles(id) on delete cascade,
  product_id text not null references public.products(id) on delete cascade,
  buyer_email text not null,
  amount numeric(12,2) not null,
  currency text not null default 'NGN',
  reminder_sent boolean not null default false,
  created_at timestamptz not null default now()
);

create table if not exists public.campaigns (
  id text primary key default gen_random_uuid()::text,
  creator_id text not null references public.profiles(id) on delete cascade,
  title text not null,
  subject text not null,
  body text not null,
  channel text not null default 'email',
  sent_count integer not null default 0,
  status text not null default 'draft' check (status in ('draft','sent')),
  created_at timestamptz not null default now()
);

create table if not exists public.notifications (
  id text primary key default gen_random_uuid()::text,
  user_id text not null references public.profiles(id) on delete cascade,
  title text not null,
  message text not null,
  is_read boolean not null default false,
  created_at timestamptz not null default now()
);

create table if not exists public.refund_requests (
  id text primary key default gen_random_uuid()::text,
  order_id text not null references public.orders(id) on delete cascade,
  requester_id text not null references public.profiles(id) on delete cascade,
  reason text not null,
  status text not null default 'pending' check (status in ('pending','approved','rejected')),
  created_at timestamptz not null default now()
);

create table if not exists public.platform_settings (
  id integer primary key default 1,
  platform_fee_pct numeric(5,2) not null default 4.0,
  paystack_enabled boolean not null default true,
  default_currency text not null default 'NGN',
  updated_at timestamptz not null default now()
);

insert into public.platform_settings (id, platform_fee_pct, paystack_enabled, default_currency)
values (1, 4.0, true, 'NGN') on conflict (id) do nothing;


-- Query indexes used by the Kora Android marketplace API.
create index if not exists products_creator_idx on public.products(creator_id);
create index if not exists products_status_created_idx on public.products(status, created_at desc);
create index if not exists orders_buyer_created_idx on public.orders(buyer_id, created_at desc);
create index if not exists orders_creator_created_idx on public.orders(creator_id, created_at desc);
create index if not exists transactions_creator_created_idx on public.transactions(creator_id, created_at desc);
create index if not exists notifications_user_created_idx on public.notifications(user_id, created_at desc);
create index if not exists lesson_progress_user_idx on public.lesson_progress(user_id);
