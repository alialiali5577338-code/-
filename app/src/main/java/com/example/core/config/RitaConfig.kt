package com.example.core.config

import com.example.BuildConfig

object RitaConfig {
    val arianetUrl: String = BuildConfig.ARIANET_URL.trimEnd('/')
    val projectRef: String = BuildConfig.ARIANET_PROJECT_REF
    val publishableKey: String = BuildConfig.ARIANET_PUBLISHABLE_KEY
    val realtimeUrl: String = BuildConfig.ARIANET_REALTIME_URL

    // Dedicated admin identifier (NOT a password or privilege grant — role is strictly verified server-side!)
    const val MAIN_ADMIN_PHONE_DISPLAY = "09107677699"

    // Exact SMS Template configured on Arianet SMS provider
    const val SMS_TEMPLATE_PREVIEW = "سلام، کد تأیید شما برای ورود به برنامه ریتا: {code}"

    // Support contacts
    const val SUPPORT_IMO_NUMBER = "0705856132"
    const val SUPPORT_DIRECT_NUMBER = "09107677699"
    const val SUPPORT_WHATSAPP_E164 = "989107677699"

    // Exact About Us information
    const val APP_NAME_FA = "ریتا"
    const val APP_NAME_EN = "RITA"
    const val CREATOR_NAME = "شیرعلی اکبری"
    const val CREATOR_LOCATION = "ولایت غور، ولسوالی تیوره، قریه سرپنک"

    // Default STUN ICE servers for WebRTC voice calling
    val defaultStunServers = listOf(
        "stun:stun.l.google.com:19302",
        "stun:stun1.l.google.com:19302"
    )

    // Edge Function routes (admin-create-user is intentionally untouched)
    const val FN_PHONE_OTP = "/functions/v1/phone_otp_auth"
    const val FN_ADMIN_AUTH = "/functions/v1/admin-auth"
    const val FN_ADMIN_PANEL = "/functions/v1/admin-panel"
    const val FN_CONTACT_MATCH = "/functions/v1/contact-match"
    const val FN_EXACT_SEARCH = "/functions/v1/exact-phone-search"
}
