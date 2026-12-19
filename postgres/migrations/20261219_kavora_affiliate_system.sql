-- Kavora affiliate system compatibility migration for the Velo Supabase project.
-- Additive migration: preserves existing Velo rows and unrelated tables.
-- profiles.id is UUID; affiliates.user_id and payouts.user_id remain UUID.
-- Existing orders.id is BIGINT identity and is intentionally not converted.

begin;

alter table public.products
  add column if not exists title text,
  add column if not exists currency text not null default 'NGN',
  add column if not exists creator_id uuid,
  add column if not exists affiliate_enabled boolean not null default true,
  add column if not exists affiliate_commission_pct numeric(5,2) not null default 15.00;

update public.products
set title = coalesce(nullif(title, ''), name),
    creator_id = coalesce(creator_id, seller_id),
    affiliate_commission_pct = greatest(0, least(80, coalesce(commission_percent, 15)))
where title is null or title = '' or creator_id is null
   or affiliate_commission_pct is null or affiliate_commission_pct = 15.00;

alter table public.products
  alter column title set default '',
  alter column title set not null;

alter table public.orders
  add column if not exists buyer_id uuid,
  add column if not exists buyer_email text,
  add column if not exists buyer_name text,
  add column if not exists buyer_phone text,
  add column if not exists creator_id uuid,
  add column if not exists product_id uuid,
  add column if not exists upsell_product_id uuid,
  add column if not exists coupon_code text,
  add column if not exists affiliate_code text,
  add column if not exists subtotal numeric(12,2) not null default 0,
  add column if not exists discount_amount numeric(12,2) not null default 0,
  add column if not exists currency text not null default 'NGN',
  add column if not exists reference text;

create unique index if not exists orders_reference_unique_idx
  on public.orders(reference) where reference is not null;
create index if not exists orders_affiliate_code_idx
  on public.orders(affiliate_code) where affiliate_code is not null;

alter table public.transactions
  add column if not exists order_id bigint references public.orders(id) on delete set null,
  add column if not exists creator_id uuid,
  add column if not exists gateway text,
  add column if not exists platform_fee numeric(12,2) not null default 0,
  add column if not exists creator_net numeric(12,2) not null default 0,
  add column if not exists payment_method text,
  add column if not exists gateway_response text,
  add column if not exists verified_at timestamptz;
create index if not exists transactions_order_id_idx on public.transactions(order_id);
create index if not exists transactions_creator_created_idx on public.transactions(creator_id, created_at desc);


alter table public.transactions drop constraint if exists transactions_type_check;
alter table public.transactions
  add constraint transactions_type_check
  check (type = any (array['deposit','withdrawal','refund','transfer','purchase']));

alter table public.transactions drop constraint if exists transactions_status_check;
alter table public.transactions
  add constraint transactions_status_check
  check (status = any (array['pending','processing','completed','cancelled','failed','refunded','success']));

create table if not exists public.affiliate_clicks (
  id text primary key default gen_random_uuid()::text,
  affiliate_code text not null references public.affiliates(affiliate_code) on update cascade on delete cascade,
  product_id uuid not null references public.products(id) on delete cascade,
  created_at timestamptz not null default now()
);
create index if not exists affiliate_clicks_code_created_idx
  on public.affiliate_clicks(affiliate_code, created_at desc);
create index if not exists affiliate_clicks_product_idx
  on public.affiliate_clicks(product_id);

-- order_id is text to preserve and reference the existing BIGINT order ID safely.
create table if not exists public.commissions (
  id text primary key default gen_random_uuid()::text,
  affiliate_id text not null references public.affiliates(id) on delete cascade,
  order_id text not null unique,
  product_id uuid not null references public.products(id) on delete restrict,
  amount numeric(12,2) not null check (amount >= 0),
  currency text not null default 'NGN',
  status text not null default 'pending'
    check (status in ('pending','approved','paid','reversed')),
  created_at timestamptz not null default now()
);
create index if not exists commissions_affiliate_created_idx
  on public.commissions(affiliate_id, created_at desc);

create table if not exists public.payouts (
  id text primary key default gen_random_uuid()::text,
  user_id uuid not null references public.profiles(id) on delete cascade,
  payout_type text not null default 'affiliate'
    check (payout_type in ('creator','affiliate')),
  amount numeric(12,2) not null check (amount > 0),
  currency text not null default 'NGN',
  bank_details text not null,
  status text not null default 'pending'
    check (status in ('pending','approved','paid','rejected')),
  created_at timestamptz not null default now()
);
create index if not exists payouts_user_created_idx
  on public.payouts(user_id, created_at desc);

create or replace function public.kavora_create_affiliate_commission()
returns trigger
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_affiliate public.affiliates%rowtype;
  v_product public.products%rowtype;
  v_amount numeric(12,2);
begin
  if new.status = 'refunded' then
    update public.commissions
       set status = 'reversed'
     where order_id = new.id::text
       and status in ('pending','approved');
    return new;
  end if;

  if new.status <> 'paid' or old.status = 'paid'
     or new.affiliate_code is null or new.product_id is null then
    return new;
  end if;

  select * into v_affiliate
    from public.affiliates
   where affiliate_code = new.affiliate_code and status = 'approved'
   limit 1;
  if not found then return new; end if;

  select * into v_product
    from public.products
   where id = new.product_id and coalesce(affiliate_enabled, true) = true
   limit 1;
  if not found then return new; end if;

  v_amount := round(
    coalesce(new.total_amount, 0) *
    greatest(0, least(80, coalesce(v_product.affiliate_commission_pct, v_product.commission_percent::numeric, 15))) / 100,
    2
  );
  if v_amount <= 0 then return new; end if;

  insert into public.commissions
    (affiliate_id, order_id, product_id, amount, currency, status)
  values
    (v_affiliate.id, new.id::text, new.product_id, v_amount, coalesce(new.currency, 'NGN'), 'approved')
  on conflict (order_id) do nothing;

  return new;
end;
$$;

drop trigger if exists trg_kavora_affiliate_commission_paid on public.orders;
create trigger trg_kavora_affiliate_commission_paid
after update of status on public.orders
for each row
when (new.status in ('paid','refunded') and old.status is distinct from new.status)
execute function public.kavora_create_affiliate_commission();

drop policy if exists "Users can update their own affiliate" on public.affiliates;

alter table public.affiliate_clicks enable row level security;
alter table public.commissions enable row level security;
alter table public.payouts enable row level security;

drop policy if exists "Affiliates can read own clicks" on public.affiliate_clicks;
create policy "Affiliates can read own clicks"
  on public.affiliate_clicks for select to authenticated
  using (exists (
    select 1 from public.affiliates a
    where a.affiliate_code = affiliate_clicks.affiliate_code and a.user_id = auth.uid()
  ));

drop policy if exists "Affiliates can read own commissions" on public.commissions;
create policy "Affiliates can read own commissions"
  on public.commissions for select to authenticated
  using (exists (
    select 1 from public.affiliates a
    where a.id = commissions.affiliate_id and a.user_id = auth.uid()
  ));

drop policy if exists "Users can read own payouts" on public.payouts;
create policy "Users can read own payouts"
  on public.payouts for select to authenticated
  using (user_id = auth.uid());

drop policy if exists "Users can request own payouts" on public.payouts;
create policy "Users can request own payouts"
  on public.payouts for insert to authenticated
  with check (user_id = auth.uid() and status = 'pending');


alter table public.products
  add column if not exists sales_count integer not null default 0,
  add column if not exists rating_avg numeric(3,2) not null default 0;

create table if not exists public.platform_settings (
  id integer primary key default 1,
  platform_fee_pct numeric(5,2) not null default 4.00,
  paystack_enabled boolean not null default false,
  default_currency text not null default 'NGN',
  updated_at timestamptz not null default now()
);
insert into public.platform_settings(id, platform_fee_pct, paystack_enabled, default_currency)
values (1,4.00,false,'NGN') on conflict (id) do nothing;

create table if not exists public.notifications (
  id text primary key default gen_random_uuid()::text,
  user_id uuid not null references public.profiles(id) on delete cascade,
  title text not null,
  message text not null,
  is_read boolean not null default false,
  created_at timestamptz not null default now()
);
create index if not exists notifications_user_created_idx
  on public.notifications(user_id, created_at desc);

create table if not exists public.coupons (
  id text primary key default gen_random_uuid()::text,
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



create or replace function public.kavora_validate_affiliate_payout()
returns trigger
language plpgsql
security definer
set search_path = public, pg_temp
as $
declare
  v_bank text;
  v_account text;
  v_available numeric(12,2);
begin
  if new.payout_type <> 'affiliate' then return new; end if;

  perform pg_advisory_xact_lock(hashtextextended(new.user_id::text, 0));

  select payout_bank, payout_account into v_bank, v_account
    from public.affiliates
   where user_id = new.user_id and status = 'approved'
   limit 1;
  if not found or coalesce(trim(v_bank),'') = '' or coalesce(trim(v_account),'') = '' then
    raise exception 'An approved affiliate with saved payout bank details is required.';
  end if;

  if new.bank_details <> (trim(v_bank) || ' • ' || trim(v_account)) then
    raise exception 'Affiliate payout bank details must match the saved affiliate profile.';
  end if;

  select
    coalesce((select sum(c.amount) from public.commissions c
      join public.affiliates a on a.id = c.affiliate_id
      where a.user_id = new.user_id and c.status = 'approved'),0)
    -
    coalesce((select sum(p.amount) from public.payouts p
      where p.user_id = new.user_id and p.payout_type = 'affiliate'
        and p.status in ('pending','approved','paid')),0)
    into v_available;

  if new.amount > greatest(0, v_available) then
    raise exception 'Affiliate payout amount exceeds the available balance.';
  end if;
  return new;
end;
$;

drop trigger if exists trg_kavora_validate_affiliate_payout on public.payouts;
create trigger trg_kavora_validate_affiliate_payout
before insert on public.payouts
for each row execute function public.kavora_validate_affiliate_payout();


commit;
