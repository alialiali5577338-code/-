// RITA (ریتا) — Edge Function: contact-match
// Privacy-preserving contact discovery:
// Accepts SHA-256 hashes of normalized E.164 phone numbers.
// NEVER stores the caller's address book and NEVER exposes the full user database.

import { serve } from "https://deno.land/std@0.224.0/http/server.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Content-Type": "application/json; charset=utf-8",
};

const MAX_HASHES_PER_BATCH = 500;

serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: CORS_HEADERS });
  if (req.method !== "POST") return new Response(JSON.stringify({ error: "Method not allowed" }), { status: 405, headers: CORS_HEADERS });

  const baasUrl = Deno.env.get("ARIANET_BAAS_URL") ?? "";
  const serviceKey = Deno.env.get("ARIANET_BAAS_SERVICE_ROLE_KEY") ?? "";
  const supabase = createClient(baasUrl, serviceKey, { auth: { persistSession: false } });

  const token = (req.headers.get("Authorization") ?? "").replace(/^Bearer\s+/i, "");
  if (!token) return new Response(JSON.stringify({ error: "ابتدا وارد حساب شوید." }), { status: 401, headers: CORS_HEADERS });

  const { data: callerAuth } = await supabase.auth.getUser(token);
  const callerId = callerAuth?.user?.id;
  if (!callerId) return new Response(JSON.stringify({ error: "نشست نامعتبر است." }), { status: 401, headers: CORS_HEADERS });

  const body = await req.json().catch(() => ({}));
  const hashes: string[] = Array.isArray(body.phone_hashes)
    ? body.phone_hashes
        .map((h: unknown) => String(h).toLowerCase())
        .filter((h: string) => /^[a-f0-9]{64}$/.test(h))
        .slice(0, MAX_HASHES_PER_BATCH)
    : [];

  if (hashes.length === 0) {
    return new Response(JSON.stringify({ matches: [] }), { status: 200, headers: CORS_HEADERS });
  }

  // Match ONLY verified active users whose discovery setting is enabled
  const { data: users } = await supabase
    .from("users")
    .select("id, phone_hash")
    .in("phone_hash", hashes)
    .eq("is_phone_verified", true)
    .eq("status", "active")
    .neq("id", callerId);

  if (!users || users.length === 0) {
    return new Response(JSON.stringify({ matches: [] }), { status: 200, headers: CORS_HEADERS });
  }

  const candidateIds = users.map((u) => u.id);

  // Exclude users who disabled contact discovery
  const { data: settings } = await supabase
    .from("contact_discovery_settings")
    .select("user_id, allow_contact_discovery, show_online_status, show_last_seen")
    .in("user_id", candidateIds);

  const settingsMap = new Map((settings ?? []).map((s) => [s.user_id, s]));

  // Exclude blocked relationships in either direction
  const { data: blocks } = await supabase
    .from("user_blocks")
    .select("blocker_id, blocked_id")
    .or(`blocker_id.eq.${callerId},blocked_id.eq.${callerId}`);

  const blockedSet = new Set(
    (blocks ?? []).map((b) => (b.blocker_id === callerId ? b.blocked_id : b.blocker_id)),
  );

  const allowedIds = users
    .map((u) => u.id)
    .filter((id) => !blockedSet.has(id) && (settingsMap.get(id)?.allow_contact_discovery ?? true));

  if (allowedIds.length === 0) {
    return new Response(JSON.stringify({ matches: [] }), { status: 200, headers: CORS_HEADERS });
  }

  const { data: profiles } = await supabase
    .from("user_profiles")
    .select("user_id, display_name, bio, avatar_url, is_online, last_seen_at")
    .in("user_id", allowedIds);

  const hashByUser = new Map(users.map((u) => [u.id, u.phone_hash]));
  const matches = (profiles ?? []).map((p) => {
    const pref = settingsMap.get(p.user_id);
    return {
      user_id: p.user_id,
      phone_hash: hashByUser.get(p.user_id),
      display_name: p.display_name,
      bio: p.bio,
      avatar_url: p.avatar_url,
      is_online: pref?.show_online_status ? p.is_online : false,
      last_seen_at: pref?.show_last_seen ? p.last_seen_at : null,
    };
  });

  return new Response(JSON.stringify({ matches }), { status: 200, headers: CORS_HEADERS });
});
