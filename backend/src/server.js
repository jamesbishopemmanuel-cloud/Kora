import 'dotenv/config';
import crypto from 'node:crypto';
import express from 'express';
import cors from 'cors';
import helmet from 'helmet';
import rateLimit from 'express-rate-limit';
import pg from 'pg';

const { Pool } = pg;
for (const key of ['DATABASE_URL', 'SUPABASE_URL', 'SUPABASE_PUBLISHABLE_KEY']) {
  if (!process.env[key]) throw new Error('Missing required environment variable: ' + key);
}
const app = express();
const pool = new Pool({
  connectionString: process.env.DATABASE_URL,
  ssl: process.env.PGSSL === 'true'
    ? { rejectUnauthorized: process.env.PGSSL_REJECT_UNAUTHORIZED !== 'false' }
    : undefined,
  max: Number(process.env.PG_POOL_MAX || 10),
  idleTimeoutMillis: 30000,
  connectionTimeoutMillis: 10000
});
app.disable('x-powered-by');
app.use(helmet());
app.use(cors({ origin: true }));
app.use(express.json({ limit: '12mb' }));
app.use('/rest/v1', rateLimit({ windowMs: 60000, limit: 240 }));
app.use('/functions/v1', rateLimit({ windowMs: 60000, limit: 60 }));

const TABLES = new Set([
  'profiles','products','course_modules','course_lessons','coupons','orders',
  'transactions','enrollments','lesson_progress','subscriptions','affiliates',
  'affiliate_clicks','commissions','payouts','reviews','abandoned_carts',
  'campaigns','notifications','refund_requests','platform_settings'
]);
const PUBLIC_READ = new Set(['profiles','products','course_modules','course_lessons','coupons','reviews','platform_settings']);
const columnCache = new Map();
const identifier = /^[a-z_][a-z0-9_]*$/;
const qid = (name) => {
  if (!identifier.test(name)) throw new Error('Invalid database identifier.');
  return '"' + name + '"';
};
// Normalize dashboard-pasted URLs: remove surrounding whitespace/quotes and trailing slashes.
const endpoint = (value) => String(value || '').trim().replace(/^["']|["']$/g, '').trim().replace(/\/+$/, '');

async function flutterwaveRequest(req, payload) {
  const response = await fetch(endpoint(process.env.SUPABASE_URL) + '/functions/v1/flutterwave-payments', {
    method: 'POST',
    headers: {
      apikey: process.env.SUPABASE_PUBLISHABLE_KEY,
      Authorization: req.get('authorization') || '',
      'Content-Type': 'application/json'
    },
    body: JSON.stringify(payload)
  });
  const data = await response.json().catch(() => ({}));
  return { ok: response.ok, status: response.status, data };
}

async function columnsFor(table) {
  if (columnCache.has(table)) return columnCache.get(table);
  const result = await pool.query(
    'SELECT column_name FROM information_schema.columns WHERE table_schema = $1 AND table_name = $2',
    ['public', table]
  );
  const columns = new Set(result.rows.map((row) => row.column_name));
  if (!columns.size) throw new Error('PostgreSQL table is missing: ' + table);
  columnCache.set(table, columns);
  return columns;
}
async function roleFor(userId) {
  if (!userId) return 'anonymous';
  const result = await pool.query('SELECT role FROM public.profiles WHERE id = $1 LIMIT 1', [userId]);
  return result.rows[0]?.role || 'customer';
}
async function optionalAuth(req, res, next) {
  req.user = null;
  req.role = 'anonymous';
  const header = req.get('authorization') || '';
  if (!header) return next();
  if (!header.startsWith('Bearer ')) {
    return res.status(401).json({ error: 'Invalid authorization header.' });
  }

  // Keep Supabase token validation separate from the PostgreSQL profile lookup.
  // A database connection failure must never be reported as a Supabase Auth outage.
  let response;
  try {
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), 10000);
    try {
      response = await fetch(endpoint(process.env.SUPABASE_URL) + '/auth/v1/user', {
        headers: {
          apikey: process.env.SUPABASE_PUBLISHABLE_KEY,
          Authorization: 'Bearer ' + header.slice(7).trim(),
          Accept: 'application/json'
        },
        signal: controller.signal
      });
    } finally {
      clearTimeout(timeout);
    }
  } catch (error) {
    console.error('Supabase Auth validation request failed:', error?.message || error);
    return res.status(503).json({
      error: 'Kavora could not reach Supabase Auth. Check the backend SUPABASE_URL, SUPABASE_PUBLISHABLE_KEY, and outbound network connection.'
    });
  }

  const user = await response.json().catch(() => ({}));
  if (response.status === 401 || response.status === 403 || !response.ok && response.status < 500) {
    return res.status(401).json({ error: 'Your Supabase session is invalid or expired. Please sign in again.' });
  }
  if (!response.ok || !user.id) {
    console.error('Supabase Auth returned an unsuccessful response:', response.status);
    return res.status(503).json({ error: 'Supabase Auth is temporarily unavailable. Please try again shortly.' });
  }

  const metadata = user.user_metadata || {};
  req.user = { id: user.id, email: user.email || '', name: metadata.full_name || user.email || '' };
  try {
    req.role = await roleFor(user.id);
  } catch (error) {
    console.error('Kavora PostgreSQL profile lookup failed:', error?.message || error);
    return res.status(503).json({
      error: 'Your Supabase session is valid, but Kavora could not load your account role from PostgreSQL. Check the Railway DATABASE_URL and database connectivity.'
    });
  }
  return next();
}
function requireUser(req, res) {
  if (!req.user) {
    res.status(401).json({ error: 'Sign in with Supabase to continue.' });
    return false;
  }
  return true;
}
const isAdmin = (req) => req.role === 'admin';
const isCreator = (req) => req.role === 'creator' || isAdmin(req);
function addValue(values, value) {
  values.push(value);
  return '$' + values.length;
}
function addClientFilters(req, columns, where, values) {
  const ignored = new Set(['order','limit','offset','select','on_conflict']);
  for (const [key, raw] of Object.entries(req.query)) {
    if (ignored.has(key) || !columns.has(key) || typeof raw !== 'string') continue;
    const dot = raw.indexOf('.');
    if (dot < 1) continue;
    const op = raw.slice(0, dot);
    const value = raw.slice(dot + 1);
    const col = qid(key);
    if ((op === 'is' || op === 'eq') && value.toLowerCase() === 'null') {
      where.push(col + ' IS NULL');
    } else if (op === 'is' && ['true','false'].includes(value.toLowerCase())) {
      where.push(col + ' IS ' + value.toUpperCase());
    } else if (['eq','neq','gt','gte','lt','lte','like','ilike'].includes(op)) {
      const sqlOp = { eq:'=', neq:'<>', gt:'>', gte:'>=', lt:'<', lte:'<=', like:'LIKE', ilike:'ILIKE' }[op];
      where.push(col + ' ' + sqlOp + ' ' + addValue(values, value));
    }
  }
}
function addReadPolicy(table, req, where, values) {
  const uid = req.user?.id;
  if (isAdmin(req)) return;
  if (!uid && !PUBLIC_READ.has(table) && table !== 'affiliate_clicks') {
    throw Object.assign(new Error('Sign in to access this information.'), { status: 401 });
  }
  const user = uid && !['profiles','course_modules','course_lessons','reviews','platform_settings'].includes(table) ? addValue(values, uid) : null;
  switch (table) {
    case 'profiles':
    case 'course_modules':
    case 'reviews':
    case 'platform_settings':
      return;
    case 'products':
      where.push(uid ? "(status = 'published' OR creator_id = " + user + ')' : "status = 'published'");
      return;
    case 'course_lessons':
      if (!uid) { where.push('is_free_preview = TRUE'); return; }
      where.push(
        '(is_free_preview = TRUE OR EXISTS (SELECT 1 FROM public.course_modules cm JOIN public.products p ON p.id = cm.product_id WHERE cm.id = "course_lessons".module_id AND p.creator_id = ' +
        addValue(values, uid) +
        ') OR EXISTS (SELECT 1 FROM public.course_modules cm JOIN public.enrollments e ON e.product_id = cm.product_id WHERE cm.id = "course_lessons".module_id AND e.user_id = ' +
        addValue(values, uid) + '))'
      );
      return;
    case 'coupons':
      where.push(uid ? '(is_active = TRUE OR creator_id = ' + user + ')' : 'is_active = TRUE');
      return;
    case 'orders':
      where.push('(buyer_id = ' + user + ' OR creator_id = ' + addValue(values, uid) + ')');
      return;
    case 'transactions':
      where.push('(creator_id = ' + user + ' OR EXISTS (SELECT 1 FROM public.orders o WHERE o.id = "transactions".order_id AND o.buyer_id = ' + addValue(values, uid) + '))');
      return;
    case 'enrollments':
    case 'lesson_progress':
    case 'payouts':
    case 'notifications':
      where.push('user_id = ' + user);
      return;
    case 'subscriptions':
      where.push('(user_id = ' + user + ' OR creator_id = ' + addValue(values, uid) + ')');
      return;
    case 'affiliates':
      where.push('user_id = ' + user);
      return;
    case 'affiliate_clicks':
      if (!uid) throw Object.assign(new Error('Sign in to view affiliate clicks.'), { status: 401 });
      where.push('affiliate_code IN (SELECT affiliate_code FROM public.affiliates WHERE user_id = ' + user + ')');
      return;
    case 'commissions':
      where.push('affiliate_id IN (SELECT id FROM public.affiliates WHERE user_id = ' + user + ')');
      return;
    case 'abandoned_carts':
    case 'campaigns':
      where.push('creator_id = ' + user);
      return;
    case 'refund_requests':
      where.push('requester_id = ' + user);
      return;
    default:
      throw Object.assign(new Error('This resource is not available to this account.'), { status: 403 });
  }
}
function orderSql(req, columns) {
  const raw = typeof req.query.order === 'string' ? req.query.order : 'created_at.desc';
  const parts = raw.split(',').map((part) => part.trim()).filter(Boolean);
  const safe = [];
  for (const part of parts) {
    const pair = part.split('.');
    const col = pair[0];
    const direction = (pair[1] || 'asc').toLowerCase();
    if (columns.has(col) && ['asc','desc'].includes(direction)) safe.push(qid(col) + ' ' + direction.toUpperCase());
  }
  return safe.length ? ' ORDER BY ' + safe.join(', ') : '';
}

app.get('/health', async (_req, res) => {
  try {
    await pool.query('SELECT 1');
    res.json({ status: 'ok', service: 'kora-api', database: 'connected' });
  } catch {
    res.status(503).json({ status: 'degraded', service: 'kora-api', database: 'unavailable' });
  }
});

// Safe connectivity probe: reports status codes only; never returns configured keys.
app.get('/health/supabase', async (_req, res) => {
  const base = endpoint(process.env.SUPABASE_URL);
  const key = process.env.SUPABASE_PUBLISHABLE_KEY;
  let hostname = null;
  try { hostname = new URL(base).hostname; } catch {}
  if (!base || !key || !hostname || !base.startsWith('https://')) {
    return res.status(503).json({
      status: 'not_configured',
      hasSupabaseUrl: Boolean(hostname),
      hasPublishableKey: Boolean(key)
    });
  }
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 10000);
  try {
    const response = await fetch(base + '/auth/v1/settings', {
      headers: { apikey: key, Accept: 'application/json' },
      signal: controller.signal
    });
    return res.status(response.ok ? 200 : 502).json({
      status: response.ok ? 'connected' : 'supabase_rejected_request',
      supabaseHost: hostname,
      supabaseHttpStatus: response.status
    });
  } catch (error) {
    console.error('Supabase connectivity probe failed:', {
      name: error?.name || 'Error',
      code: error?.cause?.code || null,
      message: error?.message || 'Unknown network error'
    });
    return res.status(503).json({
      status: 'network_error',
      supabaseHost: hostname,
      errorName: error?.name || 'Error',
      networkCode: error?.cause?.code || null
    });
  } finally {
    clearTimeout(timeout);
  }
});

app.all('/rest/v1/:table', optionalAuth, async (req, res) => {
  const table = req.params.table;
  if (!TABLES.has(table)) return res.status(404).json({ error: 'Unknown Kora data resource.' });
  try {
    const columns = await columnsFor(table);
    const tableSql = 'public.' + qid(table);

    if (req.method === 'GET') {
      const where = [];
      const values = [];
      addClientFilters(req, columns, where, values);
      addReadPolicy(table, req, where, values);
      const limit = Math.max(1, Math.min(Number.parseInt(req.query.limit || '200', 10) || 200, 500));
      const offset = Math.max(0, Number.parseInt(req.query.offset || '0', 10) || 0);
      const limitParam = addValue(values, limit);
      const offsetParam = addValue(values, offset);
      const sql = 'SELECT * FROM ' + tableSql +
        (where.length ? ' WHERE ' + where.join(' AND ') : '') +
        orderSql(req, columns) + ' LIMIT ' + limitParam + ' OFFSET ' + offsetParam;
      const result = await pool.query(sql, values);
      let rows = result.rows;
      if (table === 'profiles' && !isAdmin(req)) {
        rows = rows.map((row) => row.id === req.user?.id ? row : {
          ...row, bank_name: null, account_number: null, account_name: null
        });
      }
      return res.json(rows);
    }

    if (req.method === 'POST') {
      const payloads = Array.isArray(req.body) ? req.body : [req.body];
      if (!payloads.length || payloads.some((item) => !item || typeof item !== 'object' || Array.isArray(item))) {
        return res.status(400).json({ error: 'A JSON object is required.' });
      }
      const created = [];
      for (const raw of payloads) {
        const data = { ...raw };
        if (table !== 'affiliate_clicks' && !requireUser(req, res)) return;
        switch (table) {
          case 'profiles':
            data.id = req.user.id;
            data.email = req.user.email;
            data.is_verified = false;
            data.is_suspended = false;
            if (!['customer','creator'].includes(data.role)) data.role = 'customer';
            break;
          case 'products':
            if (!isCreator(req)) return res.status(403).json({ error: 'A creator account is required to publish products.' });
            data.creator_id = req.user.id;
            data.sales_count = 0;
            data.rating_avg = 0;
            delete data.id;
            break;
          case 'course_modules': {
            if (!isCreator(req)) return res.status(403).json({ error: 'Creator access required.' });
            const owned = await pool.query('SELECT id FROM public.products WHERE id = $1 AND creator_id = $2', [data.product_id, req.user.id]);
            if (!owned.rowCount) return res.status(403).json({ error: 'You can only add modules to your own products.' });
            delete data.id;
            break;
          }
          case 'course_lessons': {
            if (!isCreator(req)) return res.status(403).json({ error: 'Creator access required.' });
            const owned = await pool.query('SELECT cm.id FROM public.course_modules cm JOIN public.products p ON p.id = cm.product_id WHERE cm.id = $1 AND p.creator_id = $2', [data.module_id, req.user.id]);
            if (!owned.rowCount) return res.status(403).json({ error: 'You can only add lessons to your own courses.' });
            delete data.id;
            break;
          }
          case 'lesson_progress':
            if (data.user_id !== req.user.id) return res.status(403).json({ error: 'You can only update your own learning progress.' });
            delete data.id;
            break;
          case 'coupons':
            if (!isCreator(req)) return res.status(403).json({ error: 'Creator access required.' });
            data.creator_id = req.user.id;
            data.code = String(data.code || '').trim().toUpperCase();
            delete data.id;
            break;
          case 'affiliates':
            data.user_id = req.user.id;
            data.status = 'pending';
            delete data.id;
            break;
          case 'affiliate_clicks': {
            const product = await pool.query("SELECT id FROM public.products WHERE id = $1 AND status = 'published'", [data.product_id]);
            if (!product.rowCount) return res.status(404).json({ error: 'Product not found.' });
            delete data.id;
            break;
          }
          case 'payouts': {
            data.user_id = req.user.id;
            data.status = 'pending';
            delete data.id;
            if (data.payout_type === 'affiliate') {
              const amount = Number(data.amount);
              if (!Number.isFinite(amount) || amount <= 0) {
                return res.status(400).json({ error: 'Enter a valid affiliate payout amount.' });
              }
              const affiliate = await pool.query(
                "SELECT payout_bank, payout_account FROM public.affiliates WHERE user_id = $1 AND status = 'approved' LIMIT 1",
                [req.user.id]
              );
              if (!affiliate.rowCount) {
                return res.status(403).json({ error: 'An approved affiliate account is required before requesting a payout.' });
              }
              const balance = await pool.query(
                "SELECT COALESCE((SELECT SUM(c.amount) FROM public.commissions c JOIN public.affiliates a ON a.id = c.affiliate_id WHERE a.user_id = $1 AND c.status = 'approved'),0) - COALESCE((SELECT SUM(p.amount) FROM public.payouts p WHERE p.user_id = $1 AND p.payout_type = 'affiliate' AND p.status IN ('pending','approved','paid')),0) AS available",
                [req.user.id]
              );
              const available = Math.max(0, Number(balance.rows[0]?.available || 0));
              if (amount > available) {
                return res.status(400).json({ error: 'Payout amount exceeds your available affiliate balance.' });
              }
              const bank = String(affiliate.rows[0].payout_bank || '').trim();
              const account = String(affiliate.rows[0].payout_account || '').trim();
              if (!bank || !account) {
                return res.status(400).json({ error: 'Add your affiliate payout bank details before requesting a withdrawal.' });
              }
              data.bank_details = bank + ' • ' + account;
              data.currency = data.currency || 'NGN';
            }
            break;
          }
          case 'reviews':
            data.reviewer_id = req.user.id;
            delete data.id;
            break;
          case 'abandoned_carts': {
            const product = await pool.query('SELECT creator_id FROM public.products WHERE id = $1', [data.product_id]);
            if (!product.rowCount || product.rows[0].creator_id !== data.creator_id) return res.status(400).json({ error: 'Invalid product or creator.' });
            delete data.id;
            break;
          }
          case 'campaigns':
            if (!isCreator(req)) return res.status(403).json({ error: 'Creator access required.' });
            data.creator_id = req.user.id;
            delete data.id;
            break;
          case 'refund_requests': {
            const order = await pool.query('SELECT id FROM public.orders WHERE id = $1 AND buyer_id = $2', [data.order_id, req.user.id]);
            if (!order.rowCount) return res.status(403).json({ error: 'You can only request a refund for your own order.' });
            data.requester_id = req.user.id;
            data.status = 'pending';
            delete data.id;
            break;
          }
          default:
            return res.status(403).json({ error: 'This record can only be created by the Kora server.' });
        }
        const entries = Object.entries(data).filter(([key, value]) => columns.has(key) && value !== undefined && value !== null);
        if (!entries.length) return res.status(400).json({ error: 'No valid fields were supplied.' });
        const names = entries.map(([key]) => qid(key)).join(', ');
        const placeholders = entries.map((_, index) => '$' + (index + 1)).join(', ');
        const values = entries.map(([, value]) => value);
        let conflict = '';
        if (table === 'profiles') {
          conflict = ' ON CONFLICT (id) DO UPDATE SET email = EXCLUDED.email, full_name = EXCLUDED.full_name, username = EXCLUDED.username, role = EXCLUDED.role, store_name = EXCLUDED.store_name';
        } else if (table === 'lesson_progress') {
          conflict = ' ON CONFLICT (user_id, lesson_id) DO UPDATE SET completed = EXCLUDED.completed, updated_at = NOW()';
        }
        const result = await pool.query(
          'INSERT INTO ' + tableSql + ' (' + names + ') VALUES (' + placeholders + ')' + conflict + ' RETURNING *',
          values
        );
        created.push(result.rows[0]);
      }
      return res.status(201).json(created);
    }

    if (req.method === 'PATCH') {
      if (!requireUser(req, res)) return;
      const data = req.body && typeof req.body === 'object' && !Array.isArray(req.body) ? req.body : null;
      if (!data) return res.status(400).json({ error: 'A JSON object is required.' });
      const where = [];
      const values = [];
      addClientFilters(req, columns, where, values);
      if (!where.length) return res.status(400).json({ error: 'A filter is required for updates.' });
      if (!isAdmin(req)) {
        const uid = addValue(values, req.user.id);
        const ownerPolicies = {
          profiles: 'id = ' + uid,
          products: 'creator_id = ' + uid,
          course_modules: 'EXISTS (SELECT 1 FROM public.products p WHERE p.id = "course_modules".product_id AND p.creator_id = ' + uid + ')',
          course_lessons: 'EXISTS (SELECT 1 FROM public.course_modules cm JOIN public.products p ON p.id = cm.product_id WHERE cm.id = "course_lessons".module_id AND p.creator_id = ' + uid + ')',
          enrollments: 'user_id = ' + uid,
          lesson_progress: 'user_id = ' + uid,
          subscriptions: 'user_id = ' + uid,
          coupons: 'creator_id = ' + uid,
          abandoned_carts: 'creator_id = ' + uid,
          campaigns: 'creator_id = ' + uid,
          notifications: 'user_id = ' + uid
        };
        if (['affiliates','commissions','payouts','refund_requests','platform_settings'].includes(table)) {
          return res.status(403).json({ error: 'Administrator permission required.' });
        }
        if (!ownerPolicies[table]) return res.status(403).json({ error: 'Updates are not allowed for this resource.' });
        where.push(ownerPolicies[table]);
      }
      const forbidden = new Set(['id','created_at']);
      if (!isAdmin(req)) {
        if (table === 'profiles') ['email','role','is_verified','is_suspended'].forEach((key) => forbidden.add(key));
        if (table === 'products') ['creator_id','sales_count','rating_avg'].forEach((key) => forbidden.add(key));
        if (table === 'coupons') forbidden.add('creator_id');
      }
      const entries = Object.entries(data).filter(([key, value]) => columns.has(key) && !forbidden.has(key) && value !== undefined);
      if (!entries.length) return res.status(400).json({ error: 'No editable fields were supplied.' });
      const assignments = entries.map(([key], index) => qid(key) + ' = $' + (values.length + index + 1));
      values.push(...entries.map(([, value]) => value));
      const result = await pool.query(
        'UPDATE ' + tableSql + ' SET ' + assignments.join(', ') + ' WHERE ' + where.join(' AND ') + ' RETURNING *',
        values
      );
      return res.json(result.rows);
    }

    if (req.method === 'DELETE') {
      if (!requireUser(req, res)) return;
      if (table !== 'products') return res.status(403).json({ error: 'Deletion is not allowed for this resource.' });
      const where = [];
      const values = [];
      addClientFilters(req, columns, where, values);
      if (!where.length) return res.status(400).json({ error: 'A filter is required for deletion.' });
      if (!isAdmin(req)) where.push('creator_id = ' + addValue(values, req.user.id));
      await pool.query('DELETE FROM ' + tableSql + ' WHERE ' + where.join(' AND '), values);
      return res.status(204).end();
    }
    return res.status(405).json({ error: 'Method not allowed.' });
  } catch (error) {
    const status = Number(error.status) || 500;
    return res.status(status).json({ error: status === 500 ? 'Kora database request failed.' : error.message });
  }
});

app.post('/functions/v1/init-payment', optionalAuth, async (req, res) => {
  if (!requireUser(req, res)) return;
  const productId = String(req.body?.product_id || '');
  if (!productId) return res.status(400).json({ error: 'Product ID is required.' });

  const client = await pool.connect();
  let order;
  let reference;
  try {
    await client.query('BEGIN');
    const productResult = await client.query("SELECT * FROM public.products WHERE id = $1 AND status = 'published' FOR SHARE", [productId]);
    if (!productResult.rowCount) {
      await client.query('ROLLBACK');
      return res.status(404).json({ error: 'Product not found or unavailable.' });
    }
    const product = productResult.rows[0];
    let subtotal = Number(product.price);
    if (req.body.upsell_product_id) {
      const upsell = await client.query("SELECT price, currency FROM public.products WHERE id = $1 AND status = 'published'", [req.body.upsell_product_id]);
      if (upsell.rowCount && upsell.rows[0].currency === product.currency) subtotal += Number(upsell.rows[0].price);
    }
    let discount = 0;
    if (req.body.coupon_code) {
      const coupon = await client.query(
        'SELECT * FROM public.coupons WHERE creator_id = $1 AND code = $2 AND is_active = TRUE AND used_count < max_uses AND (expires_at IS NULL OR expires_at > NOW()) LIMIT 1',
        [product.creator_id, String(req.body.coupon_code).trim().toUpperCase()]
      );
      if (coupon.rowCount) {
        const row = coupon.rows[0];
        discount = row.discount_type === 'percent'
          ? Number((subtotal * Number(row.discount_value) / 100).toFixed(2))
          : Math.min(subtotal, Number(row.discount_value));
      }
    }
    const total = Math.max(0, Number((subtotal - discount).toFixed(2)));
    reference = 'KORA-FLW-' + Date.now() + '-' + crypto.randomUUID().slice(0, 8).toUpperCase();
    const settings = await client.query('SELECT platform_fee_pct FROM public.platform_settings WHERE id = 1');
    const fee = Number((total * Number(settings.rows[0]?.platform_fee_pct ?? 4) / 100).toFixed(2));
    const net = Number((total - fee).toFixed(2));
    const inserted = await client.query(
      'INSERT INTO public.orders (buyer_id,buyer_email,buyer_name,buyer_phone,creator_id,product_id,upsell_product_id,coupon_code,affiliate_code,subtotal,discount_amount,total_amount,currency,status,reference) ' +
      'VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,$13,\'pending\',$14) RETURNING *',
      [
        req.user.id, req.body.buyer_email || req.user.email, req.body.buyer_name || req.user.name || 'Customer',
        req.body.buyer_phone || '', product.creator_id, product.id, req.body.upsell_product_id || null,
        req.body.coupon_code ? String(req.body.coupon_code).trim().toUpperCase() : null,
        req.body.affiliate_code || null, subtotal, discount, total, product.currency, reference
      ]
    );
    order = inserted.rows[0];
    await client.query(
      'INSERT INTO public.transactions (user_id,type,order_id,creator_id,reference,gateway,provider,amount,platform_fee,creator_net,currency,status) VALUES ($1,\'purchase\',$2,$3,$4,\'flutterwave\',\'flutterwave\',$5,$6,$7,$8,\'pending\')',
      [req.user.id, order.id, product.creator_id, reference, total, fee, net, product.currency]
    );
    await client.query('COMMIT');

    const payment = await flutterwaveRequest(req, {
      action: 'initialize',
      tx_ref: reference,
      amount: total,
      currency: product.currency,
      redirect_url: req.body.callback_url || ('kavora://pay/callback?reference=' + encodeURIComponent(reference)),
      customer: { email: order.buyer_email, name: order.buyer_name, phonenumber: order.buyer_phone },
      customizations: { title: 'Kavora Creator Store', description: product.title },
      meta: { order_id: order.id, product_id: product.id }
    });
    const paymentJson = payment.data;
    if (!payment.ok || paymentJson.status !== 'success' || !paymentJson.data?.link) {
      await pool.query("UPDATE public.orders SET status = 'failed' WHERE id = $1", [order.id]);
      await pool.query("UPDATE public.transactions SET status = 'failed', gateway_response = $1 WHERE reference = $2", [paymentJson.message || 'Flutterwave initialization failed', reference]);
      return res.status(502).json({ error: paymentJson.message || 'Flutterwave initialization failed.' });
    }
    return res.json({ reference, order_id: order.id, authorization_url: paymentJson.data.link });
  } catch {
    await client.query('ROLLBACK').catch(() => {});
    return res.status(500).json({ error: 'Unable to initialize payment.' });
  } finally {
    client.release();
  }
});

app.post('/functions/v1/verify-payment', optionalAuth, async (req, res) => {
  if (!requireUser(req, res)) return;
  const reference = String(req.body?.reference || '');
  if (!reference) return res.status(400).json({ error: 'Missing transaction reference.' });
  try {
    const orderResult = await pool.query('SELECT * FROM public.orders WHERE reference = $1 LIMIT 1', [reference]);
    if (!orderResult.rowCount) return res.status(404).json({ error: 'Order not found.' });
    const initialOrder = orderResult.rows[0];
    if (initialOrder.buyer_id !== req.user.id && !isAdmin(req)) return res.status(403).json({ error: 'You cannot verify another customer order.' });

    const verification = await flutterwaveRequest(req, { action: 'verify', tx_ref: reference });
    const verifyJson = verification.data;
    const tx = Array.isArray(verifyJson.data) ? verifyJson.data[0] : verifyJson.data;
    if (!verification.ok || verifyJson.status !== 'success' || !tx) {
      return res.json({ verified: false, status: 'pending', message: 'Payment has not been verified yet.' });
    }
    if (
      String(tx.status || '').toLowerCase() !== 'successful' ||
      String(tx.tx_ref || '') !== reference ||
      !Number.isFinite(Number(tx.amount)) ||
      Number(tx.amount) + 0.000001 < Number(initialOrder.total_amount) ||
      String(tx.currency || '').toUpperCase() !== String(initialOrder.currency).toUpperCase()
    ) {
      return res.status(400).json({
        verified: false,
        message: 'Flutterwave has not confirmed the exact order reference, successful status, amount, and currency.'
      });
    }

    const client = await pool.connect();
    try {
      await client.query('BEGIN');
      const locked = await client.query('SELECT * FROM public.orders WHERE id = $1 FOR UPDATE', [initialOrder.id]);
      const order = locked.rows[0];
      if (order.status !== 'paid') {
        await client.query("UPDATE public.orders SET status = 'paid' WHERE id = $1", [order.id]);
        if (order.coupon_code) await client.query('UPDATE public.coupons SET used_count = used_count + 1 WHERE creator_id = $1 AND code = $2', [order.creator_id, order.coupon_code]);
        await client.query(
          'UPDATE public.transactions SET status = \'success\', payment_method = $1, gateway_response = $2, verified_at = NOW() WHERE reference = $3',
          [tx.payment_type || 'card', tx.processor_response || 'Approved', reference]
        );
        const productResult = await client.query('SELECT * FROM public.products WHERE id = $1 FOR UPDATE', [order.product_id]);
        const product = productResult.rows[0];
        if (product) {
          await client.query('UPDATE public.products SET sales_count = sales_count + 1 WHERE id = $1', [product.id]);
          if (product.product_type === 'course' && order.buyer_id) {
            await client.query(
              'INSERT INTO public.enrollments (user_id,product_id,order_id) VALUES ($1,$2,$3) ON CONFLICT (user_id,product_id) DO NOTHING',
              [order.buyer_id, product.id, order.id]
            );
          }
          if (product.product_type === 'subscription' && order.buyer_id) {
            const months = product.billing_interval === 'yearly' ? 12 : 1;
            await client.query(
              "INSERT INTO public.subscriptions (user_id,product_id,creator_id,status,currency,amount,next_billing_at) VALUES ($1,$2,$3,'active',$4,$5,NOW() + ($6 || ' months')::interval)",
              [order.buyer_id, product.id, product.creator_id, order.currency, order.total_amount, months]
            );
          }
          if (order.affiliate_code && product.affiliate_enabled) {
            const affiliate = await client.query("SELECT id FROM public.affiliates WHERE affiliate_code = $1 AND status = 'approved' LIMIT 1", [order.affiliate_code]);
            if (affiliate.rowCount) {
              const amount = Number((Number(order.total_amount) * Number(product.affiliate_commission_pct) / 100).toFixed(2));
              await client.query(
                "INSERT INTO public.commissions (affiliate_id,order_id,product_id,amount,currency,status) VALUES ($1,$2,$3,$4,$5,'pending') ON CONFLICT (order_id) DO NOTHING",
                [affiliate.rows[0].id, order.id, product.id, amount, order.currency]
              );
            }
          }
        }
        if (order.creator_id) {
          await client.query(
            'INSERT INTO public.notifications (user_id,title,message) VALUES ($1,$2,$3)',
            [order.creator_id, 'New verified sale via Flutterwave!', order.buyer_name + ' purchased for ' + order.currency + ' ' + order.total_amount + ' (Ref: ' + reference + ').']
          );
        }
      }
      await client.query('COMMIT');
      return res.json({ verified: true, status: 'paid', reference });
    } catch (error) {
      await client.query('ROLLBACK').catch(() => {});
      throw error;
    } finally {
      client.release();
    }
  } catch {
    return res.status(500).json({ error: 'Payment verification failed.' });
  }
});

app.post('/functions/v1/get-download-url', optionalAuth, async (req, res) => {
  if (!requireUser(req, res)) return;
  const serviceKey = process.env.SUPABASE_SERVICE_ROLE_KEY;
  if (!serviceKey) return res.status(503).json({ error: 'Supabase service-role key is not configured on the Kora backend.' });
  const productId = String(req.body?.product_id || '');
  if (!productId) return res.status(400).json({ error: 'Product ID is required.' });
  try {
    const result = await pool.query(
      'SELECT p.asset_path FROM public.orders o JOIN public.products p ON p.id = o.product_id ' +
      'WHERE o.buyer_id = $1 AND o.product_id = $2 AND o.status = \'paid\' ORDER BY o.created_at DESC LIMIT 1',
      [req.user.id, productId]
    );
    if (!result.rowCount) return res.status(403).json({ error: 'A verified purchase is required to download this product.' });
    const assetPath = String(result.rows[0].asset_path || '');
    const prefix = 'supabase://digital-assets/';
    const objectPath = assetPath.startsWith(prefix) ? assetPath.slice(prefix.length) : '';
    if (!objectPath || objectPath.split('/').some((part) => !part || part === '.' || part === '..')) {
      return res.status(404).json({ error: 'The private product file is not available.' });
    }
    const encodedPath = objectPath.split('/').map(encodeURIComponent).join('/');
    const signedResponse = await fetch(
      endpoint(process.env.SUPABASE_URL) + '/storage/v1/object/sign/digital-assets/' + encodedPath,
      {
        method: 'POST',
        headers: {
          apikey: serviceKey,
          Authorization: 'Bearer ' + serviceKey,
          'Content-Type': 'application/json',
          Accept: 'application/json'
        },
        body: JSON.stringify({ expiresIn: 600 })
      }
    );
    const signed = await signedResponse.json().catch(() => ({}));
    if (!signedResponse.ok || !signed.signedURL) {
      return res.status(502).json({ error: signed.message || 'Unable to create a secure Supabase download URL.' });
    }
    const downloadUrl = signed.signedURL.startsWith('http')
      ? signed.signedURL
      : endpoint(process.env.SUPABASE_URL) + '/storage/v1' +
        (signed.signedURL.startsWith('/') ? signed.signedURL : '/' + signed.signedURL);
    return res.json({ download_url: downloadUrl, file_name: String(result.rows[0].asset_path || '').split('/').filter(Boolean).pop() || null, access: 'verified_purchase' });
  } catch {
    return res.status(500).json({ error: 'Unable to authorize this download.' });
  }
});

app.use((error, _req, res, _next) => {
  res.status(500).json({ error: 'Unexpected Kora API error.' });
});
const port = Number(process.env.PORT || 3000);
app.listen(port, () => console.log('Kora API listening on port ' + port));
process.on('SIGTERM', async () => {
  await pool.end();
  process.exit(0);
});
