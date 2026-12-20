import { createClient } from "npm:@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });

function getSupabaseSecretKey(): string {
  const secretKeys = Deno.env.get("SUPABASE_SECRET_KEYS");
  if (secretKeys) {
    try {
      const parsed = JSON.parse(secretKeys);
      if (parsed.default) return parsed.default;
    } catch {
      // Fall back to the legacy server-only key below.
    }
  }
  return Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") || "";
}

function getPublishableKey(): string {
  const keys = Deno.env.get("SUPABASE_PUBLISHABLE_KEYS");
  if (keys) {
    try {
      const parsed = JSON.parse(keys);
      if (parsed.default) return parsed.default;
    } catch {
      // Fall back to the legacy anon key below.
    }
  }
  return Deno.env.get("SUPABASE_ANON_KEY") || "";
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return json({ error: "Method not allowed." }, 405);

  const supabaseUrl = Deno.env.get("SUPABASE_URL") || "";
  const publishableKey = getPublishableKey();
  const adminKey = getSupabaseSecretKey();
  const flutterwaveSecret = Deno.env.get("FLUTTERWAVE_SECRET_KEY") || "";
  if (!supabaseUrl || !publishableKey || !adminKey) {
    return json({ error: "Supabase Edge Function keys are not configured." }, 503);
  }
  if (!flutterwaveSecret) {
    return json({ error: "FLUTTERWAVE_SECRET_KEY is missing from Supabase Edge Function Secrets." }, 503);
  }

  const authorization = req.headers.get("Authorization") || "";
  if (!authorization.startsWith("Bearer ")) return json({ error: "Sign in to continue." }, 401);

  const authClient = createClient(supabaseUrl, publishableKey, {
    global: { headers: { Authorization: authorization } },
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data: authData, error: authError } = await authClient.auth.getUser();
  const user = authData.user;
  if (authError || !user) return json({ error: "Your session is invalid. Please sign in again." }, 401);

  const admin = createClient(supabaseUrl, adminKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });

  try {
    const body = await req.json();
    const action = String(body?.action || "");

    if (action === "initialize") {
      const productId = String(body?.product_id || "");
      if (!productId) return json({ error: "Product ID is required." }, 400);

      const { data: product, error: productError } = await admin
        .from("products")
        .select("id,creator_id,title,price,currency,status,affiliate_enabled,affiliate_commission_pct")
        .eq("id", productId)
        .eq("status", "published")
        .maybeSingle();
      if (productError) throw productError;
      if (!product) return json({ error: "Product not found or unavailable." }, 404);
      if (product.creator_id === user.id) return json({ error: "You cannot purchase your own product." }, 400);

      const amount = Number(product.price);
      if (!Number.isFinite(amount) || amount <= 0) return json({ error: "This product cannot be checked out at its current price." }, 400);

      let affiliateCode: string | null = null;
      const requestedCode = String(body?.affiliate_code || "").trim();
      if (requestedCode && product.affiliate_enabled) {
        const { data: affiliate, error: affiliateError } = await admin
          .from("affiliates")
          .select("user_id,affiliate_code")
          .eq("affiliate_code", requestedCode)
          .eq("status", "approved")
          .maybeSingle();
        if (affiliateError) throw affiliateError;
        if (affiliate && affiliate.user_id !== user.id) affiliateCode = affiliate.affiliate_code;
      }

      const reference = "KAVORA-FLW-" + Date.now() + "-" + crypto.randomUUID().slice(0, 8).toUpperCase();
      const { data: settings } = await admin.from("platform_settings").select("platform_fee_pct").eq("id", 1).maybeSingle();
      const feePct = Math.min(30, Math.max(0, Number(settings?.platform_fee_pct ?? 4)));
      const platformFee = Number((amount * feePct / 100).toFixed(2));
      const creatorNet = Number((amount - platformFee).toFixed(2));

      const { data: order, error: orderError } = await admin.from("orders").insert({
        id: crypto.randomUUID(),
        buyer_id: user.id,
        buyer_email: user.email || "",
        buyer_name: String(body?.buyer_name || user.user_metadata?.full_name || user.email || "Customer").slice(0, 120),
        buyer_phone: "",
        creator_id: product.creator_id,
        product_id: product.id,
        affiliate_code: affiliateCode,
        subtotal: amount,
        discount_amount: 0,
        total_amount: amount,
        currency: product.currency || "NGN",
        status: "pending",
        reference,
      }).select("id,reference,total_amount,currency").single();
      if (orderError) throw orderError;

      const { error: transactionError } = await admin.from("transactions").insert({
        user_id: user.id,
        type: "purchase",
        provider: "flutterwave",
        description: "Purchase: " + product.title,
        metadata: { order_id: order.id, product_id: product.id },
        order_id: order.id,
        creator_id: product.creator_id,
        reference,
        gateway: "flutterwave",
        amount,
        platform_fee: platformFee,
        creator_net: creatorNet,
        currency: product.currency || "NGN",
        status: "pending",
        gateway_response: "Awaiting Flutterwave checkout",
      });
      if (transactionError) {
        await admin.from("orders").update({ status: "failed" }).eq("id", order.id);
        throw transactionError;
      }

      const requestOrigin = req.headers.get("origin") || "";
      let callbackUrl: URL;
      try {
        callbackUrl = new URL(String(body?.callback_url || requestOrigin));
      } catch {
        return json({ error: "Invalid checkout return URL." }, 400);
      }
      if (!requestOrigin || callbackUrl.origin !== requestOrigin) {
        return json({ error: "Checkout return URL must use the Kavora website origin." }, 400);
      }
      const paymentResponse = await fetch("https://api.flutterwave.com/v3/payments", {
        method: "POST",
        headers: {
          Authorization: "Bearer " + flutterwaveSecret,
          "Content-Type": "application/json",
          Accept: "application/json",
        },
        body: JSON.stringify({
          tx_ref: reference,
          amount,
          currency: product.currency || "NGN",
          redirect_url: callbackUrl.toString(),
          customer: {
            email: user.email,
            name: String(body?.buyer_name || user.user_metadata?.full_name || user.email || "Customer"),
          },
          customizations: {
            title: "Kavora Marketplace",
            description: product.title,
          },
          meta: { order_id: order.id, product_id: product.id },
        }),
      });
      const paymentJson = await paymentResponse.json().catch(() => ({}));
      if (!paymentResponse.ok || paymentJson.status !== "success" || !paymentJson.data?.link) {
        await admin.from("orders").update({ status: "failed" }).eq("id", order.id);
        await admin.from("transactions").update({
          status: "failed",
          gateway_response: String(paymentJson.message || "Flutterwave initialization failed").slice(0, 500),
        }).eq("reference", reference);
        return json({ error: paymentJson.message || "Flutterwave could not start checkout." }, 502);
      }

      return json({ authorization_url: paymentJson.data.link, reference, order_id: order.id });
    }

    if (action === "verify") {
      const reference = String(body?.reference || "").trim();
      if (!reference) return json({ error: "Payment reference is required." }, 400);

      const { data: order, error: orderError } = await admin
        .from("orders")
        .select("*")
        .eq("reference", reference)
        .eq("buyer_id", user.id)
        .maybeSingle();
      if (orderError) throw orderError;
      if (!order) return json({ error: "Order not found for this account." }, 404);
      if (order.status === "paid") return json({ verified: true, status: "paid", reference });

      const verifyResponse = await fetch(
        "https://api.flutterwave.com/v3/transactions/verify_by_reference?tx_ref=" + encodeURIComponent(reference),
        { headers: { Authorization: "Bearer " + flutterwaveSecret, Accept: "application/json" } },
      );
      const verifyJson = await verifyResponse.json().catch(() => ({}));
      const tx = verifyJson.data;
      if (!verifyResponse.ok || verifyJson.status !== "success" || !tx) {
        return json({ verified: false, status: "pending", message: "Flutterwave has not confirmed this payment yet." });
      }
      if (
        tx.status !== "successful" ||
        tx.tx_ref !== reference ||
        Number(tx.amount) < Number(order.total_amount) ||
        String(tx.currency || "").toUpperCase() !== String(order.currency || "").toUpperCase()
      ) {
        return json({ verified: false, status: "pending", message: "The payment is not yet confirmed for the exact order amount and currency." });
      }

      const { data: paidOrder, error: paidError } = await admin
        .from("orders")
        .update({ status: "paid" })
        .eq("id", order.id)
        .eq("status", "pending")
        .select("*")
        .maybeSingle();
      if (paidError) throw paidError;

      if (paidOrder) {
        await admin.from("transactions").update({
          status: "success",
          payment_method: tx.payment_type || "unknown",
          gateway_response: String(tx.processor_response || "Flutterwave payment verified").slice(0, 500),
          verified_at: new Date().toISOString(),
        }).eq("reference", reference);

        const { data: product } = await admin.from("products").select("id,title,product_type,affiliate_enabled,affiliate_commission_pct,creator_id").eq("id", order.product_id).maybeSingle();
        if (product) {
          await admin.from("products").update({ sales_count: Number((await admin.from("products").select("sales_count").eq("id", product.id).single()).data?.sales_count || 0) + 1 }).eq("id", product.id);

          if (order.affiliate_code && product.affiliate_enabled) {
            const { data: affiliate } = await admin.from("affiliates").select("id,user_id").eq("affiliate_code", order.affiliate_code).eq("status", "approved").maybeSingle();
            if (affiliate && affiliate.user_id !== order.buyer_id) {
              const { data: existingCommission } = await admin.from("commissions").select("id").eq("order_id", order.id).maybeSingle();
              if (!existingCommission) {
                const commissionAmount = Number((Number(order.total_amount) * Number(product.affiliate_commission_pct || 0) / 100).toFixed(2));
                if (commissionAmount > 0) {
                  await admin.from("commissions").insert({
                    affiliate_id: affiliate.id,
                    order_id: order.id,
                    product_id: product.id,
                    amount: commissionAmount,
                    currency: order.currency,
                    status: "pending",
                  });
                }
              }
            }
          }

          if (product.product_type === "course" && order.buyer_id) {
            await admin.from("enrollments").upsert(
              { user_id: order.buyer_id, product_id: product.id, order_id: order.id },
              { onConflict: "user_id,product_id", ignoreDuplicates: true },
            );
          }
        }

        await admin.from("notifications").insert({
          user_id: order.creator_id,
          title: "New verified sale",
          message: "A customer purchased " + (product?.title || "your product") + " through Flutterwave. Reference: " + reference,
        });
      } else {
        const { data: currentOrder } = await admin.from("orders").select("status").eq("id", order.id).single();
        if (currentOrder?.status !== "paid") return json({ verified: false, status: currentOrder?.status || "pending" });
      }

      return json({ verified: true, status: "paid", reference });
    }

    return json({ error: "Unknown payment action." }, 400);
  } catch (error) {
    console.error("Kavora payment function error:", error?.message || error);
    return json({ error: error?.message || "Kavora payment service failed." }, 500);
  }
});
