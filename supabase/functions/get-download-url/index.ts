// Supabase Edge Function: get-download-url
// Issues a short-lived signed URL ONLY if the authenticated user has a verified 'paid' order for the product.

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

    const { product_id } = await req.json();
    const { data: order } = await supabase
      .from("orders")
      .select("id")
      .eq("buyer_id", userData.user.id)
      .eq("product_id", product_id)
      .eq("status", "paid")
      .limit(1)
      .maybeSingle();

    const { data: product } = await supabase
      .from("products")
      .select("creator_id,asset_path,asset_file_name")
      .eq("id", product_id)
      .single();

    if (!product?.asset_path) {
      return new Response(JSON.stringify({ error: "No digital file attached to this product" }), {
        status: 404,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    if (!order && product.creator_id !== userData.user.id) {
      return new Response(JSON.stringify({ error: "Verified purchase required to access this file" }), {
        status: 403,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const { data: signed, error: signErr } = await supabase.storage
      .from("digital-assets")
      .createSignedUrl(product.asset_path, 3600);

    if (signErr || !signed?.signedUrl) {
      return new Response(JSON.stringify({ error: signErr?.message ?? "Unable to generate download link" }), {
        status: 500,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    return new Response(
      JSON.stringify({ download_url: signed.signedUrl, file_name: product.asset_file_name }),
      { status: 200, headers: { ...corsHeaders, "Content-Type": "application/json" } },
    );
  } catch (err) {
    return new Response(JSON.stringify({ error: String(err) }), {
      status: 500,
      headers: { ...corsHeaders, "Content-Type": "application/json" },
    });
  }
});
