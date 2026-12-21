# RITA (ریتا) — Arianet BaaS Configuration & Testing Guide

## Project Target
- **Project URL**: `https://anheubxyoe0y14u5je9j.baas.arianet.app`
- **Project Ref**: `anheubxyoe0y14u5je9j`
- **Public Key (`BuildConfig`)**: `baas_pub_6lTJp5P86FQHe8y9oTbym7JAxC75MIWE`
- **Unrelated function preserved**: `admin-create-user` (never modify or delete!)

## 1. Run Database Schema & RLS Policies
Open the SQL Editor in your Arianet BaaS Dashboard.
- **If `public.user_profiles` already exists on your live database (current state):** Run **`backend/admin_auth_setup.sql`** — it safely creates only the missing `admin-auth` tables (`users`, `user_roles`, `admin_credentials`, `rate_limits`, `admin_audit_logs`) with zero-trust RLS without altering `user_profiles`, `profiles`, `announcements`, or existing user records.
- **For a brand-new database only:** Execute `backend/schema.sql`.

## 2. Configure Server-Side Secrets (Arianet Dashboard or CLI)
Never put these inside the Android APK or `BuildConfig`:
```bash
arianet baas functions secrets set anheubxyoe0y14u5je9j \
  ARIANET_BAAS_URL=https://anheubxyoe0y14u5je9j.baas.arianet.app \
  ARIANET_BAAS_ANON_KEY=baas_pub_6lTJp5P86FQHe8y9oTbym7JAxC75MIWE \
  ARIANET_BAAS_SERVICE_ROLE_KEY=<your-service-role-key> \
  ADMIN_PHONE_NUMBER=09107677699
```
Optional (required only for SMS-verified admin phone number change inside the admin panel):
```bash
arianet baas functions secrets set anheubxyoe0y14u5je9j \
  ARIANET_SMS_TOKEN=<your-arianet-sms-token> \
  ARIANET_SMS_TEMPLATE=login
```

Do **NOT** set any default admin password — the main administrator personally creates the password on the very first login inside the app, and the server permanently locks `is_initialized = true`.

## 3. Deploy Edge Functions (Official Arianet CLI)
Arianet CLI deploys from `arianet/functions/<name>/index.ts` (already mirrored from `backend/functions/admin-auth/index.ts`). Pass **`--no-verify-jwt`** for `admin-auth` so initial `check_status`, `setup_password`, and `login` work before a user JWT exists (`get_info`, `change_password`, `request_phone_change`, and `verify_phone_change` strictly verify `Authorization: Bearer <user_jwt>` and `main_admin` role internally):
```bash
arianet baas functions deploy anheubxyoe0y14u5je9j admin-auth --no-verify-jwt
```
Verify deployment:
```bash
arianet baas functions list anheubxyoe0y14u5je9j
curl -X POST https://anheubxyoe0y14u5je9j.baas.arianet.app/functions/v1/admin-auth \
  -H "apikey: baas_pub_6lTJp5P86FQHe8y9oTbym7JAxC75MIWE" \
  -H "Content-Type: application/json" \
  -d '{"action":"check_status","phone":"09107677699"}'
```
Expected response before first-time password setup:
`{"ok":true,"is_admin_phone":true,"is_initialized":false}`

Optional (if also deploying admin dashboard operations):
```bash
arianet baas functions deploy anheubxyoe0y14u5je9j admin-panel
```
Do **NOT** modify, delete, or overwrite `admin-create-user`.

## 4. First-Time Main Administrator Setup (`09107677699`)
1. Open the RITA app and enter `09107677699` (or `+989107677699`) on the initial screen.
2. The app calls `admin-auth` (`check_status`). On the very first login (`is_initialized = false`), the one-time **ایجاد رمز عبور مدیر** screen appears with exactly two password fields (no OTP).
3. Choose and confirm a password (minimum 10 characters). `admin-auth` saves a salted PBKDF2-SHA256 hash and permanently sets `is_initialized = true`.
4. All future logins (even after reinstalling the app) open the password-only login screen. Password changes (`تغییر رمز عبور مدیر`) and SMS-verified admin phone number changes (`تغییر شماره مدیر`) are allowed only inside the authenticated admin dashboard.

## 5. Voice Calling STUN / TURN
- Default STUN: `stun:stun.l.google.com:19302`
- For reliable NAT traversal across mobile networks, provision a TURN server (e.g. coturn) and configure `RITA_TURN_URL`, `RITA_TURN_USERNAME`, `RITA_TURN_CREDENTIAL`.

## 6. Two-Device Verification Checklist
1. Register two separate verified phone numbers with real SMS OTP delivery.
2. Restore session after closing/reopening the app.
3. Update display name & profile photo (Photo Picker).
4. Verify Device A sees Device B **only** after saving B's number and tapping Contact Sync.
5. Verify an unrelated third registered user remains hidden.
6. Test real-time 1:1 messaging, delivery/read checkmarks, and unread counts.
7. Test WebRTC voice call (start, accept, reject, mute, speaker, end, call history).
8. Test user blocking and abuse reporting.
9. Test Admin password-only login (`09107677699`), password change, SMS-verified admin phone change, and verify normal users are rejected.
10. Confirm RLS denies unauthorized access to `messages`, `admin_credentials`, and `users`.

## Limitations & Notes
- Push notifications when the app is terminated require Firebase Cloud Messaging (FCM) configuration (`google-services.json` + server key) because Arianet BaaS provides WebSocket Realtime for foreground/active delivery.
- Video calling is architected cleanly via `VideoCallContract` for a future release and is marked «به‌زودی» without fake UI.
