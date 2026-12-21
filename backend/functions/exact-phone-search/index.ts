// RITA (ریتا) — Edge Function: exact-phone-search
// Rate-limited exact international phone number lookup respecting privacy & block lists.

import { serve } from "https://deno.land/std@0.224.0/http/server.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Content-Type": "application/json; charset=utf-8",
};

const SEARCHES_PER_MINUTE = 10;

async function sha256Hex(input: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(input));
  return Array.from(new Uint8Array(digest)).map((b) => b.toString(16).padStart(2, "0")).join("");
}

serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: CORS_HEADERS });
  if (req.method !== "POST") return new Response(JSON.stringify({ error: "Method not allowed" }), { status: 405, headers: CORS_HEADERS });

  const supabase = createClient(
    Deno.env.get("ARIANET_BAAS_URL") ?? "",
    Deno.env.get("ARIANET_BAAS_SERVICE_ROLE_KEY") ?? "",
    { auth: { persistSession: false } },
  );

  const token = (req.headers.get("Authorization") ?? "").replace(/^Bearer\s+/i, "");
  const { data: authData } = await supabase.auth.getUser(token);
  const callerId = authData?.user?.id;
  if (!callerId) return new Response(JSON.stringify({ error: "ابتدا وارد حساب شوید." }), { status: 401, headers: CORS_HEADERS });

  // Rate-limit exact lookup per user to prevent enumeration
  const bucketKey = `exact_search:${callerId}:${Math.floor(Date.now() / 60000)}`;
  const { data: rl } = await supabase
    .from("rate_limits")
    .select("hit_count")
    .eq("bucket_key", bucketKey)
    .maybeSingle();

  if (rl && rl.hit_count >= SEARCHES_PER_MINUTE) {
    return new Response(JSON.stringify({ error: "تعداد جستجو بیش از حد مجاز است. یک دقیقه صبر کنید." }), { status: 429, headers: CORS_HEADERS });
  }
  await supabase.from("rate_limits").upsert({ bucket_key: bucketKey, hit_count: (rl?.hit_count ?? 0) + 1 });

  const body = await req.json().catch(() => ({}));
  const phone = String(body.phone_e164 ?? "").replace(/[\s\-()]/g, "");
  if (!/^\+[1-9]\d{6,14}$/.test(phone)) {
    return new Response(JSON.stringify({ error: "شماره باید در قالب بین‌المللی باشد (مثال: +93700000000)." }), { status: 400, headers: CORS_HEADERS });
  }

  const hash = await sha256Hex(phone);
  const { data: target } = await supabase
    .from("users")
    .select("id")
    .eq("phone_hash", hash)
    .eq("is_phone_verified", true)
    .eq("status", "active")
    .neq("id", callerId)
    .maybeSingle();

  if (!target) return new Response(JSON.stringify({ result: null }), { status: 200, headers: CORS_HEADERS });

  const { data: pref } = await supabase
    .from("contact_discovery_settings")
    .select("allow_exact_phone_search, show_online_status, show_last_seen")
    .eq("user_id", target.id)
    .maybeSingle();

  if (pref && !pref.allow_exact_phone_search) {
    return new Response(JSON.stringify({ result: null }), { status: 200, headers: CORS_HEADERS });
  }

  const { data: blocked } = await supabase
    .from("user_blocks")
    .select("blocker_id")
    .or(`and(blocker_id.eq.${callerId},blocked_id.eq.${target.id}),and(blocker_id.eq.${target.id},blocked_id.eq.${callerId})`)
    .maybeSingle();
  if (blocked) return new Response(JSON.stringify({ result: null }), { status: 200, headers: CORS_HEADERS });

  const { data: profile } = await supabase
    .from("user_profiles")
    .select("user_id, display_name, bio, avatar_url, is_online, last_seen_at")
    .eq("user_id", target.id)
    .maybeSingle();

  return new Response(
    JSON.stringify({
      result: profile
        ? {
            user_id: profile.user_id,
            display_name: profile.display_name,
            bio: profile.bio,
            avatar_url: profile.avatar_url,
            is_online: pref?.show_online_status ? profile.is_online : false,
            last_seen_at: pref?.show_last_seen ? profile.last_seen_at : null,
          }
        : null,
    }),
    { status: 200, headers: CORS_HEADERS },
  );
});
