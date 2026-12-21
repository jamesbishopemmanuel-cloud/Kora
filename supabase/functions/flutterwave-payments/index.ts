import "jsr:@supabase/functions-js/edge-runtime.d.ts";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Content-Type": "application/json",
};
const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: corsHeaders });

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  const secret = Deno.env.get("FLUTTERWAVE_SECRET_KEY") || "";
  const secretConfigured = secret.startsWith("FLWSECK-") || secret.startsWith("FLWSECK_TEST-");
  if (req.method === "GET") return json({ configured: secretConfigured });
  if (!secretConfigured) {
    return json({ error: "Flutterwave secret key is not configured in Supabase Edge Function Secrets." }, 503);
  }
  if (req.method !== "POST") return json({ error: "Method not allowed." }, 405);

  const auth = req.headers.get("Authorization") || "";
  const token = auth.startsWith("Bearer ") ? auth.slice(7).trim() : "";
  const supabaseUrl = Deno.env.get("SUPABASE_URL") || "";
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY") || "";
  if (!token || !supabaseUrl || !anonKey) return json({ error: "Authentication is required." }, 401);
  const userResponse = await fetch(new URL("/auth/v1/user", supabaseUrl).toString(), {
    headers: { apikey: anonKey, Authorization: "Bearer " + token },
  });
  if (!userResponse.ok) return json({ error: "Your Supabase session is invalid or expired." }, 401);

  let body: Record<string, unknown>;
  try { body = await req.json(); }
  catch { return json({ error: "A valid JSON request is required." }, 400); }

  const action = String(body.action || "");
  let response: Response;
  if (action === "initialize") {
    const tx_ref = String(body.tx_ref || "");
    const amount = Number(body.amount);
    const currency = String(body.currency || "");
    const redirect_url = String(body.redirect_url || "");
    const customer = body.customer;
    if (!tx_ref || !Number.isFinite(amount) || amount <= 0 || !currency || !redirect_url ||
        !customer || typeof customer !== "object" || !("email" in customer)) {
      return json({ error: "Payment initialization details are incomplete." }, 400);
    }
    response = await fetch("https://api.flutterwave.com/v3/payments", {
      method: "POST",
      headers: { Authorization: "Bearer " + secret, "Content-Type": "application/json" },
      body: JSON.stringify({ tx_ref, amount, currency, redirect_url, customer, customizations: body.customizations, meta: body.meta }),
    });
  } else if (action === "verify") {
    const tx_ref = String(body.tx_ref || "");
    if (!tx_ref) return json({ error: "Transaction reference is required." }, 400);
    response = await fetch("https://api.flutterwave.com/v3/transactions/verify_by_reference?tx_ref=" + encodeURIComponent(tx_ref), {
      headers: { Authorization: "Bearer " + secret, Accept: "application/json" },
    });
  } else {
    return json({ error: "Unsupported payment action." }, 400);
  }
  const result = await response.json().catch(() => ({}));
  return json(result, response.status);
});
