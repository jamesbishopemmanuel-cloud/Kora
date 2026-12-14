// Supabase Edge Function: init-payment
// Initializes a Flutterwave standard payment transaction.
// Required Supabase Secrets: SUPABASE_URL, SUPABASE_SERVICE_ROLE_KEY, FLUTTERWAVE_SECRET_KEY

import { serve } from "https://deno.land/std@0.177.0/http/server.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

serve(async (req) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }

  try {
    const authHeader = req.headers.get("Authorization") ?? "";
    const supabase = createClient(
      Deno.env.get("SUPABASE_URL") ?? "",
      Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "",
    );

    const token = authHeader.replace("Bearer ", "");
    const { data: userData, error: userErr } = await supabase.auth.getUser(token);
    if (userErr || !userData?.user) {
      return new Response(JSON.stringify({ error: "Unauthorized" }), {
        status: 401,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const body = await req.json();
    const { product_id, upsell_product_id, coupon_code, affiliate_code, buyer_name, buyer_email, buyer_phone, callback_url } = body;

    const { data: product, error: prodErr } = await supabase
      .from("products")
      .select("*")
      .eq("id", product_id)
      .eq("status", "published")
      .single();

    if (prodErr || !product) {
      return new Response(JSON.stringify({ error: "Product not found or unavailable" }), {
        status: 404,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    let subtotal = Number(product.price);
    if (upsell_product_id) {
      const { data: upsell } = await supabase
        .from("products")
        .select("price,currency")
        .eq("id", upsell_product_id)
        .eq("status", "published")
        .single();
      if (upsell && upsell.currency === product.currency) {
        subtotal += Number(upsell.price);
      }
    }

    let discountAmount = 0;
    if (coupon_code) {
      const { data: coupon } = await supabase
        .from("coupons")
        .select("*")
        .eq("creator_id", product.creator_id)
        .eq("code", coupon_code.trim().toUpperCase())
        .eq("is_active", true)
        .single();

      if (coupon && coupon.used_count < coupon.max_uses) {
        discountAmount =
          coupon.discount_type === "percent"
            ? Number(((subtotal * Number(coupon.discount_value)) / 100).toFixed(2))
            : Math.min(subtotal, Number(coupon.discount_value));
      }
    }

    const totalAmount = Math.max(0, Number((subtotal - discountAmount).toFixed(2)));
    const reference = `KORA-FLW-${Date.now()}-${crypto.randomUUID().slice(0, 8).toUpperCase()}`;

    const { data: order, error: orderErr } = await supabase
      .from("orders")
      .insert({
        buyer_id: userData.user.id,
        buyer_email: buyer_email || userData.user.email,
        buyer_name: buyer_name || "Customer",
        buyer_phone: buyer_phone || "",
        creator_id: product.creator_id,
        product_id: product.id,
        upsell_product_id: upsell_product_id || null,
        coupon_code: coupon_code ? coupon_code.trim().toUpperCase() : null,
        affiliate_code: affiliate_code || null,
        subtotal,
        discount_amount: discountAmount,
        total_amount: totalAmount,
        currency: product.currency,
        status: "pending",
        reference,
      })
      .select()
      .single();

    if (orderErr || !order) {
      throw new Error(orderErr?.message ?? "Failed to create order");
    }

    const { data: settings } = await supabase.from("platform_settings").select("platform_fee_pct").eq("id", 1).single();
    const feePct = Number(settings?.platform_fee_pct ?? 4.0);
    const platformFee = Number(((totalAmount * feePct) / 100).toFixed(2));
    const creatorNet = Number((totalAmount - platformFee).toFixed(2));

    await supabase.from("transactions").insert({
      order_id: order.id,
      creator_id: product.creator_id,
      reference,
      gateway: "flutterwave",
      amount: totalAmount,
      platform_fee: platformFee,
      creator_net: creatorNet,
      currency: product.currency,
      status: "pending",
    });

    const flwSecret = Deno.env.get("FLUTTERWAVE_SECRET_KEY");
    if (!flwSecret) {
      return new Response(JSON.stringify({ error: "FLUTTERWAVE_SECRET_KEY is not configured on Supabase Edge Functions." }), {
        status: 500,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const flwRes = await fetch("https://api.flutterwave.com/v3/payments", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${flwSecret}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        tx_ref: reference,
        amount: totalAmount,
        currency: product.currency,
        redirect_url: callback_url || `kora://pay/callback?reference=${reference}`,
        customer: {
          email: order.buyer_email,
          name: order.buyer_name,
          phonenumber: order.buyer_phone,
        },
        customizations: {
          title: "Kora Creator Store",
          description: product.title,
          logo: "https://kora.app/logo.png",
        },
        meta: {
          order_id: order.id,
          product_id: product.id,
        },
      }),
    });

    const flwData = await flwRes.json();
    if (!flwRes.ok || flwData.status !== "success") {
      return new Response(JSON.stringify({ error: flwData.message || "Flutterwave initialization failed" }), {
        status: 400,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    return new Response(
      JSON.stringify({
        reference,
        order_id: order.id,
        authorization_url: flwData.data.link,
      }),
      { status: 200, headers: { ...corsHeaders, "Content-Type": "application/json" } },
    );
  } catch (err) {
    return new Response(JSON.stringify({ error: String(err) }), {
      status: 500,
      headers: { ...corsHeaders, "Content-Type": "application/json" },
    });
  }
});
