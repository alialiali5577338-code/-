package com.example.core.phone

import com.google.i18n.phonenumbers.NumberParseException
import com.google.i18n.phonenumbers.PhoneNumberUtil
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberFormat
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberType
import java.security.MessageDigest

data class PhoneValidationResult(
    val isValid: Boolean,
    val e164: String? = null,
    val formattedNational: String = "",
    val errorMessageFa: String? = null
)

object PhoneNormalizer {
    private val phoneUtil: PhoneNumberUtil by lazy { PhoneNumberUtil.getInstance() }

    /** Converts Persian (۰-۹) and Arabic-Indic (٠-٩) digits to Latin digits (0-9). */
    fun toLatinDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '۰'..'۹' -> sb.append('0' + (ch - '۰'))
                in '٠'..'٩' -> sb.append('0' + (ch - '٠'))
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /** Formats Latin digits into Persian numerals for display where appropriate. */
    fun toPersianDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '0'..'9') sb.append('۰' + (ch - '0')) else sb.append(ch)
        }
        return sb.toString()
    }

    /**
     * Generates a real, locale-accurate mobile number example (without leading country code)
     * directly from Google libphonenumber for the selected country.
     */
    fun getExampleMobilePlaceholder(country: CountryCode): String {
        val example = phoneUtil.getExampleNumberForType(country.isoCode, PhoneNumberType.MOBILE)
            ?: phoneUtil.getExampleNumber(country.isoCode)
            ?: return when (country.isoCode) {
                "IR" -> "912 345 6789"
                "AF" -> "70 123 4567"
                else -> "700 123 456"
            }
        val intl = phoneUtil.format(example, PhoneNumberFormat.INTERNATIONAL)
        val withoutDial = intl.removePrefix(country.dialCode).trim()
        return withoutDial.ifBlank {
            phoneUtil.format(example, PhoneNumberFormat.NATIONAL).trimStart('0').trim()
        }
    }

    /**
     * Cleans user input to avoid duplicated calling codes and formats it cleanly as the user types.
     */
    fun formatNationalInput(country: CountryCode, rawInput: String): String {
        val stripped = stripCallingCodePrefix(country, rawInput)
        val digitsOnly = stripped.filter { it.isDigit() }.take(15)
        if (digitsOnly.isEmpty()) return ""

        val formatter = phoneUtil.getAsYouTypeFormatter(country.isoCode)
        var formatted = ""
        for (ch in digitsOnly) {
            formatted = formatter.inputDigit(ch)
        }
        return formatted
    }

    /**
     * Strips leading `+<code>`, `00<code>`, or repeated `<code>` prefixes while preserving valid local input.
     */
    private fun stripCallingCodePrefix(country: CountryCode, rawInput: String): String {
        val latin = toLatinDigits(rawInput)
            .replace(Regex("[\\s\\-().]"), "")
            .trim()
        val dialDigits = country.dialCode.removePrefix("+")
        val withoutExplicitPrefix = when {
            latin.startsWith("+${dialDigits}") -> latin.removePrefix("+${dialDigits}")
            latin.startsWith("00${dialDigits}") -> latin.removePrefix("00${dialDigits}")
            latin.startsWith("+") -> latin.drop(1)
            else -> latin
        }
        // Prevent duplicate bare calling code (e.g., typing 989123456789 while +98 is selected)
        if (withoutExplicitPrefix == latin && latin.startsWith(dialDigits) && latin.length > dialDigits.length + 6) {
            val candidateWithoutDial = latin.removePrefix(dialDigits)
            val nationalAsIsValid = try {
                val p = phoneUtil.parse("${country.dialCode}$latin", country.isoCode)
                phoneUtil.isValidNumberForRegion(p, country.isoCode)
            } catch (_: NumberParseException) { false }
            val strippedValid = try {
                val p = phoneUtil.parse("${country.dialCode}$candidateWithoutDial", country.isoCode)
                phoneUtil.isValidNumberForRegion(p, country.isoCode)
            } catch (_: NumberParseException) { false }
            if (!nationalAsIsValid && strippedValid) {
                return candidateWithoutDial
            }
        }
        return withoutExplicitPrefix
    }

    /**
     * Strict validation using Google libphonenumber for the selected country.
     * Returns Persian error messages when invalid, and never substitutes the placeholder.
     */
    fun validateForCountry(country: CountryCode, rawInput: String): PhoneValidationResult {
        val trimmed = toLatinDigits(rawInput).trim()
        if (trimmed.isEmpty()) {
            return PhoneValidationResult(
                isValid = false,
                errorMessageFa = "لطفاً شماره تلفن خود را وارد کنید."
            )
        }
        val cleanWithoutPrefix = stripCallingCodePrefix(country, trimmed)
            .filter { it.isDigit() }
        if (cleanWithoutPrefix.isEmpty()) {
            return PhoneValidationResult(
                isValid = false,
                errorMessageFa = "شماره تلفن واردشده معتبر نیست."
            )
        }

        // Handle leading zeros (e.g., 09123456789 in IR or 0701234567 in AF)
        val nationalNoZero = cleanWithoutPrefix.trimStart('0')
        val candidate = "${country.dialCode}$nationalNoZero"

        return try {
            val parsed = phoneUtil.parse(candidate, country.isoCode)
            if (phoneUtil.isValidNumberForRegion(parsed, country.isoCode)) {
                PhoneValidationResult(
                    isValid = true,
                    e164 = phoneUtil.format(parsed, PhoneNumberFormat.E164),
                    formattedNational = phoneUtil.format(parsed, PhoneNumberFormat.INTERNATIONAL)
                )
            } else {
                val example = getExampleMobilePlaceholder(country)
                PhoneValidationResult(
                    isValid = false,
                    errorMessageFa = "شماره تلفن برای کشور ${country.nameFa} معتبر نیست. مثال صحیح: ${country.dialCode} $example"
                )
            }
        } catch (_: NumberParseException) {
            val example = getExampleMobilePlaceholder(country)
            PhoneValidationResult(
                isValid = false,
                errorMessageFa = "فرمت شماره تلفن برای ${country.nameFa} نادرست است. مثال: ${country.dialCode} $example"
            )
        }
    }

    /** Normalizes a phone number into strict E.164 format (+[country][subscriber]). */
    fun normalizeToE164(rawNumber: String, defaultRegionIso: String = "IR"): String? {
        val cleaned = toLatinDigits(rawNumber)
            .replace(Regex("[\\s\\-().]"), "")
            .trim()
        if (cleaned.isEmpty()) return null
        val candidate = if (cleaned.startsWith("00")) "+${cleaned.drop(2)}" else cleaned
        return try {
            val parsed = phoneUtil.parse(candidate, defaultRegionIso)
            if (phoneUtil.isValidNumber(parsed)) {
                phoneUtil.format(parsed, PhoneNumberFormat.E164)
            } else {
                null
            }
        } catch (_: NumberParseException) {
            null
        }
    }

    /** Combines a selected country dial code and local phone input into strict E.164. */
    fun combineAndNormalize(country: CountryCode, localInput: String): String? =
        validateForCountry(country, localInput).e164

    const val ADMIN_PHONE_NORMALIZED = "09107677699"
    const val ADMIN_PHONE_E164 = "+989107677699"

    /**
     * Consistently normalizes local or international variants of the default administrator identifier
     * (09107677699, 9107677699, +989107677699, 00989107677699, Persian digits) to "09107677699".
     * NOTE: Used only to route to the server-side `admin-auth` endpoint; NEVER grants admin access!
     */
    fun normalizeAdminPhone(rawInput: String): String {
        val cleaned = toLatinDigits(rawInput)
            .replace(Regex("[\\s\\-().]"), "")
            .trim()
        return when (cleaned) {
            "+989107677699",
            "00989107677699",
            "989107677699",
            "+9809107677699",
            "009809107677699",
            "9809107677699",
            "9107677699",
            "09107677699" -> ADMIN_PHONE_NORMALIZED
            else -> cleaned
        }
    }

    /**
     * Normalizes an arbitrary Iranian (+98), Afghan (+93), or international E.164 phone number
     * to a consistent routing identifier for comparing against a server-updated admin phone.
     */
    fun normalizeGenericAdminPhone(rawInput: String): String {
        val cleaned = toLatinDigits(rawInput)
            .replace(Regex("[\\s\\-().]"), "")
            .trim()
        if (cleaned.isEmpty()) return ""
        val irMatch = Regex("^(?:\\+98|0098|98)?0?(9\\d{9})$").matchEntire(cleaned)
        if (irMatch != null) return "0${irMatch.groupValues[1]}"
        val afMatch = Regex("^(?:\\+93|0093|93)?0?(7\\d{8})$").matchEntire(cleaned)
        if (afMatch != null) return "0${afMatch.groupValues[1]}"
        val intl = if (cleaned.startsWith("00")) "+${cleaned.drop(2)}" else cleaned
        return intl
    }

    /**
     * Returns true if the input matches the reserved administrator phone identifier
     * (defaults to 09107677699; also supports a non-secret cached phone updated inside the admin panel).
     */
    fun isAdminPhone(
        rawInput: String,
        knownAdminPhone: String = ADMIN_PHONE_NORMALIZED
    ): Boolean {
        val normalizedTarget = normalizeGenericAdminPhone(knownAdminPhone.ifBlank { ADMIN_PHONE_NORMALIZED })
        if (normalizedTarget == ADMIN_PHONE_NORMALIZED) {
            return normalizeAdminPhone(rawInput) == ADMIN_PHONE_NORMALIZED
        }
        val normalizedInput = normalizeGenericAdminPhone(rawInput)
        return normalizedInput.isNotEmpty() && normalizedInput == normalizedTarget
    }

    /**
     * Converts an Iranian (09...), Afghan (07...), or international admin phone string into strict E.164
     * for Arianet GoTrue password sign-in (`POST /auth/v1/token?grant_type=password`).
     */
    fun toE164ForAdminPhone(rawInput: String): String {
        val cleaned = toLatinDigits(rawInput)
            .replace(Regex("[\\s\\-().]"), "")
            .trim()
        if (cleaned.isEmpty()) return ""
        val irMatch = Regex("^(?:\\+98|0098|98)?0?(9\\d{9})$").matchEntire(cleaned)
        if (irMatch != null) return "+98${irMatch.groupValues[1]}"
        val afMatch = Regex("^(?:\\+93|0093|93)?0?(7\\d{8})$").matchEntire(cleaned)
        if (afMatch != null) return "+93${afMatch.groupValues[1]}"
        return if (cleaned.startsWith("00")) "+${cleaned.drop(2)}" else cleaned
    }

    /** Privacy-preserving SHA-256 hex hash of normalized E.164 number. */
    fun sha256Hex(e164: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(e164.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
