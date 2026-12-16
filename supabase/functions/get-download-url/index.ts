// Supabase Edge Function: get-download-url
// Validates the Appwrite user session and a paid marketplace order, then creates
// a permanent Appwrite file token (no expiry). The token URL is a bearer link:
// anyone who receives it can download the file. The Appwrite API key exists only as an Edge
// Function secret and is never shipped in the Android APK.

import { serve } from "https://deno.land/std@0.177.0/http/server.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type, x-appwrite-session",
};

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });

serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });

  try {
    const endpoint = (Deno.env.get("APPWRITE_ENDPOINT") ?? "").replace(/\/$/, "");
    const projectId = Deno.env.get("APPWRITE_PROJECT_ID") ?? "";
    const apiKey = Deno.env.get("APPWRITE_API_KEY") ?? "";
    const session = req.headers.get("X-Appwrite-Session") ?? "";

    if (!endpoint || !projectId || !apiKey || !session) {
      return json({ error: "Appwrite download service is not configured or the session is missing." }, 500);
    }

    const accountRes = await fetch(`${endpoint}/account`, {
      headers: { "X-Appwrite-Project": projectId, "X-Appwrite-Session": session },
    });
    if (!accountRes.ok) return json({ error: "Your Appwrite session is invalid. Sign in again." }, 401);
    const account = await accountRes.json();
    const userId = String(account.$id ?? "");
    if (!userId) return json({ error: "Unable to identify the signed-in account." }, 401);

    const supabase = createClient(
      Deno.env.get("SUPABASE_URL") ?? "",
      Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "",
    );

    const { product_id } = await req.json();
    if (!product_id) return json({ error: "Missing product ID." }, 400);

    const { data: product, error: productError } = await supabase
      .from("products")
      .select("id,creator_id,asset_path,asset_file_name")
      .eq("id", product_id)
      .single();

    if (productError || !product?.asset_path) {
      return json({ error: "No digital file is attached to this product." }, 404);
    }

    const { data: order } = await supabase
      .from("orders")
      .select("id")
      .eq("buyer_id", userId)
      .eq("product_id", product_id)
      .eq("status", "paid")
      .limit(1)
      .maybeSingle();

    if (!order && product.creator_id !== userId) {
      return json({ error: "Verified purchase required to access this file." }, 403);
    }

    const match = String(product.asset_path).match(/^appwrite:\/\/digital-assets\/([A-Za-z0-9._-]+)$/);
    if (!match) return json({ error: "This product file has not been migrated to Appwrite Storage." }, 409);
    const fileId = match[1];
    // All Kora file categories share the existing Appwrite bucket to fit the current plan.\n    const bucketId = "avatars";
    const tokenRes = await fetch(`${endpoint}/storage/buckets/${bucketId}/files/${fileId}/tokens`, {
      method: "POST",
      headers: {
        "X-Appwrite-Project": projectId,
        "X-Appwrite-Key": apiKey,
        "Content-Type": "application/json",
      },
      // Omitting "expire" creates a token that does not expire.
      body: JSON.stringify({}),
    });
    const tokenBody = await tokenRes.json().catch(() => ({}));
    if (!tokenRes.ok || !tokenBody.secret) {
      return json({ error: tokenBody.message ?? "Unable to create a secure Appwrite download token." }, 502);
    }

    const downloadUrl = `${endpoint}/storage/buckets/${bucketId}/files/${fileId}/download?project=${encodeURIComponent(projectId)}&token=${encodeURIComponent(tokenBody.secret)}`;
    return json({ download_url: downloadUrl, file_name: product.asset_file_name ?? null, access: "permanent" });
  } catch (err) {
    return json({ error: String(err) }, 500);
  }
});
