-- ============================================================================
-- RITA (ریتا) — PostgreSQL Database Schema & Zero-Trust RLS Policies
-- Target Backend: Arianet BaaS Project (anheubxyoe0y14u5je9j)
-- Safe to run idempotently; does NOT modify unrelated tables or admin-create-user.
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- 1. Core verified user identity mapping (never exposed publicly in bulk)
CREATE TABLE IF NOT EXISTS public.users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    phone_e164 TEXT UNIQUE NOT NULL,
    phone_hash TEXT UNIQUE NOT NULL, -- SHA-256 hex of normalized E.164 phone for private matching
    is_phone_verified BOOLEAN NOT NULL DEFAULT FALSE,
    status TEXT NOT NULL DEFAULT 'active' CHECK (status IN ('active', 'suspended', 'deleted_requested')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 2. Public/Permitted User Profiles (display_name is editable; phone NOT exposed here)
CREATE TABLE IF NOT EXISTS public.user_profiles (
    user_id UUID PRIMARY KEY REFERENCES public.users(id) ON DELETE CASCADE,
    display_name TEXT NOT NULL CHECK (char_length(display_name) BETWEEN 2 AND 50),
    username TEXT CHECK (username IS NULL OR username ~ '^[a-z0-9_]{3,24}$'),
    bio TEXT NOT NULL DEFAULT '' CHECK (char_length(bio) <= 160),
    avatar_url TEXT,
    is_online BOOLEAN NOT NULL DEFAULT FALSE,
    last_seen_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
-- Idempotent migration for existing databases adding unique username support
ALTER TABLE public.user_profiles ADD COLUMN IF NOT EXISTS username TEXT;
CREATE UNIQUE INDEX IF NOT EXISTS idx_user_profiles_username_lower
    ON public.user_profiles (lower(username))
    WHERE username IS NOT NULL;

-- Atomic server-side unique username claim (never exposes other users' profile records)
CREATE OR REPLACE FUNCTION public.claim_username(p_username TEXT)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_clean TEXT := lower(trim(ltrim(coalesce(p_username, ''), '@')));
    v_existing UUID;
BEGIN
    IF v_uid IS NULL THEN
        RETURN jsonb_build_object('ok', false, 'error_code', 'unauthorized', 'error', 'ابتدا وارد حساب کاربری شوید.');
    END IF;
    IF char_length(v_clean) < 3 OR char_length(v_clean) > 24 OR v_clean !~ '^[a-z0-9_]+$'
       OR v_clean !~ '[a-z]' OR left(v_clean, 1) = '_' OR right(v_clean, 1) = '_' THEN
        RETURN jsonb_build_object('ok', false, 'error_code', 'invalid_username', 'error', 'فرمت نام کاربری معتبر نیست.');
    END IF;
    IF v_clean IN ('admin','administrator','main_admin','modir','moderator','rita','rita_official','official','support','help','root','system','security') THEN
        RETURN jsonb_build_object('ok', false, 'error_code', 'username_reserved', 'error', 'این نام کاربری رزرو شده است.');
    END IF;

    SELECT user_id INTO v_existing
    FROM public.user_profiles
    WHERE lower(username) = v_clean
    LIMIT 1;

    IF v_existing IS NOT NULL AND v_existing <> v_uid THEN
        RETURN jsonb_build_object('ok', false, 'error_code', 'username_taken', 'error', 'این نام کاربری قبلاً ثبت شده است.');
    END IF;

    INSERT INTO public.user_profiles (user_id, display_name, username, updated_at)
    VALUES (v_uid, v_clean, v_clean, NOW())
    ON CONFLICT (user_id) DO UPDATE
        SET username = EXCLUDED.username,
            display_name = CASE
                WHEN char_length(trim(public.user_profiles.display_name)) < 2 OR public.user_profiles.display_name = 'کاربر ریتا'
                    THEN EXCLUDED.username
                ELSE public.user_profiles.display_name
            END,
            updated_at = NOW();

    RETURN jsonb_build_object('ok', true, 'username', v_clean);
EXCEPTION
    WHEN unique_violation THEN
        RETURN jsonb_build_object('ok', false, 'error_code', 'username_taken', 'error', 'این نام کاربری قبلاً ثبت شده است.');
END;
$$;
REVOKE ALL ON FUNCTION public.claim_username(TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.claim_username(TEXT) TO authenticated;

-- 3. Trusted Server-Side User Roles (clients can NEVER insert/update roles)
CREATE TABLE IF NOT EXISTS public.user_roles (
    user_id UUID PRIMARY KEY REFERENCES public.users(id) ON DELETE CASCADE,
    role TEXT NOT NULL DEFAULT 'user' CHECK (role IN ('user', 'main_admin')),
    assigned_by TEXT NOT NULL DEFAULT 'system',
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 4. Administrator Password-Only Credentials (ZERO client access — Edge Function service_role only!)
CREATE TABLE IF NOT EXISTS public.admin_credentials (
    user_id UUID PRIMARY KEY REFERENCES public.users(id) ON DELETE CASCADE,
    admin_phone_normalized TEXT UNIQUE NOT NULL,
    auth_email TEXT UNIQUE, -- internal GoTrue email identifier for password-based JWT sessions
    password_hash TEXT NOT NULL, -- PBKDF2-SHA256 salted hash; NEVER plaintext
    password_salt TEXT NOT NULL,
    is_initialized BOOLEAN NOT NULL DEFAULT FALSE, -- permanent server-side flag once first-time setup completes
    initialized_at TIMESTAMPTZ,
    failed_attempts INT NOT NULL DEFAULT 0,
    locked_until TIMESTAMPTZ,
    recovery_token_hash TEXT,
    must_change_password BOOLEAN NOT NULL DEFAULT FALSE,
    password_updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
-- Safe idempotent migration for databases created with an earlier schema version
ALTER TABLE public.admin_credentials ADD COLUMN IF NOT EXISTS auth_email TEXT;
ALTER TABLE public.admin_credentials ADD COLUMN IF NOT EXISTS is_initialized BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE public.admin_credentials ADD COLUMN IF NOT EXISTS initialized_at TIMESTAMPTZ;
UPDATE public.admin_credentials
    SET is_initialized = TRUE, initialized_at = COALESCE(initialized_at, password_updated_at, NOW())
    WHERE is_initialized = FALSE AND char_length(password_hash) > 0;

-- 5. Privacy & Contact Discovery Settings
CREATE TABLE IF NOT EXISTS public.contact_discovery_settings (
    user_id UUID PRIMARY KEY REFERENCES public.users(id) ON DELETE CASCADE,
    allow_contact_discovery BOOLEAN NOT NULL DEFAULT TRUE,
    allow_exact_phone_search BOOLEAN NOT NULL DEFAULT TRUE,
    show_online_status BOOLEAN NOT NULL DEFAULT TRUE,
    show_last_seen BOOLEAN NOT NULL DEFAULT TRUE,
    notifications_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 6. Server-side OTP Challenge Log (ZERO client access — service_role only!)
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

-- 7. Rate limiting helper table (service_role only!)
CREATE TABLE IF NOT EXISTS public.rate_limits (
    bucket_key TEXT PRIMARY KEY,
    window_start TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    hit_count INT NOT NULL DEFAULT 1
);

-- 8. Private Conversations (1:1; ready for future group/video metadata)
CREATE TABLE IF NOT EXISTS public.conversations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_type TEXT NOT NULL DEFAULT 'direct' CHECK (conversation_type IN ('direct')),
    direct_pair_key TEXT UNIQUE, -- deterministic sorted "uuidA:uuidB"
    last_message_preview TEXT,
    last_message_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 9. Conversation Members
CREATE TABLE IF NOT EXISTS public.conversation_members (
    conversation_id UUID NOT NULL REFERENCES public.conversations(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    unread_count INT NOT NULL DEFAULT 0,
    last_read_at TIMESTAMPTZ,
    joined_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (conversation_id, user_id)
);
CREATE INDEX IF NOT EXISTS idx_conv_members_user ON public.conversation_members (user_id);

-- 10. Private Messages (ONLY conversation participants — NEVER admins!)
CREATE TABLE IF NOT EXISTS public.messages (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id UUID NOT NULL REFERENCES public.conversations(id) ON DELETE CASCADE,
    sender_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    body TEXT NOT NULL CHECK (char_length(body) BETWEEN 1 AND 4000),
    message_type TEXT NOT NULL DEFAULT 'text' CHECK (message_type IN ('text', 'system')),
    status TEXT NOT NULL DEFAULT 'sent' CHECK (status IN ('sent', 'delivered', 'read')),
    delivered_at TIMESTAMPTZ,
    read_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_messages_conv_created ON public.messages (conversation_id, created_at DESC);

-- 11. Active Voice Calls Signaling State (video column prepared for v2, disabled in v1)
CREATE TABLE IF NOT EXISTS public.calls (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    caller_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    callee_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    call_type TEXT NOT NULL DEFAULT 'voice' CHECK (call_type IN ('voice')),
    status TEXT NOT NULL DEFAULT 'ringing' CHECK (status IN ('ringing', 'accepted', 'rejected', 'ended', 'missed', 'busy')),
    started_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    answered_at TIMESTAMPTZ,
    ended_at TIMESTAMPTZ,
    duration_seconds INT NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_calls_participants ON public.calls (caller_id, callee_id, started_at DESC);

-- 12. Personal Call History (ONLY the owning user can access)
CREATE TABLE IF NOT EXISTS public.call_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    call_id UUID REFERENCES public.calls(id) ON DELETE SET NULL,
    owner_user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    peer_user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    direction TEXT NOT NULL CHECK (direction IN ('incoming', 'outgoing', 'missed')),
    call_type TEXT NOT NULL DEFAULT 'voice' CHECK (call_type IN ('voice')),
    duration_seconds INT NOT NULL DEFAULT 0,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_call_history_owner ON public.call_history (owner_user_id, occurred_at DESC);

-- 13. User Blocks
CREATE TABLE IF NOT EXISTS public.user_blocks (
    blocker_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    blocked_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (blocker_id, blocked_id),
    CHECK (blocker_id <> blocked_id)
);

-- 14. Abuse Reports
CREATE TABLE IF NOT EXISTS public.user_reports (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reporter_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    reported_user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    reason TEXT NOT NULL CHECK (reason IN ('harassment', 'spam', 'impersonation', 'inappropriate', 'other')),
    details TEXT NOT NULL DEFAULT '' CHECK (char_length(details) <= 1000),
    status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'reviewing', 'resolved', 'dismissed')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    resolved_at TIMESTAMPTZ
);

-- 15. Notifications
CREATE TABLE IF NOT EXISTS public.notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    title TEXT NOT NULL,
    body TEXT NOT NULL,
    category TEXT NOT NULL CHECK (category IN ('message', 'call', 'missed_call', 'security', 'announcement')),
    reference_id UUID,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_notifications_user ON public.notifications (user_id, created_at DESC);

-- 16. Public Announcements (published by main_admin only)
CREATE TABLE IF NOT EXISTS public.announcements (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    title TEXT NOT NULL CHECK (char_length(title) BETWEEN 3 AND 120),
    body TEXT NOT NULL CHECK (char_length(body) BETWEEN 5 AND 2000),
    created_by UUID NOT NULL REFERENCES public.users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 17. Immutable Administrator Audit Logs
CREATE TABLE IF NOT EXISTS public.admin_audit_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    admin_user_id UUID NOT NULL REFERENCES public.users(id),
    action TEXT NOT NULL,
    target_user_id UUID,
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_audit_logs_created ON public.admin_audit_logs (created_at DESC);

-- ============================================================================
-- ROW LEVEL SECURITY (RLS) — STRICT ZERO-TRUST POLICIES
-- ============================================================================

ALTER TABLE public.users ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_roles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.admin_credentials ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.contact_discovery_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.phone_otp_challenges ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.rate_limits ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.conversations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.conversation_members ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.messages ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.calls ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.call_history ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_blocks ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_reports ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.announcements ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.admin_audit_logs ENABLE ROW LEVEL SECURITY;

-- Users: users can ONLY read their own row (prevents dumping user database!)
DROP POLICY IF EXISTS users_select_self ON public.users;
CREATE POLICY users_select_self ON public.users
    FOR SELECT USING (id = auth.uid());

-- Profiles: users can read/edit their own profile, and read profiles of users
-- with whom they share a conversation (or via Edge Function contact-match).
DROP POLICY IF EXISTS profiles_select_permitted ON public.user_profiles;
CREATE POLICY profiles_select_permitted ON public.user_profiles
    FOR SELECT USING (
        user_id = auth.uid()
        OR EXISTS (
            SELECT 1 FROM public.conversation_members cm1
            JOIN public.conversation_members cm2 ON cm1.conversation_id = cm2.conversation_id
            WHERE cm1.user_id = auth.uid() AND cm2.user_id = public.user_profiles.user_id
        )
    );
DROP POLICY IF EXISTS profiles_update_self ON public.user_profiles;
CREATE POLICY profiles_update_self ON public.user_profiles
    FOR UPDATE USING (user_id = auth.uid()) WITH CHECK (user_id = auth.uid());
DROP POLICY IF EXISTS profiles_insert_self ON public.user_profiles;
CREATE POLICY profiles_insert_self ON public.user_profiles
    FOR INSERT WITH CHECK (user_id = auth.uid());

-- Roles: read self only; NO client inserts/updates
DROP POLICY IF EXISTS roles_select_self ON public.user_roles;
CREATE POLICY roles_select_self ON public.user_roles
    FOR SELECT USING (user_id = auth.uid());

-- admin_credentials, phone_otp_challenges, rate_limits:
-- ZERO policies for authenticated/anon users -> accessible ONLY via service_role in Edge Functions!

-- Privacy Settings: self only
DROP POLICY IF EXISTS discovery_self_all ON public.contact_discovery_settings;
CREATE POLICY discovery_self_all ON public.contact_discovery_settings
    FOR ALL USING (user_id = auth.uid()) WITH CHECK (user_id = auth.uid());

-- Conversations: ONLY participants (NO admin bypass!)
DROP POLICY IF EXISTS conv_select_member ON public.conversations;
CREATE POLICY conv_select_member ON public.conversations
    FOR SELECT USING (
        EXISTS (
            SELECT 1 FROM public.conversation_members cm
            WHERE cm.conversation_id = public.conversations.id AND cm.user_id = auth.uid()
        )
    );

-- Conversation Members: ONLY participants of that conversation
DROP POLICY IF EXISTS conv_members_select ON public.conversation_members;
CREATE POLICY conv_members_select ON public.conversation_members
    FOR SELECT USING (
        user_id = auth.uid()
        OR EXISTS (
            SELECT 1 FROM public.conversation_members cm
            WHERE cm.conversation_id = public.conversation_members.conversation_id
              AND cm.user_id = auth.uid()
        )
    );

-- Messages: STRICTLY conversation participants ONLY — admins CANNOT read!
DROP POLICY IF EXISTS messages_select_member ON public.messages;
CREATE POLICY messages_select_member ON public.messages
    FOR SELECT USING (
        EXISTS (
            SELECT 1 FROM public.conversation_members cm
            WHERE cm.conversation_id = public.messages.conversation_id
              AND cm.user_id = auth.uid()
        )
    );
DROP POLICY IF EXISTS messages_insert_member ON public.messages;
CREATE POLICY messages_insert_member ON public.messages
    FOR INSERT WITH CHECK (
        sender_id = auth.uid()
        AND EXISTS (
            SELECT 1 FROM public.conversation_members cm
            WHERE cm.conversation_id = public.messages.conversation_id
              AND cm.user_id = auth.uid()
        )
        AND NOT EXISTS (
            SELECT 1 FROM public.user_blocks ub
            JOIN public.conversation_members other_m
              ON other_m.conversation_id = public.messages.conversation_id
             AND other_m.user_id <> auth.uid()
            WHERE (ub.blocker_id = other_m.user_id AND ub.blocked_id = auth.uid())
               OR (ub.blocker_id = auth.uid() AND ub.blocked_id = other_m.user_id)
        )
    );
DROP POLICY IF EXISTS messages_update_receipt ON public.messages;
CREATE POLICY messages_update_receipt ON public.messages
    FOR UPDATE USING (
        EXISTS (
            SELECT 1 FROM public.conversation_members cm
            WHERE cm.conversation_id = public.messages.conversation_id
              AND cm.user_id = auth.uid()
        )
    );

-- Calls & Call History: strictly participants / owner ONLY
DROP POLICY IF EXISTS calls_participant ON public.calls;
CREATE POLICY calls_participant ON public.calls
    FOR ALL USING (caller_id = auth.uid() OR callee_id = auth.uid());

DROP POLICY IF EXISTS call_history_owner ON public.call_history;
CREATE POLICY call_history_owner ON public.call_history
    FOR ALL USING (owner_user_id = auth.uid()) WITH CHECK (owner_user_id = auth.uid());

-- Blocks: self manages own block list
DROP POLICY IF EXISTS blocks_self ON public.user_blocks;
CREATE POLICY blocks_self ON public.user_blocks
    FOR ALL USING (blocker_id = auth.uid()) WITH CHECK (blocker_id = auth.uid());

-- Reports: reporter can insert and view their own submitted reports
DROP POLICY IF EXISTS reports_insert_self ON public.user_reports;
CREATE POLICY reports_insert_self ON public.user_reports
    FOR INSERT WITH CHECK (reporter_id = auth.uid());
DROP POLICY IF EXISTS reports_select_self ON public.user_reports;
CREATE POLICY reports_select_self ON public.user_reports
    FOR SELECT USING (reporter_id = auth.uid());

-- Notifications: owner only
DROP POLICY IF EXISTS notifications_owner ON public.notifications;
CREATE POLICY notifications_owner ON public.notifications
    FOR ALL USING (user_id = auth.uid()) WITH CHECK (user_id = auth.uid());

-- Announcements: readable by all authenticated users; mutations via admin-panel Edge Function
DROP POLICY IF EXISTS announcements_read_auth ON public.announcements;
CREATE POLICY announcements_read_auth ON public.announcements
    FOR SELECT USING (auth.uid() IS NOT NULL);

-- Admin Audit Logs: ZERO direct client access; read/write strictly through admin-panel Edge Function
