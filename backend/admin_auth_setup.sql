-- ============================================================================
-- RITA (ریتا) — Minimal Additive SQL Setup for `admin-auth`
-- Target Project: anheubxyoe0y14u5je9j
-- Safe to run idempotently!
-- Does NOT drop, truncate, overwrite, or modify:
--   - public.user_profiles (your existing table with user_id, username, created_at, updated_at)
--   - public.profiles, public.announcements, public.wallets, or any other existing tables
--   - admin-create-user or phone_otp_auth functions
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- 1. Core verified user identity mapping
CREATE TABLE IF NOT EXISTS public.users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    phone_e164 TEXT UNIQUE NOT NULL,
    phone_hash TEXT UNIQUE NOT NULL,
    is_phone_verified BOOLEAN NOT NULL DEFAULT FALSE,
    status TEXT NOT NULL DEFAULT 'active' CHECK (status IN ('active', 'suspended', 'deleted_requested')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 2. Trusted Server-Side User Roles (clients can NEVER insert/update roles)
CREATE TABLE IF NOT EXISTS public.user_roles (
    user_id UUID PRIMARY KEY REFERENCES public.users(id) ON DELETE CASCADE,
    role TEXT NOT NULL DEFAULT 'user' CHECK (role IN ('user', 'main_admin')),
    assigned_by TEXT NOT NULL DEFAULT 'system',
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 3. Administrator Password Credentials (ZERO direct client access — Edge Function service_role only!)
CREATE TABLE IF NOT EXISTS public.admin_credentials (
    user_id UUID PRIMARY KEY REFERENCES public.users(id) ON DELETE CASCADE,
    admin_phone_normalized TEXT UNIQUE NOT NULL,
    auth_email TEXT UNIQUE,
    password_hash TEXT NOT NULL,
    password_salt TEXT NOT NULL,
    is_initialized BOOLEAN NOT NULL DEFAULT FALSE,
    initialized_at TIMESTAMPTZ,
    failed_attempts INT NOT NULL DEFAULT 0,
    locked_until TIMESTAMPTZ,
    recovery_token_hash TEXT,
    must_change_password BOOLEAN NOT NULL DEFAULT FALSE,
    password_updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 4. Server-side Rate Limiting (Edge Function service_role only!)
CREATE TABLE IF NOT EXISTS public.rate_limits (
    bucket_key TEXT PRIMARY KEY,
    window_start TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    hit_count INT NOT NULL DEFAULT 1
);

-- 5. Phone OTP Challenges (Edge Function service_role only — used for verified admin phone change)
CREATE TABLE IF NOT EXISTS public.phone_otp_challenges (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    phone_e164 TEXT NOT NULL,
    otp_hash TEXT NOT NULL,
    otp_salt TEXT NOT NULL,
    purpose TEXT NOT NULL CHECK (purpose IN ('register', 'login', 'verify_phone', 'security')),
    attempts INT NOT NULL DEFAULT 0,
    max_attempts INT NOT NULL DEFAULT 5,
    expires_at TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ,
    ip_hash TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_otp_phone_created ON public.phone_otp_challenges (phone_e164, created_at DESC);

-- 6. Immutable Administrator Audit Logs (Edge Function service_role only!)
CREATE TABLE IF NOT EXISTS public.admin_audit_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    admin_user_id UUID NOT NULL REFERENCES public.users(id),
    action TEXT NOT NULL,
    target_user_id UUID,
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_audit_logs_created ON public.admin_audit_logs (created_at DESC);

-- Enable Zero-Trust Row Level Security
ALTER TABLE public.users ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_roles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.admin_credentials ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.rate_limits ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.phone_otp_challenges ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.admin_audit_logs ENABLE ROW LEVEL SECURITY;

-- Users & Roles: authenticated users can read ONLY their own row; NO client writes
DROP POLICY IF EXISTS users_select_self ON public.users;
CREATE POLICY users_select_self ON public.users
    FOR SELECT USING (id = auth.uid());

DROP POLICY IF EXISTS roles_select_self ON public.user_roles;
CREATE POLICY roles_select_self ON public.user_roles
    FOR SELECT USING (user_id = auth.uid());

-- admin_credentials, rate_limits, phone_otp_challenges, and admin_audit_logs intentionally have NO client policies.
-- Only server-side Edge Functions using ARIANET_BAAS_SERVICE_ROLE_KEY can read/write them.
