// Supabase Edge Function: verify-payment
// Verifies a Flutterwave transaction server-side and marks order paid.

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

    const { reference } = await req.json();
    if (!reference) {
      return new Response(JSON.stringify({ error: "Missing transaction reference" }), {
        status: 400,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const flwSecret = Deno.env.get("FLUTTERWAVE_SECRET_KEY");
    if (!flwSecret) {
      return new Response(JSON.stringify({ error: "FLUTTERWAVE_SECRET_KEY not configured" }), {
        status: 500,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const verifyRes = await fetch(`https://api.flutterwave.com/v3/transactions?tx_ref=${encodeURIComponent(reference)}&status=successful`, {
      headers: { Authorization: `Bearer ${flwSecret}` },
    });
    const verifyJson = await verifyRes.json();

    const txData = verifyJson.data?.[0];
    if (!verifyRes.ok || verifyJson.status !== "success" || !txData) {
      return new Response(
        JSON.stringify({
          verified: false,
          status: "pending",
          message: "Payment not verified yet on Flutterwave",
        }),
        { status: 200, headers: { ...corsHeaders, "Content-Type": "application/json" } },
      );
    }

    const { data: order } = await supabase.from("orders").select("*").eq("reference", reference).single();
    if (!order) {
      return new Response(JSON.stringify({ error: "Order not found" }), {
        status: 404,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    if (Number(txData.amount) < Number(order.total_amount)) {
      return new Response(JSON.stringify({ verified: false, message: "Paid amount mismatch" }), {
        status: 400,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    if (order.status !== "paid") {
      await supabase.from("orders").update({ status: "paid" }).eq("id", order.id);
      await supabase
        .from("transactions")
        .update({
          status: "success",
          payment_method: txData.payment_type ?? "card",
          gateway_response: txData.processor_response ?? "Approved",
          verified_at: new Date().toISOString(),
        })
        .eq("reference", reference);

      const { data: product } = await supabase.from("products").select("*").eq("id", order.product_id).single();
      if (product) {
        await supabase.from("products").update({ sales_count: (product.sales_count || 0) + 1 }).eq("id", product.id);

        if (product.product_type === "course" && order.buyer_id) {
          await supabase
            .from("enrollments")
            .upsert({ user_id: order.buyer_id, product_id: product.id, order_id: order.id }, { onConflict: "user_id,product_id" });
        }
        if (product.product_type === "subscription" && order.buyer_id) {
          const nextBilling = new Date();
          nextBilling.setMonth(nextBilling.getMonth() + (product.billing_interval === "yearly" ? 12 : 1));
          await supabase.from("subscriptions").insert({
            user_id: order.buyer_id,
            product_id: product.id,
            creator_id: product.creator_id,
            status: "active",
            currency: order.currency,
            amount: order.total_amount,
            next_billing_at: nextBilling.toISOString(),
          });
        }
        if (order.affiliate_code && product.affiliate_enabled) {
          const { data: affiliate } = await supabase
            .from("affiliates")
            .select("id")
            .eq("affiliate_code", order.affiliate_code)
            .eq("status", "approved")
            .single();
          if (affiliate) {
            const commissionAmt = Number(((Number(order.total_amount) * Number(product.affiliate_commission_pct)) / 100).toFixed(2));
            await supabase.from("commissions").insert({
              affiliate_id: affiliate.id,
              order_id: order.id,
              product_id: product.id,
              amount: commissionAmt,
              currency: order.currency,
              status: "pending",
            });
          }
        }
      }

      await supabase.from("notifications").insert({
        user_id: order.creator_id,
        title: "New verified sale via Flutterwave!",
        message: `${order.buyer_name} purchased for ${order.currency} ${order.total_amount} (Ref: ${reference}).`,
      });
    }

    const { data: prodAsset } = await supabase.from("products").select("asset_path,asset_file_name").eq("id", order.product_id).single();
    let downloadUrl: string | null = null;
    if (prodAsset?.asset_path) {
      const { data: signed } = await supabase.storage.from("digital-assets").createSignedUrl(prodAsset.asset_path, 3600);
      downloadUrl = signed?.signedUrl ?? null;
    }

    return new Response(
      JSON.stringify({
        verified: true,
        status: "paid",
        reference,
        download_url: downloadUrl,
        file_name: prodAsset?.asset_file_name ?? null,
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
