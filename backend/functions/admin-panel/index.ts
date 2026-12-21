// RITA (ریتا) — Edge Function: admin-panel
// Strictly role-verified administration API.
// PRIVACY GUARANTEE: NEVER exposes private messages, calls, OTPs, passwords, or private contact lists.

import { serve } from "https://deno.land/std@0.224.0/http/server.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Content-Type": "application/json; charset=utf-8",
};

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: CORS_HEADERS });
}

serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: CORS_HEADERS });
  if (req.method !== "POST") return json({ error: "روش درخواست نامعتبر است." }, 405);

  const supabase = createClient(
    Deno.env.get("ARIANET_BAAS_URL") ?? "",
    Deno.env.get("ARIANET_BAAS_SERVICE_ROLE_KEY") ?? "",
    { auth: { persistSession: false } },
  );

  const token = (req.headers.get("Authorization") ?? "").replace(/^Bearer\s+/i, "");
  const { data: authData } = await supabase.auth.getUser(token);
  const adminId = authData?.user?.id;
  if (!adminId) return json({ error: "احراز هویت مدیر الزامی است." }, 401);

  const { data: roleRow } = await supabase
    .from("user_roles")
    .select("role")
    .eq("user_id", adminId)
    .maybeSingle();

  if (roleRow?.role !== "main_admin") {
    return json({ error: "شما مجوز دسترسی به پنل مدیریت را ندارید." }, 403);
  }

  const body = await req.json().catch(() => ({}));
  const action = String(body.action ?? "stats");

  if (action === "stats") {
    const [totalUsers, activeUsers, suspendedUsers, pendingReports, totalAnnouncements] = await Promise.all([
      supabase.from("users").select("id", { count: "exact", head: true }),
      supabase.from("users").select("id", { count: "exact", head: true }).eq("status", "active"),
      supabase.from("users").select("id", { count: "exact", head: true }).eq("status", "suspended"),
      supabase.from("user_reports").select("id", { count: "exact", head: true }).eq("status", "pending"),
      supabase.from("announcements").select("id", { count: "exact", head: true }),
    ]);

    return json({
      total_users: totalUsers.count ?? 0,
      active_users: activeUsers.count ?? 0,
      suspended_users: suspendedUsers.count ?? 0,
      pending_reports: pendingReports.count ?? 0,
      total_announcements: totalAnnouncements.count ?? 0,
    });
  }

  if (action === "list_users") {
    const query = String(body.query ?? "").trim();
    const { data: users } = await supabase
      .from("users")
      .select("id, status, created_at, user_profiles(display_name)")
      .order("created_at", { ascending: false })
      .limit(50);

    const filtered = (users ?? []).filter((u: any) => {
      if (!query) return true;
      const name = String(u.user_profiles?.display_name ?? "");
      return name.includes(query) || String(u.id).includes(query);
    });

    return json({
      users: filtered.map((u: any) => ({
        user_id: u.id,
        display_name: u.user_profiles?.display_name ?? "کاربر ریتا",
        status: u.status,
        created_at: u.created_at,
      })),
    });
  }

  if (action === "set_user_status") {
    const targetId = String(body.target_user_id ?? "");
    const status = String(body.status ?? "");
    if (!targetId || !["active", "suspended"].includes(status)) {
      return json({ error: "پارامترها نامعتبر هستند." }, 400);
    }
    if (targetId === adminId) return json({ error: "مدیر نمی‌تواند حساب خود را مسدود کند." }, 400);

    await supabase.from("users").update({ status, updated_at: new Date().toISOString() }).eq("id", targetId);
    await supabase.from("admin_audit_logs").insert({
      admin_user_id: adminId,
      action: status === "suspended" ? "user_suspended" : "user_restored",
      target_user_id: targetId,
    });
    return json({ ok: true });
  }

  if (action === "list_reports") {
    const { data: reports } = await supabase
      .from("user_reports")
      .select("id, reporter_id, reported_user_id, reason, details, status, created_at")
      .order("created_at", { ascending: false })
      .limit(50);
    return json({ reports: reports ?? [] });
  }

  if (action === "resolve_report") {
    const reportId = String(body.report_id ?? "");
    const status = String(body.status ?? "resolved");
    if (!["reviewing", "resolved", "dismissed"].includes(status)) {
      return json({ error: "وضعیت گزارش نامعتبر است." }, 400);
    }
    await supabase
      .from("user_reports")
      .update({ status, resolved_at: status === "resolved" || status === "dismissed" ? new Date().toISOString() : null })
      .eq("id", reportId);
    await supabase.from("admin_audit_logs").insert({
      admin_user_id: adminId,
      action: "report_updated",
      metadata: { report_id: reportId, status },
    });
    return json({ ok: true });
  }

  if (action === "publish_announcement") {
    const title = String(body.title ?? "").trim();
    const text = String(body.body ?? "").trim();
    if (title.length < 3 || text.length < 5) {
      return json({ error: "عنوان و متن اطلاعیه الزامی است." }, 400);
    }
    const { data: created } = await supabase
      .from("announcements")
      .insert({ title, body: text, created_by: adminId })
      .select("*")
      .single();
    await supabase.from("admin_audit_logs").insert({
      admin_user_id: adminId,
      action: "announcement_published",
      metadata: { announcement_id: created?.id, title },
    });
    return json({ ok: true, announcement: created });
  }

  if (action === "audit_logs") {
    const { data: logs } = await supabase
      .from("admin_audit_logs")
      .select("id, action, target_user_id, metadata, created_at")
      .order("created_at", { ascending: false })
      .limit(100);
    return json({ logs: logs ?? [] });
  }

  return json({ error: "عملیات پشتیبانی نمی‌شود." }, 400);
});
