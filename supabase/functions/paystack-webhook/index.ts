// Supabase Edge Function: paystack-webhook
// Verifies Paystack HMAC-SHA512 webhook signature before updating orders & transactions.

import { serve } from "https://deno.land/std@0.177.0/http/server.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

async function verifySignature(payload: string, signature: string, secret: string): Promise<boolean> {
  const key = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(secret),
    { name: "HMAC", hash: "SHA-512" },
    false,
    ["sign"],
  );
  const sigBytes = await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(payload));
  const hex = Array.from(new Uint8Array(sigBytes))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
  return hex === signature;
}

serve(async (req) => {
  const secret = Deno.env.get("PAYSTACK_SECRET_KEY") ?? "";
  const signature = req.headers.get("x-paystack-signature") ?? "";
  const rawBody = await req.text();

  if (!secret || !(await verifySignature(rawBody, signature, secret))) {
    return new Response("Invalid signature", { status: 401 });
  }

  const event = JSON.parse(rawBody);
  if (event.event === "charge.success") {
    const reference = event.data?.reference;
    const supabase = createClient(
      Deno.env.get("SUPABASE_URL") ?? "",
      Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "",
    );

    if (reference) {
      await supabase.from("orders").update({ status: "paid" }).eq("reference", reference);
      await supabase
        .from("transactions")
        .update({
          status: "success",
          payment_method: event.data?.channel ?? "card",
          gateway_response: event.data?.gateway_response ?? "Webhook Verified",
          verified_at: new Date().toISOString(),
        })
        .eq("reference", reference);
    }
  }

  return new Response(JSON.stringify({ received: true }), {
    status: 200,
    headers: { "Content-Type": "application/json" },
  });
});
