package com.example.core.validation

import com.example.core.phone.PhoneNormalizer

data class UsernameValidationResult(
    val isValid: Boolean,
    val normalized: String = "",
    val errorMessageFa: String? = null
)

object UsernameValidator {
    private const val MIN_LENGTH = 3
    private const val MAX_LENGTH = 24

    // English lowercase letters (a-z), standard Persian letters, ASCII digits (0-9), and underscore (_)
    private const val PERSIAN_LETTERS_CLASS =
        "\\u0621-\\u0628\\u062A-\\u063A\\u0641-\\u064A\\u067E\\u0686\\u0698\\u06A9\\u06AF\\u06CC"
    private val ALLOWED_REGEX = Regex("^[a-z0-9_$PERSIAN_LETTERS_CLASS]+$")
    private val HAS_LETTER_REGEX = Regex("[a-z$PERSIAN_LETTERS_CLASS]")
    private val CONTAINS_PERSIAN_REGEX = Regex("[$PERSIAN_LETTERS_CLASS]")

    private val RESERVED_USERNAMES = setOf(
        // English reserved handles
        "admin",
        "administrator",
        "main_admin",
        "modir",
        "moderator",
        "rita",
        "rita_official",
        "official",
        "support",
        "help",
        "root",
        "system",
        "security",
        // Persian reserved handles
        "مدیر",
        "ادمین",
        "ریتا",
        "پشتیبانی",
        "سیستم",
        "امنیت"
    )

    /**
     * Normalizes a Persian or English username consistently so visually equivalent variants
     * map to the same canonical value for uniqueness checks:
     * - Trims outer whitespace and removes leading '@'
     * - Converts Persian (۰-۹) and Arabic-Indic (٠-٩) digits to Latin digits (0-9)
     * - Normalizes Arabic Kaf/Yeh/Teh-Marbuta/Alef-variants to standard Persian equivalents
     * - Lowercases ASCII letters
     */
    fun normalize(rawInput: String): String {
        val trimmed = PhoneNormalizer.toLatinDigits(rawInput)
            .trim()
            .removePrefix("@")
        val sb = StringBuilder(trimmed.length)
        for (ch in trimmed) {
            when (ch) {
                'ك', 'ک' -> sb.append('ک')
                'ي', 'ى', 'ی' -> sb.append('ی')
                'ة', 'ۀ' -> sb.append('ه')
                'أ', 'إ' -> sb.append('ا')
                else -> sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString()
    }

    /** Returns true when the text contains at least one Persian letter (useful for RTL/LTR input alignment). */
    fun containsPersian(rawInput: String): Boolean =
        CONTAINS_PERSIAN_REGEX.containsMatchIn(normalize(rawInput))

    /** Validates both Persian and English usernames and returns clear Persian error messages. */
    fun validate(rawInput: String): UsernameValidationResult {
        val normalized = normalize(rawInput)
        if (normalized.isBlank()) {
            return UsernameValidationResult(
                isValid = false,
                errorMessageFa = "لطفاً نام کاربری مورد نظر خود را وارد کنید."
            )
        }
        if (normalized.length < MIN_LENGTH) {
            return UsernameValidationResult(
                isValid = false,
                normalized = normalized,
                errorMessageFa = "نام کاربری باید حداقل ۳ کاراکتر باشد."
            )
        }
        if (normalized.length > MAX_LENGTH) {
            return UsernameValidationResult(
                isValid = false,
                normalized = normalized,
                errorMessageFa = "نام کاربری نمی‌تواند بیشتر از ۲۴ کاراکتر باشد."
            )
        }
        if (!ALLOWED_REGEX.matches(normalized)) {
            return UsernameValidationResult(
                isValid = false,
                normalized = normalized,
                errorMessageFa = "نام کاربری فقط می‌تواند شامل حروف فارسی یا انگلیسی، عدد و خط زیر (_) بدون فاصله باشد."
            )
        }
        if (!HAS_LETTER_REGEX.containsMatchIn(normalized)) {
            return UsernameValidationResult(
                isValid = false,
                normalized = normalized,
                errorMessageFa = "نام کاربری باید حداقل شامل یک حرف فارسی یا انگلیسی باشد."
            )
        }
        if (normalized.startsWith("_") || normalized.endsWith("_")) {
            return UsernameValidationResult(
                isValid = false,
                normalized = normalized,
                errorMessageFa = "نام کاربری نمی‌تواند با خط زیر (_) شروع یا تمام شود."
            )
        }
        if (normalized in RESERVED_USERNAMES) {
            return UsernameValidationResult(
                isValid = false,
                normalized = normalized,
                errorMessageFa = "این نام کاربری رزرو شده است. لطفاً نام دیگری انتخاب کنید."
            )
        }
        return UsernameValidationResult(isValid = true, normalized = normalized)
    }
}
