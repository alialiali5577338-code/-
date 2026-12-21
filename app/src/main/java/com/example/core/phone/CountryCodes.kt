package com.example.core.phone

import com.google.i18n.phonenumbers.PhoneNumberUtil
import java.util.Locale

data class CountryCode(
    val isoCode: String,
    val dialCode: String,
    val nameFa: String,
    val nameEn: String,
    val flagEmoji: String
)

object CountryCodes {
    private val curatedPersianNames: Map<String, String> = mapOf(
        "AF" to "افغانستان",
        "IR" to "ایران",
        "PK" to "پاکستان",
        "TJ" to "تاجیکستان",
        "UZ" to "ازبکستان",
        "TM" to "ترکمنستان",
        "TR" to "ترکیه",
        "AE" to "امارات متحده عربی",
        "SA" to "عربستان سعودی",
        "IQ" to "عراق",
        "OM" to "عمان",
        "QA" to "قطر",
        "KW" to "کویت",
        "BH" to "بحرین",
        "SY" to "سوریه",
        "LB" to "لبنان",
        "JO" to "اردن",
        "EG" to "مصر",
        "AZ" to "آذربایجان",
        "AM" to "ارمنستان",
        "GE" to "گرجستان",
        "KZ" to "قزاقستان",
        "KG" to "قرقیزستان",
        "IN" to "هند",
        "CN" to "چین",
        "JP" to "ژاپن",
        "KR" to "کره جنوبی",
        "MY" to "مالزی",
        "ID" to "اندونزی",
        "RU" to "روسیه",
        "UA" to "اوکراین",
        "DE" to "آلمان",
        "GB" to "بریتانیا",
        "FR" to "فرانسه",
        "IT" to "ایتالیا",
        "ES" to "اسپانیا",
        "NL" to "هلند",
        "BE" to "بلژیک",
        "CH" to "سوئیس",
        "AT" to "اتریش",
        "SE" to "سوئد",
        "NO" to "نروژ",
        "DK" to "دانمارک",
        "FI" to "فنلاند",
        "PL" to "لهستان",
        "GR" to "یونان",
        "PT" to "پرتغال",
        "IE" to "ایرلند",
        "US" to "ایالات متحده",
        "CA" to "کانادا",
        "AU" to "استرالیا",
        "NZ" to "نیوزیلند",
        "BR" to "برزیل",
        "MX" to "مکزیک",
        "AR" to "آرژانتین",
        "ZA" to "آفریقای جنوبی",
        "NG" to "نیجریه",
        "KE" to "کنیا",
        "MA" to "مراکش",
        "DZ" to "الجزایر",
        "TN" to "تونس",
        "SG" to "سنگاپور",
        "TH" to "تایلند",
        "PH" to "فیلیپین",
        "BD" to "بنگلادش",
        "LK" to "سری‌لانکا",
        "NP" to "نپال"
    )

    private val priorityOrder = listOf(
        "IR", "AF", "PK", "TJ", "TR", "AE", "IQ", "OM", "QA", "SA", "DE", "GB", "SE", "NL", "US", "CA", "AU"
    )

    /** Generates a regional indicator flag emoji from a 2-letter ISO-3166 region code. */
    fun flagForIso(isoCode: String): String {
        if (isoCode.length != 2) return "\uD83C\uDF10"
        val upper = isoCode.uppercase(Locale.US)
        val first = Character.codePointAt(upper, 0) - 0x41 + 0x1F1E6
        val second = Character.codePointAt(upper, 1) - 0x41 + 0x1F1E6
        return String(Character.toChars(first)) + String(Character.toChars(second))
    }

    val all: List<CountryCode> by lazy {
        val phoneUtil = PhoneNumberUtil.getInstance()
        val persianLocale = Locale("fa")
        val regions = phoneUtil.supportedRegions
            .filter { it.length == 2 && phoneUtil.getCountryCodeForRegion(it) > 0 }

        val built = regions.map { iso ->
            val dial = "+${phoneUtil.getCountryCodeForRegion(iso)}"
            val locale = Locale("", iso)
            val faName = curatedPersianNames[iso]
                ?: locale.getDisplayCountry(persianLocale).takeIf { it.isNotBlank() && it != iso }
                ?: locale.getDisplayCountry(Locale.ENGLISH)
            val enName = locale.getDisplayCountry(Locale.ENGLISH).ifBlank { iso }
            CountryCode(
                isoCode = iso,
                dialCode = dial,
                nameFa = faName,
                nameEn = enName,
                flagEmoji = flagForIso(iso)
            )
        }

        val priorityIndex = priorityOrder.withIndex().associate { it.value to it.index }
        built.sortedWith(
            compareBy<CountryCode> { priorityIndex[it.isoCode] ?: Int.MAX_VALUE }
                .thenBy { it.nameFa }
        )
    }

    val default: CountryCode by lazy {
        all.firstOrNull { it.isoCode == "IR" } ?: all.first()
    }

    fun findByIso(iso: String): CountryCode? =
        all.firstOrNull { it.isoCode.equals(iso, ignoreCase = true) }
}
