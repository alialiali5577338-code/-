// RITA (ریتا) — Edge Function: phone_otp_auth
// Replaces the Hello World example in Arianet BaaS.
// Do NOT modify, overwrite, or delete the unrelated `admin-create-user` function.
//
// NOTE: The Android client currently calls Arianet's live native Auth endpoints directly:
//   POST /auth/v1/otp    (sms_provider: "arianet" is enabled and live on project anheubxyoe0y14u5je9j)
//   POST /auth/v1/verify (type: "sms")
//
// Deploy this function if you want custom server-side OTP template routing via the official
// Arianet SMS API documented at https://docs.ariaservice.net:
//   POST https://api.ariaservice.net/sms/v1/verify/lookup
//
// Required Server-Side Secrets (Arianet Dashboard -> Edge Function Secrets):
//   ARIANET_BAAS_URL              (e.g. https://anheubxyoe0y14u5je9j.baas.arianet.app)
//   ARIANET_BAAS_ANON_KEY         (public publishable key)
//   ARIANET_BAAS_SERVICE_ROLE_KEY (server-side ONLY; never put in Android APK)
//   ARIANET_SMS_TOKEN             (Bearer token from Arianet SMS panel)
//   ARIANET_SMS_TEMPLATE          (approved OTP template name, e.g. "login")
//
// Exact SMS template configured on panel:
//   سلام، کد تأیید شما برای ورود به برنامه ریتا: {code}

import { serve } from "https://deno.land/std@0.224.0/http/server.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Content-Type": "application/json; charset=utf-8",
};

const ARIANET_SMS_VERIFY_URL = "https://api.ariaservice.net/sms/v1/verify/lookup";
const OTP_TTL_MS = 3 * 60 * 1000; // 3 minutes
const RESEND_COOLDOWN_MS = 60 * 1000; // 60 seconds
const MAX_ATTEMPTS = 5;
const MAX_HOURLY_REQUESTS = 5;

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: CORS_HEADERS });
}

async function sha256Hex(input: string): Promise<string> {
  const bytes = new TextEncoder().encode(input);
  const digest = await crypto.subtle.digest("SHA-256", bytes);
  return Array.from(new Uint8Array(digest)).map((b) => b.toString(16).padStart(2, "0")).join("");
}

function generateSecureOtp(): string {
  const arr = new Uint32Array(1);
  crypto.getRandomValues(arr);
  return String(100000 + (arr[0] % 900000));
}

function normalizeE164(raw: string): string | null {
  const cleaned = raw.replace(/[\s\-()]/g, "");
  if (/^\+[1-9]\d{6,14}$/.test(cleaned)) return cleaned;
  return null;
}

/** Formats E.164 for Arianet SMS receptor (Iran local 09... when applicable, otherwise E.164). */
function toArianetReceptor(e164: string): string {
  if (e164.startsWith("+98") && e164.length === 13) {
    return `0${e164.slice(3)}`;
  }
  return e164;
}

function randomSalt(): string {
  const bytes = new Uint8Array(16);
  crypto.getRandomValues(bytes);
  return Array.from(bytes).map((b) => b.toString(16).padStart(2, "0")).join("");
}

serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: CORS_HEADERS });
  if (req.method !== "POST") return json({ error: "روش درخواست نامعتبر است." }, 405);

  const baasUrl = (Deno.env.get("ARIANET_BAAS_URL") ?? "").replace(/\/+$/, "");
  const anonKey = Deno.env.get("ARIANET_BAAS_ANON_KEY") ?? "";
  const serviceKey = Deno.env.get("ARIANET_BAAS_SERVICE_ROLE_KEY") ?? "";
  const smsToken = Deno.env.get("ARIANET_SMS_TOKEN") ?? "";
  const smsTemplate = Deno.env.get("ARIANET_SMS_TEMPLATE") ?? "login";

  if (!baasUrl || !serviceKey) {
    return json({ error: "تنظیمات سرور Arianet کامل نیست (ARIANET_BAAS_URL / ARIANET_BAAS_SERVICE_ROLE_KEY)." }, 503);
  }

  const body = await req.json().catch(() => ({}));
  const action = String(body.action ?? "");
  const phone = normalizeE164(String(body.phone ?? ""));
  if (!phone) {
    return json({ error: "شماره تلفن بین‌المللی معتبر نیست (مثال: +989123456789 یا +93701234567)." }, 400);
  }

  // Prevent ordinary SMS OTP flow from touching the reserved administrator phone identifier
  const reservedAdminE164 = "+989107677699";
  if (phone === reservedAdminE164) {
    return json({ error: "این شماره به حساب مدیریت اختصاص دارد و ورود با پیامک OTP مجاز نیست." }, 403);
  }

  const adminClient = createClient(baasUrl, serviceKey, { auth: { persistSession: false } });

  if (action === "send_otp") {
    const purpose = ["register", "login", "verify_phone", "security"].includes(body.purpose)
      ? body.purpose
      : "login";

    // Option A: Custom OTP dispatch via official Arianet SMS API when ARIANET_SMS_TOKEN is configured
    if (!smsToken) {
      // Option B: Delegate directly to Arianet BaaS native Auth /auth/v1/otp (sms_provider: "arianet")
      if (!anonKey) {
        return json(
          { error: "برای ارسال پیامک، ARIANET_SMS_TOKEN یا ARIANET_BAAS_ANON_KEY باید در تنظیمات Edge Function تعریف شود." },
          503,
        );
      }
      const otpRes = await fetch(`${baasUrl}/auth/v1/otp`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "apikey": anonKey,
        },
        body: JSON.stringify({ phone, create_user: true }),
      });
      const otpData = await otpRes.json().catch(() => ({}));
      if (!otpRes.ok) {
        return json(
          { error: otpData.msg ?? otpData.error ?? "ارسال پیامک از طریق Arianet Auth ناموفق بود." },
          otpRes.status,
        );
      }
      return json({
        ok: true,
        provider: "arianet_auth_native",
        message: "کد تأیید پیامک شد.",
        expires_in_seconds: OTP_TTL_MS / 1000,
        resend_after_seconds: RESEND_COOLDOWN_MS / 1000,
      });
    }

    // Rate limiting & resend cooldown check
    const oneHourAgo = new Date(Date.now() - 60 * 60 * 1000).toISOString();
    const { data: recent } = await adminClient
      .from("phone_otp_challenges")
      .select("created_at")
      .eq("phone_e164", phone)
      .gte("created_at", oneHourAgo)
      .order("created_at", { ascending: false });

    if (recent && recent.length >= MAX_HOURLY_REQUESTS) {
      return json({ error: "تعداد درخواست پیامک بیش از حد مجاز است. یک ساعت دیگر تلاش کنید." }, 429);
    }
    if (recent && recent.length > 0) {
      const elapsed = Date.now() - new Date(recent[0].created_at).getTime();
      if (elapsed < RESEND_COOLDOWN_MS) {
        const waitSec = Math.ceil((RESEND_COOLDOWN_MS - elapsed) / 1000);
        return json({ error: `لطفاً ${waitSec} ثانیه دیگر دوباره تلاش کنید.`, retry_after_seconds: waitSec }, 429);
      }
    }

    const code = generateSecureOtp();
    const salt = randomSalt();
    const otpHash = await sha256Hex(`${salt}:${code}`);
    const expiresAt = new Date(Date.now() + OTP_TTL_MS).toISOString();

    const smsResponse = await fetch(ARIANET_SMS_VERIFY_URL, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "Authorization": `Bearer ${smsToken}`,
        "Idempotency-Key": crypto.randomUUID(),
      },
      body: JSON.stringify({
        receptor: toArianetReceptor(phone),
        template: smsTemplate,
        tokens: { code },
      }),
    });

    if (!smsResponse.ok) {
      return json({ error: "ارسال پیامک تأیید از طریق سرویس Arianet ناموفق بود." }, 502);
    }

    const { error: insertErr } = await adminClient.from("phone_otp_challenges").insert({
      phone_e164: phone,
      otp_hash: otpHash,
      otp_salt: salt,
      purpose,
      expires_at: expiresAt,
      max_attempts: MAX_ATTEMPTS,
    });
    if (insertErr) {
      return json({ error: "ذخیره چالش تأیید در پایگاه‌داده ناموفق بود. آیا backend/schema.sql اجرا شده است؟" }, 500);
    }

    return json({
      ok: true,
      provider: "arianet_sms_verify_lookup",
      message: "کد تأیید پیامک شد.",
      expires_in_seconds: OTP_TTL_MS / 1000,
      resend_after_seconds: RESEND_COOLDOWN_MS / 1000,
    });
  }

  if (action === "verify_otp") {
    const code = String(body.code ?? "").trim();
    if (!/^\d{6}$/.test(code)) {
      return json({ error: "کد تأیید باید ۶ رقم عددی باشد." }, 400);
    }

    // If ARIANET_SMS_TOKEN is not set, delegate verification to Arianet native /auth/v1/verify
    if (!smsToken) {
      if (!anonKey) {
        return json({ error: "ARIANET_BAAS_ANON_KEY در تنظیمات سرور تعریف نشده است." }, 503);
      }
      const verifyRes = await fetch(`${baasUrl}/auth/v1/verify`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "apikey": anonKey,
        },
        body: JSON.stringify({ phone, token: code, type: "sms" }),
      });
      const verifyData = await verifyRes.json().catch(() => ({}));
      if (!verifyRes.ok || !verifyData.access_token || !verifyData.user?.id) {
        return json(
          { error: verifyData.msg ?? verifyData.error ?? "کد تأیید نادرست یا منقضی شده است." },
          verifyRes.status || 400,
        );
      }
      const meta = verifyData.user.user_metadata ?? {};
      const displayName = String(meta.display_name ?? "").trim();
      const profileCompleted = Boolean(meta.profile_completed) || (displayName.length >= 2 && displayName !== "کاربر ریتا");
      return json({
        ok: true,
        access_token: verifyData.access_token,
        refresh_token: verifyData.refresh_token ?? "",
        user_id: verifyData.user.id,
        phone,
        role: meta.role ?? "user",
        display_name: displayName,
        profile_completed: profileCompleted,
      });
    }

    // Custom OTP verification against phone_otp_challenges
    const { data: challenge } = await adminClient
      .from("phone_otp_challenges")
      .select("*")
      .eq("phone_e164", phone)
      .is("consumed_at", null)
      .order("created_at", { ascending: false })
      .limit(1)
      .maybeSingle();

    if (!challenge) return json({ error: "کد تأیید فعالی یافت نشد. لطفاً کد جدید دریافت کنید." }, 400);
    if (new Date(challenge.expires_at).getTime() < Date.now()) {
      return json({ error: "کد تأیید منقضی شده است. لطفاً دوباره درخواست دهید." }, 400);
    }
    if (challenge.attempts >= challenge.max_attempts) {
      return json({ error: "تعداد تلاش‌های اشتباه بیش از حد مجاز است. کد جدید دریافت کنید." }, 429);
    }

    const candidateHash = await sha256Hex(`${challenge.otp_salt}:${code}`);
    if (candidateHash !== challenge.otp_hash) {
      await adminClient
        .from("phone_otp_challenges")
        .update({ attempts: challenge.attempts + 1 })
        .eq("id", challenge.id);
      return json({ error: "کد تأیید واردشده نادرست است." }, 400);
    }

    await adminClient
      .from("phone_otp_challenges")
      .update({ consumed_at: new Date().toISOString() })
      .eq("id", challenge.id);

    const phoneHash = await sha256Hex(phone);
    let { data: existingUser } = await adminClient
      .from("users")
      .select("id, status")
      .eq("phone_e164", phone)
      .maybeSingle();

    if (existingUser?.status === "suspended") {
      return json({ error: "این حساب کاربری مسدود شده است. با پشتیبانی ریتا تماس بگیرید." }, 403);
    }

    let userId = existingUser?.id;
    let isNewUser = false;
    if (!userId) {
      isNewUser = true;
      const { data: created, error: createErr } = await adminClient
        .from("users")
        .insert({ phone_e164: phone, phone_hash: phoneHash, is_phone_verified: true })
        .select("id")
        .single();
      if (createErr || !created) return json({ error: "خطا در ایجاد حساب کاربری." }, 500);
      userId = created.id;

      await adminClient.from("user_roles").insert({ user_id: userId, role: "user" });
      await adminClient.from("contact_discovery_settings").insert({ user_id: userId });
    }

    return json({
      ok: true,
      is_new_user: isNewUser,
      user_id: userId,
      phone,
      role: "user",
      profile_completed: !isNewUser,
      note: "For JWT bearer token issuance on custom OTP flow, remove ARIANET_SMS_TOKEN to use native Arianet /auth/v1/otp & /auth/v1/verify.",
    });
  }

  return json({ error: "عملیات درخواستی پشتیبانی نمی‌شود." }, 400);
});
