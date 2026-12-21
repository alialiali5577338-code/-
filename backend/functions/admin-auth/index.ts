// RITA (ریتا) — Edge Function: admin-auth
// Dedicated password-only authentication for the main administrator (default: 09107677699 / +989107677699).
// Does NOT require SMS OTP for initial setup or normal administrator login.
// SMS OTP verification IS required inside the authenticated admin panel when changing the admin phone number.
// - Never hardcodes or creates a default password.
// - Never grants administrator role from frontend phone-number comparison alone.
// - One-time setup_password locks permanently server-side once completed (`is_initialized = true`).
// - Reinstalling or updating the app never resets the password or initialization flag.
// - Password changes and phone-number changes are permitted ONLY for an authenticated `main_admin` session.
// - Do NOT modify `admin-create-user` or unrelated tables (`user_profiles`, `profiles`, `announcements`, `wallets`).
//
// Required Server-Side Secrets (Arianet Dashboard -> Edge Function Secrets):
//   ARIANET_BAAS_URL              (e.g. https://anheubxyoe0y14u5je9j.baas.arianet.app)
//   ARIANET_BAAS_ANON_KEY         (public publishable key — used for GoTrue /auth/v1/token)
//   ARIANET_BAAS_SERVICE_ROLE_KEY (server-side ONLY — NEVER place in Android APK)
//   ADMIN_PHONE_NUMBER            (optional initial override, defaults to "09107677699")
//   ARIANET_SMS_TOKEN             (required ONLY for SMS-verified admin phone number change)
//   ARIANET_SMS_TEMPLATE          (approved OTP template name, defaults to "login")

import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Content-Type": "application/json; charset=utf-8",
};

const ARIANET_SMS_VERIFY_URL = "https://api.ariaservice.net/sms/v1/verify/lookup";
const MAX_FAILED = 5;
const LOCK_DURATION_MS = 15 * 60 * 1000; // 15 minutes
const STATUS_RATE_LIMIT_MAX = 30;
const SETUP_RATE_LIMIT_MAX = 10;
const RATE_WINDOW_MS = 10 * 60 * 1000; // 10 minutes
const OTP_TTL_MS = 10 * 60 * 1000; // 10 minutes for admin phone verification
const RESEND_COOLDOWN_MS = 60 * 1000; // 60 seconds
const MAX_OTP_ATTEMPTS = 5;
const MAX_OTP_HOURLY_REQUESTS = 5;
const MIN_PASSWORD_LENGTH = 10;
const DEFAULT_ADMIN_PHONE = "09107677699";
const DEFAULT_ADMIN_PHONE_E164 = "+989107677699";

interface PhonePair {
  normalized: string;
  e164: string;
}

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: CORS_HEADERS });
}

function timingSafeEqual(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

function toLatinDigits(input: string): string {
  return input
    .replace(/[۰-۹]/g, (d) => String("۰۱۲۳۴۵۶۷۸۹".indexOf(d)))
    .replace(/[٠-٩]/g, (d) => String("٠١٢٣٤٥٦٧٨٩".indexOf(d)));
}

/** Consistently normalizes local or international (+98) variants of the default admin phone to 09107677699. */
function normalizeAdminPhone(raw: string): string {
  const cleaned = toLatinDigits(raw).replace(/[\s\-().]/g, "").trim();
  const variants = new Set([
    "+989107677699",
    "00989107677699",
    "989107677699",
    "+9809107677699",
    "009809107677699",
    "9809107677699",
    "9107677699",
    "09107677699",
  ]);
  if (variants.has(cleaned)) return DEFAULT_ADMIN_PHONE;
  return cleaned;
}

/**
 * Normalizes any valid Iranian (+98), Afghan (+93), or generic E.164 phone number into
 * a canonical local/display identifier plus strict E.164 form.
 */
function normalizePhonePair(raw: string): PhonePair | null {
  const cleaned = toLatinDigits(raw).replace(/[\s\-().]/g, "").trim();
  if (!cleaned) return null;

  // Iran mobile: 09xxxxxxxxx / 9xxxxxxxxx / +98(0)9xxxxxxxxx / 0098(0)9xxxxxxxxx / 98(0)9xxxxxxxxx
  const irMatch = cleaned.match(/^(?:\+98|0098|98)?0?(9\d{9})$/);
  if (irMatch) {
    const national = irMatch[1];
    return { normalized: `0${national}`, e164: `+98${national}` };
  }

  // Afghanistan mobile: 07xxxxxxxx / 7xxxxxxxx / +93(0)7xxxxxxxx / 0093(0)7xxxxxxxx / 93(0)7xxxxxxxx
  const afMatch = cleaned.match(/^(?:\+93|0093|93)?0?(7\d{8})$/);
  if (afMatch) {
    const national = afMatch[1];
    return { normalized: `0${national}`, e164: `+93${national}` };
  }

  // Generic strict international E.164
  const intl = cleaned.startsWith("00") ? `+${cleaned.slice(2)}` : cleaned;
  if (/^\+[1-9]\d{6,14}$/.test(intl)) {
    return { normalized: intl, e164: intl };
  }

  return null;
}

/** Formats E.164 for Arianet SMS receptor (Iran local 09... when applicable, otherwise E.164). */
function toArianetReceptor(e164: string): string {
  if (e164.startsWith("+98") && e164.length === 13) {
    return `0${e164.slice(3)}`;
  }
  return e164;
}

function generateSecureOtp(): string {
  const arr = new Uint32Array(1);
  crypto.getRandomValues(arr);
  return String(100000 + (arr[0] % 900000));
}

async function sha256Hex(input: string): Promise<string> {
  const bytes = new TextEncoder().encode(input);
  const digest = await crypto.subtle.digest("SHA-256", bytes);
  return Array.from(new Uint8Array(digest)).map((b) => b.toString(16).padStart(2, "0")).join("");
}

async function derivePasswordHash(password: string, saltHex: string): Promise<string> {
  const enc = new TextEncoder();
  const key = await crypto.subtle.importKey("raw", enc.encode(password), "PBKDF2", false, ["deriveBits"]);
  const salt = new Uint8Array(saltHex.match(/.{2}/g)!.map((h) => parseInt(h, 16)));
  const bits = await crypto.subtle.deriveBits(
    { name: "PBKDF2", salt, iterations: 120000, hash: "SHA-256" },
    key,
    256,
  );
  return Array.from(new Uint8Array(bits)).map((b) => b.toString(16).padStart(2, "0")).join("");
}

function randomSaltHex(): string {
  const bytes = new Uint8Array(16);
  crypto.getRandomValues(bytes);
  return Array.from(bytes).map((b) => b.toString(16).padStart(2, "0")).join("");
}

async function checkRateLimit(
  supabase: ReturnType<typeof createClient>,
  bucketKey: string,
  maxHits: number,
): Promise<boolean> {
  const now = Date.now();
  const { data: row } = await supabase
    .from("rate_limits")
    .select("window_start, hit_count")
    .eq("bucket_key", bucketKey)
    .maybeSingle();

  if (!row) {
    await supabase.from("rate_limits").insert({
      bucket_key: bucketKey,
      window_start: new Date(now).toISOString(),
      hit_count: 1,
    });
    return true;
  }

  const elapsed = now - new Date(row.window_start).getTime();
  if (elapsed > RATE_WINDOW_MS) {
    await supabase
      .from("rate_limits")
      .update({ window_start: new Date(now).toISOString(), hit_count: 1 })
      .eq("bucket_key", bucketKey);
    return true;
  }

  if (row.hit_count >= maxHits) {
    return false;
  }

  await supabase
    .from("rate_limits")
    .update({ hit_count: row.hit_count + 1 })
    .eq("bucket_key", bucketKey);
  return true;
}

async function issueGoTrueSession(
  baasUrl: string,
  anonKey: string,
  email: string,
  password: string,
): Promise<{ access_token: string; refresh_token: string } | null> {
  if (!anonKey) return null;
  const res = await fetch(`${baasUrl}/auth/v1/token?grant_type=password`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "apikey": anonKey,
    },
    body: JSON.stringify({ email, password }),
  });
  if (!res.ok) return null;
  const data = await res.json().catch(() => ({}));
  if (!data.access_token) return null;
  return {
    access_token: String(data.access_token),
    refresh_token: String(data.refresh_token ?? ""),
  };
}

function getInternalAdminEmail(phoneNormalized: string): string {
  const safe = phoneNormalized.replace(/[^0-9]/g, "") || "main";
  return `admin_${safe}@rita-internal.local`;
}

function getClientIpBucket(req: Request, prefix: string): string {
  const ip = req.headers.get("x-forwarded-for")?.split(",")[0]?.trim()
    ?? req.headers.get("cf-connecting-ip")
    ?? "unknown";
  return `${prefix}:${ip}`;
}

async function getActiveAdminCredential(supabase: ReturnType<typeof createClient>) {
  const { data } = await supabase
    .from("admin_credentials")
    .select("*")
    .eq("is_initialized", true)
    .order("initialized_at", { ascending: true })
    .limit(1)
    .maybeSingle();
  return data;
}

async function authenticateMainAdmin(
  req: Request,
  supabase: ReturnType<typeof createClient>,
): Promise<{ adminId: string; userMetadata: Record<string, unknown> } | { error: Response }> {
  const authHeader = req.headers.get("Authorization") ?? "";
  const token = authHeader.replace(/^Bearer\s+/i, "").trim();
  if (!token) {
    return { error: json({ error: "احراز هویت مدیر الزامی است." }, 401) };
  }

  const { data: authUser } = await supabase.auth.getUser(token);
  const adminId = authUser?.user?.id;
  if (!adminId) {
    return { error: json({ error: "نشست مدیر نامعتبر است." }, 401) };
  }

  const { data: roleRow } = await supabase
    .from("user_roles")
    .select("role")
    .eq("user_id", adminId)
    .maybeSingle();
  if (roleRow?.role !== "main_admin") {
    return { error: json({ error: "شما مجوز دسترسی به تنظیمات مدیر را ندارید." }, 403) };
  }

  return {
    adminId,
    userMetadata: (authUser.user.user_metadata ?? {}) as Record<string, unknown>,
  };
}

function matchesStoredAdminPhone(rawInput: string, storedNormalized: string): boolean {
  const direct = normalizeAdminPhone(rawInput);
  if (direct === storedNormalized) return true;
  const inputPair = normalizePhonePair(rawInput);
  const storedPair = normalizePhonePair(storedNormalized);
  if (inputPair && storedPair) {
    return inputPair.e164 === storedPair.e164;
  }
  return false;
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: CORS_HEADERS });
  if (req.method !== "POST") return json({ error: "روش درخواست نامعتبر است." }, 405);

  const baasUrl = (Deno.env.get("ARIANET_BAAS_URL") ?? "").replace(/\/+$/, "");
  const anonKey = Deno.env.get("ARIANET_BAAS_ANON_KEY") ?? "";
  const serviceKey = Deno.env.get("ARIANET_BAAS_SERVICE_ROLE_KEY") ?? "";
  const smsToken = Deno.env.get("ARIANET_SMS_TOKEN") ?? "";
  const smsTemplate = Deno.env.get("ARIANET_SMS_TEMPLATE") ?? "login";

  const envAdminPair = normalizePhonePair(Deno.env.get("ADMIN_PHONE_NUMBER") ?? DEFAULT_ADMIN_PHONE)
    ?? { normalized: DEFAULT_ADMIN_PHONE, e164: DEFAULT_ADMIN_PHONE_E164 };

  if (!baasUrl || !serviceKey) {
    return json({ error: "تنظیمات سرور Arianet ناقص است." }, 503);
  }

  const supabase = createClient(baasUrl, serviceKey, { auth: { persistSession: false } });
  const body = await req.json().catch(() => ({}));
  const action = String(body.action ?? "login");

  // --------------------------------------------------------------------------
  // 1. CHECK INITIALIZATION STATUS (read-only; never leaks secrets or hashes)
  // --------------------------------------------------------------------------
  if (action === "check_status") {
    const allowed = await checkRateLimit(supabase, getClientIpBucket(req, "admin_status"), STATUS_RATE_LIMIT_MAX);
    if (!allowed) {
      return json({ error: "تعداد درخواست‌ها بیش از حد مجاز است. لطفاً کمی بعد تلاش کنید." }, 429);
    }

    const rawPhone = String(body.phone ?? "");
    if (!rawPhone.trim()) {
      return json({ ok: true, is_admin_phone: false, is_initialized: false });
    }

    const activeCred = await getActiveAdminCredential(supabase);
    const activePhone = activeCred?.admin_phone_normalized ?? envAdminPair.normalized;

    if (!matchesStoredAdminPhone(rawPhone, activePhone)) {
      return json({ ok: true, is_admin_phone: false, is_initialized: false });
    }

    const isInitialized = Boolean(
      activeCred && (activeCred.is_initialized || (activeCred.password_hash && activeCred.password_hash.length > 0)),
    );
    return json({
      ok: true,
      is_admin_phone: true,
      is_initialized: isInitialized,
    });
  }

  // --------------------------------------------------------------------------
  // 2. ONE-TIME FIRST-TIME PASSWORD SETUP (permanently locked after success!)
  // --------------------------------------------------------------------------
  if (action === "setup_password") {
    const allowed = await checkRateLimit(supabase, getClientIpBucket(req, "admin_setup"), SETUP_RATE_LIMIT_MAX);
    if (!allowed) {
      return json({ error: "تعداد درخواست‌ها بیش از حد مجاز است. لطفاً بعداً تلاش کنید." }, 429);
    }

    const rawPhone = String(body.phone ?? "");
    const newPassword = String(body.new_password ?? "");
    const confirmPassword = String(body.confirm_password ?? "");

    // Permanent server-side lock check BEFORE doing anything
    const existingCred = await getActiveAdminCredential(supabase);
    if (existingCred) {
      return json(
        {
          error: "رمز عبور مدیر قبلاً تنظیم شده است. لطفاً از صفحه ورود مدیر استفاده کنید.",
          error_code: "already_initialized",
        },
        403,
      );
    }

    if (!matchesStoredAdminPhone(rawPhone, envAdminPair.normalized)) {
      return json({ error: "این شماره مجاز به راه‌اندازی حساب مدیریت نیست." }, 403);
    }
    if (newPassword.length < MIN_PASSWORD_LENGTH) {
      return json({ error: `رمز عبور مدیر باید حداقل ${MIN_PASSWORD_LENGTH} کاراکتر باشد.` }, 400);
    }
    if (newPassword !== confirmPassword) {
      return json({ error: "رمز عبور جدید و تکرار آن یکسان نیستند." }, 400);
    }

    if (!anonKey) {
      return json({ error: "کلید ARIANET_BAAS_ANON_KEY در تنظیمات Edge Function تعریف نشده است." }, 503);
    }

    const internalEmail = getInternalAdminEmail(envAdminPair.normalized);

    // Create dedicated GoTrue auth user for real JWT session issuance
    const { data: createdAuth, error: authErr } = await supabase.auth.admin.createUser({
      email: internalEmail,
      email_confirm: true,
      password: newPassword,
      user_metadata: {
        role: "main_admin",
        admin_phone: envAdminPair.normalized,
        display_name: "مدیر اصلی ریتا",
        profile_completed: true,
      },
    });

    if (authErr || !createdAuth?.user?.id) {
      return json({ error: "خطا در ایجاد حساب احراز هویت مدیر روی سرور Arianet." }, 500);
    }

    const adminUserId = createdAuth.user.id;
    const phoneHash = await sha256Hex(envAdminPair.e164);

    // Ensure matching rows in public.users, live public.user_profiles (user_id, username), and public.user_roles
    const { error: userErr } = await supabase.from("users").upsert({
      id: adminUserId,
      phone_e164: envAdminPair.e164,
      phone_hash: phoneHash,
      is_phone_verified: true,
      status: "active",
    });
    const { error: profileErr } = await supabase.from("user_profiles").upsert(
      {
        user_id: adminUserId,
        username: `admin_${envAdminPair.normalized}`,
      },
      { onConflict: "user_id" },
    );
    const { error: roleErr } = await supabase.from("user_roles").upsert({
      user_id: adminUserId,
      role: "main_admin",
      assigned_by: "one_time_admin_setup",
    });

    if (userErr || profileErr || roleErr) {
      await supabase.auth.admin.deleteUser(adminUserId).catch(() => {});
      return json({ error: "خطا در ثبت اطلاعات نقش مدیر در پایگاه‌داده Arianet." }, 500);
    }

    const salt = randomSaltHex();
    const hash = await derivePasswordHash(newPassword, salt);
    const nowIso = new Date().toISOString();

    // Atomic insert guarded by UNIQUE(admin_phone_normalized) so concurrent setup attempts cannot overwrite
    const { error: credInsertErr } = await supabase.from("admin_credentials").insert({
      user_id: adminUserId,
      admin_phone_normalized: envAdminPair.normalized,
      auth_email: internalEmail,
      password_hash: hash,
      password_salt: salt,
      is_initialized: true,
      initialized_at: nowIso,
      failed_attempts: 0,
      locked_until: null,
      must_change_password: false,
      password_updated_at: nowIso,
    });

    if (credInsertErr) {
      await supabase.auth.admin.deleteUser(adminUserId).catch(() => {});
      return json(
        {
          error: "رمز عبور مدیر قبلاً تنظیم شده است. لطفاً از صفحه ورود مدیر استفاده کنید.",
          error_code: "already_initialized",
        },
        403,
      );
    }

    await supabase.from("admin_audit_logs").insert({
      admin_user_id: adminUserId,
      action: "admin_initial_password_created",
      metadata: { method: "first_time_setup" },
    });

    const session = await issueGoTrueSession(baasUrl, anonKey, internalEmail, newPassword);
    if (!session) {
      return json(
        { error: "رمز عبور مدیر با موفقیت ذخیره شد اما صدور نشست ناموفق بود. لطفاً از صفحه ورود مدیر وارد شوید." },
        502,
      );
    }

    return json({
      ok: true,
      user_id: adminUserId,
      role: "main_admin",
      admin_phone: envAdminPair.normalized,
      admin_phone_e164: envAdminPair.e164,
      is_initialized: true,
      access_token: session.access_token,
      refresh_token: session.refresh_token,
      message: "رمز عبور مدیر با موفقیت ایجاد شد.",
    });
  }

  // --------------------------------------------------------------------------
  // 3. ADMINISTRATOR PASSWORD-ONLY LOGIN (requires existing hash + role check)
  // --------------------------------------------------------------------------
  if (action === "login") {
    const rawPhone = String(body.phone ?? "");
    const password = String(body.password ?? "");
    if (!rawPhone.trim() || !password) {
      return json({ error: "شماره مدیر و رمز عبور الزامی است." }, 400);
    }

    const allowed = await checkRateLimit(supabase, getClientIpBucket(req, "admin_login"), 20);
    if (!allowed) {
      return json({ error: "تعداد تلاش‌های ورود بیش از حد مجاز است. لطفاً کمی بعد دوباره تلاش کنید." }, 429);
    }

    const cred = await getActiveAdminCredential(supabase);
    if (!cred) {
      if (matchesStoredAdminPhone(rawPhone, envAdminPair.normalized)) {
        return json(
          {
            error: "رمز عبور مدیر هنوز تنظیم نشده است.",
            error_code: "not_initialized",
          },
          409,
        );
      }
      return json({ error: "اطلاعات ورود مدیر نادرست است." }, 401);
    }

    if (!matchesStoredAdminPhone(rawPhone, cred.admin_phone_normalized)) {
      return json({ error: "اطلاعات ورود مدیر نادرست است." }, 401);
    }

    if (cred.locked_until && new Date(cred.locked_until).getTime() > Date.now()) {
      return json({ error: "به دلیل تلاش‌های ناموفق متعدد، ورود مدیر موقتاً قفل شده است. ۱۵ دقیقه دیگر تلاش کنید." }, 429);
    }

    const { data: roleRow } = await supabase
      .from("user_roles")
      .select("role")
      .eq("user_id", cred.user_id)
      .maybeSingle();
    if (roleRow?.role !== "main_admin") {
      return json({ error: "دسترسی مدیریتی برای این حساب تأیید نشده است." }, 403);
    }

    const candidate = await derivePasswordHash(password, cred.password_salt);
    if (!timingSafeEqual(candidate, cred.password_hash)) {
      const nextFailed = (cred.failed_attempts ?? 0) + 1;
      const lockedUntil = nextFailed >= MAX_FAILED ? new Date(Date.now() + LOCK_DURATION_MS).toISOString() : null;
      await supabase
        .from("admin_credentials")
        .update({ failed_attempts: nextFailed, locked_until: lockedUntil })
        .eq("user_id", cred.user_id);

      await supabase.from("admin_audit_logs").insert({
        admin_user_id: cred.user_id,
        action: lockedUntil ? "admin_login_locked" : "admin_login_failed",
        metadata: { failed_attempts: nextFailed },
      });

      return json({ error: "اطلاعات ورود مدیر نادرست است." }, 401);
    }

    const internalEmail = cred.auth_email ?? getInternalAdminEmail(cred.admin_phone_normalized);
    const session = await issueGoTrueSession(baasUrl, anonKey, internalEmail, password);
    if (!session) {
      return json({ error: "خطا در صدور نشست امن مدیر روی سرور Arianet." }, 502);
    }

    await supabase
      .from("admin_credentials")
      .update({ failed_attempts: 0, locked_until: null })
      .eq("user_id", cred.user_id);

    await supabase.from("admin_audit_logs").insert({
      admin_user_id: cred.user_id,
      action: "admin_login_success",
      metadata: { method: "password_only" },
    });

    const pair = normalizePhonePair(cred.admin_phone_normalized);
    return json({
      ok: true,
      user_id: cred.user_id,
      role: "main_admin",
      admin_phone: cred.admin_phone_normalized,
      admin_phone_e164: pair?.e164 ?? cred.admin_phone_normalized,
      is_initialized: true,
      access_token: session.access_token,
      refresh_token: session.refresh_token,
      must_change_password: Boolean(cred.must_change_password),
    });
  }

  // --------------------------------------------------------------------------
  // 4. GET CURRENT ADMIN INFO (authenticated main_admin only)
  // --------------------------------------------------------------------------
  if (action === "get_info") {
    const auth = await authenticateMainAdmin(req, supabase);
    if ("error" in auth) return auth.error;

    const { data: cred } = await supabase
      .from("admin_credentials")
      .select("admin_phone_normalized, is_initialized, password_updated_at")
      .eq("user_id", auth.adminId)
      .maybeSingle();

    if (!cred) return json({ error: "اعتبارنامه مدیر یافت نشد." }, 404);
    const pair = normalizePhonePair(cred.admin_phone_normalized);
    return json({
      ok: true,
      admin_phone: cred.admin_phone_normalized,
      admin_phone_e164: pair?.e164 ?? cred.admin_phone_normalized,
      is_initialized: Boolean(cred.is_initialized),
      password_updated_at: cred.password_updated_at,
    });
  }

  // --------------------------------------------------------------------------
  // 5. CHANGE PASSWORD (strictly inside authenticated admin dashboard only!)
  // --------------------------------------------------------------------------
  if (action === "change_password") {
    const auth = await authenticateMainAdmin(req, supabase);
    if ("error" in auth) return auth.error;
    const { adminId } = auth;

    const { data: cred } = await supabase
      .from("admin_credentials")
      .select("*")
      .eq("user_id", adminId)
      .maybeSingle();

    if (!cred || !cred.is_initialized) {
      return json({ error: "اعتبارنامه مدیر یافت نشد." }, 404);
    }

    if (cred.locked_until && new Date(cred.locked_until).getTime() > Date.now()) {
      return json({ error: "به دلیل تلاش‌های ناموفق متعدد، حساب موقتاً قفل شده است." }, 429);
    }

    const currentPassword = String(body.current_password ?? "");
    const newPassword = String(body.new_password ?? "");
    const confirmPassword = String(body.confirm_password ?? "");

    if (!currentPassword) return json({ error: "رمز عبور فعلی الزامی است." }, 400);
    if (newPassword.length < MIN_PASSWORD_LENGTH) {
      return json({ error: `رمز عبور جدید باید حداقل ${MIN_PASSWORD_LENGTH} کاراکتر باشد.` }, 400);
    }
    if (newPassword !== confirmPassword) {
      return json({ error: "تکرار رمز عبور جدید مطابقت ندارد." }, 400);
    }
    if (newPassword === currentPassword) {
      return json({ error: "رمز عبور جدید باید با رمز عبور فعلی متفاوت باشد." }, 400);
    }

    const currentHash = await derivePasswordHash(currentPassword, cred.password_salt);
    if (!timingSafeEqual(currentHash, cred.password_hash)) {
      const nextFailed = (cred.failed_attempts ?? 0) + 1;
      const lockedUntil = nextFailed >= MAX_FAILED ? new Date(Date.now() + LOCK_DURATION_MS).toISOString() : null;
      await supabase
        .from("admin_credentials")
        .update({ failed_attempts: nextFailed, locked_until: lockedUntil })
        .eq("user_id", adminId);
      return json({ error: "رمز عبور فعلی نادرست است." }, 401);
    }

    const { error: authUpdateErr } = await supabase.auth.admin.updateUserById(adminId, {
      password: newPassword,
    });
    if (authUpdateErr) {
      return json({ error: "خطا در به‌روزرسانی رمز عبور در سیستم احراز هویت." }, 500);
    }

    const newSalt = randomSaltHex();
    const newHash = await derivePasswordHash(newPassword, newSalt);
    await supabase
      .from("admin_credentials")
      .update({
        password_hash: newHash,
        password_salt: newSalt,
        failed_attempts: 0,
        locked_until: null,
        must_change_password: false,
        password_updated_at: new Date().toISOString(),
      })
      .eq("user_id", adminId);

    await supabase.from("admin_audit_logs").insert({
      admin_user_id: adminId,
      action: "admin_password_changed",
    });

    return json({ ok: true, message: "رمز عبور مدیر با موفقیت تغییر کرد." });
  }

  // --------------------------------------------------------------------------
  // 6. REQUEST ADMIN PHONE CHANGE (sends real SMS OTP to the NEW phone number)
  // --------------------------------------------------------------------------
  if (action === "request_phone_change") {
    const auth = await authenticateMainAdmin(req, supabase);
    if ("error" in auth) return auth.error;
    const { adminId } = auth;

    const currentPassword = String(body.current_password ?? "");
    const newPair = normalizePhonePair(String(body.new_phone ?? ""));
    if (!currentPassword) return json({ error: "رمز عبور فعلی مدیر الزامی است." }, 400);
    if (!newPair) {
      return json({ error: "شماره تلفن جدید معتبر نیست. مثال: 09123456789 یا +989123456789" }, 400);
    }

    const { data: cred } = await supabase
      .from("admin_credentials")
      .select("*")
      .eq("user_id", adminId)
      .maybeSingle();

    if (!cred || !cred.is_initialized) {
      return json({ error: "اعتبارنامه مدیر یافت نشد." }, 404);
    }

    if (cred.locked_until && new Date(cred.locked_until).getTime() > Date.now()) {
      return json({ error: "به دلیل تلاش‌های ناموفق متعدد، حساب موقتاً قفل شده است." }, 429);
    }

    if (matchesStoredAdminPhone(newPair.normalized, cred.admin_phone_normalized)) {
      return json({ error: "شماره جدید باید با شماره فعلی مدیر متفاوت باشد." }, 400);
    }

    const currentHash = await derivePasswordHash(currentPassword, cred.password_salt);
    if (!timingSafeEqual(currentHash, cred.password_hash)) {
      const nextFailed = (cred.failed_attempts ?? 0) + 1;
      const lockedUntil = nextFailed >= MAX_FAILED ? new Date(Date.now() + LOCK_DURATION_MS).toISOString() : null;
      await supabase
        .from("admin_credentials")
        .update({ failed_attempts: nextFailed, locked_until: lockedUntil })
        .eq("user_id", adminId);
      return json({ error: "رمز عبور فعلی مدیر نادرست است." }, 401);
    }

    await supabase
      .from("admin_credentials")
      .update({ failed_attempts: 0, locked_until: null })
      .eq("user_id", adminId);

    // Ensure the new phone number is not already registered to a different account
    const newPhoneHash = await sha256Hex(newPair.e164);
    const { data: existingUser } = await supabase
      .from("users")
      .select("id")
      .or(`phone_e164.eq.${newPair.e164},phone_hash.eq.${newPhoneHash}`)
      .neq("id", adminId)
      .maybeSingle();
    if (existingUser) {
      return json({ error: "این شماره تلفن قبلاً توسط حساب دیگری ثبت شده است." }, 409);
    }

    if (!smsToken) {
      return json(
        {
          error:
            "سرویس پیامک تأیید شماره (ARIANET_SMS_TOKEN) هنوز روی سرور تنظیم نشده است. تا فعال‌سازی پیامک، امکان تغییر و تأیید شماره مدیر وجود ندارد.",
        },
        503,
      );
    }

    // Rate limiting & cooldown check on the target number
    const oneHourAgo = new Date(Date.now() - 60 * 60 * 1000).toISOString();
    const { data: recent } = await supabase
      .from("phone_otp_challenges")
      .select("created_at")
      .eq("phone_e164", newPair.e164)
      .eq("purpose", "security")
      .gte("created_at", oneHourAgo)
      .order("created_at", { ascending: false });

    if (recent && recent.length >= MAX_OTP_HOURLY_REQUESTS) {
      return json({ error: "تعداد درخواست کد تأیید بیش از حد مجاز است. یک ساعت دیگر تلاش کنید." }, 429);
    }
    if (recent && recent.length > 0) {
      const elapsed = Date.now() - new Date(recent[0].created_at).getTime();
      if (elapsed < RESEND_COOLDOWN_MS) {
        const waitSec = Math.ceil((RESEND_COOLDOWN_MS - elapsed) / 1000);
        return json({ error: `لطفاً ${waitSec} ثانیه دیگر دوباره تلاش کنید.`, retry_after_seconds: waitSec }, 429);
      }
    }

    const code = generateSecureOtp();
    const salt = randomSaltHex();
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
        receptor: toArianetReceptor(newPair.e164),
        template: smsTemplate,
        tokens: { code },
      }),
    });

    if (!smsResponse.ok) {
      return json({ error: "ارسال پیامک تأیید به شماره جدید ناموفق بود." }, 502);
    }

    const { error: insertErr } = await supabase.from("phone_otp_challenges").insert({
      phone_e164: newPair.e164,
      otp_hash: otpHash,
      otp_salt: salt,
      purpose: "security",
      expires_at: expiresAt,
      max_attempts: MAX_OTP_ATTEMPTS,
    });
    if (insertErr) {
      return json({ error: "ذخیره کد تأیید در پایگاه‌داده ناموفق بود. آیا backend/admin_auth_setup.sql اجرا شده است؟" }, 500);
    }

    await supabase.from("admin_audit_logs").insert({
      admin_user_id: adminId,
      action: "admin_phone_change_requested",
      metadata: { target_phone_hash: newPhoneHash },
    });

    return json({
      ok: true,
      new_phone: newPair.normalized,
      new_phone_e164: newPair.e164,
      expires_in_seconds: OTP_TTL_MS / 1000,
      message: "کد تأیید پیامکی به شماره جدید مدیر ارسال شد.",
    });
  }

  // --------------------------------------------------------------------------
  // 7. VERIFY ADMIN PHONE CHANGE (commits new phone only after valid SMS OTP)
  // --------------------------------------------------------------------------
  if (action === "verify_phone_change") {
    const auth = await authenticateMainAdmin(req, supabase);
    if ("error" in auth) return auth.error;
    const { adminId, userMetadata } = auth;

    const newPair = normalizePhonePair(String(body.new_phone ?? ""));
    const otpCode = toLatinDigits(String(body.otp_code ?? "")).replace(/\D/g, "");
    if (!newPair) return json({ error: "شماره تلفن جدید معتبر نیست." }, 400);
    if (otpCode.length !== 6) return json({ error: "کد تأیید باید ۶ رقم باشد." }, 400);

    const { data: cred } = await supabase
      .from("admin_credentials")
      .select("admin_phone_normalized, is_initialized")
      .eq("user_id", adminId)
      .maybeSingle();
    if (!cred || !cred.is_initialized) {
      return json({ error: "اعتبارنامه مدیر یافت نشد." }, 404);
    }

    const { data: challenge } = await supabase
      .from("phone_otp_challenges")
      .select("*")
      .eq("phone_e164", newPair.e164)
      .eq("purpose", "security")
      .is("consumed_at", null)
      .order("created_at", { ascending: false })
      .limit(1)
      .maybeSingle();

    if (!challenge) {
      return json({ error: "کد تأیید معتبری برای این شماره یافت نشد. لطفاً دوباره کد دریافت کنید." }, 400);
    }
    if (new Date(challenge.expires_at).getTime() <= Date.now()) {
      return json({ error: "کد تأیید منقضی شده است. لطفاً کد جدید درخواست کنید." }, 400);
    }
    if ((challenge.attempts ?? 0) >= (challenge.max_attempts ?? MAX_OTP_ATTEMPTS)) {
      return json({ error: "تعداد تلاش‌های اشتباه بیش از حد مجاز است. لطفاً کد جدید درخواست کنید." }, 429);
    }

    const candidateHash = await sha256Hex(`${challenge.otp_salt}:${otpCode}`);
    if (!timingSafeEqual(candidateHash, challenge.otp_hash)) {
      await supabase
        .from("phone_otp_challenges")
        .update({ attempts: (challenge.attempts ?? 0) + 1 })
        .eq("id", challenge.id);
      return json({ error: "کد تأیید واردشده نادرست است." }, 400);
    }

    const newPhoneHash = await sha256Hex(newPair.e164);
    const { data: existingUser } = await supabase
      .from("users")
      .select("id")
      .or(`phone_e164.eq.${newPair.e164},phone_hash.eq.${newPhoneHash}`)
      .neq("id", adminId)
      .maybeSingle();
    if (existingUser) {
      return json({ error: "این شماره تلفن قبلاً توسط حساب دیگری ثبت شده است." }, 409);
    }

    const { error: credUpdateErr } = await supabase
      .from("admin_credentials")
      .update({ admin_phone_normalized: newPair.normalized })
      .eq("user_id", adminId);
    if (credUpdateErr) {
      return json({ error: "خطا در ثبت شماره جدید مدیر در پایگاه‌داده." }, 500);
    }

    const { error: userUpdateErr } = await supabase
      .from("users")
      .update({ phone_e164: newPair.e164, phone_hash: newPhoneHash, updated_at: new Date().toISOString() })
      .eq("id", adminId);
    if (userUpdateErr) {
      // Roll back admin_credentials update to keep DB consistent
      await supabase
        .from("admin_credentials")
        .update({ admin_phone_normalized: cred.admin_phone_normalized })
        .eq("user_id", adminId);
      return json({ error: "خطا در به‌روزرسانی شماره کاربر مدیر." }, 500);
    }

    await supabase
      .from("phone_otp_challenges")
      .update({ consumed_at: new Date().toISOString() })
      .eq("id", challenge.id);

    await supabase.auth.admin.updateUserById(adminId, {
      user_metadata: { ...userMetadata, admin_phone: newPair.normalized },
    });

    await supabase.from("admin_audit_logs").insert({
      admin_user_id: adminId,
      action: "admin_phone_changed",
      metadata: {
        previous_phone_hash: await sha256Hex(cred.admin_phone_normalized),
        new_phone_hash: newPhoneHash,
      },
    });

    return json({
      ok: true,
      admin_phone: newPair.normalized,
      admin_phone_e164: newPair.e164,
      message: "شماره مدیر با موفقیت تأیید و به‌روزرسانی شد.",
    });
  }

  return json({ error: "عملیات نامعتبر است." }, 400);
});
