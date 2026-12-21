package com.example

import com.example.core.config.RitaConfig
import com.example.core.phone.CountryCodes
import com.example.core.phone.PhoneNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminAuthFlowTest {

    @Test
    fun adminPhoneConstants_matchUpdatedAdministratorIdentifier() {
        assertEquals("09107677699", RitaConfig.MAIN_ADMIN_PHONE_DISPLAY)
        assertEquals("09107677699", PhoneNormalizer.ADMIN_PHONE_NORMALIZED)
        assertEquals("+989107677699", PhoneNormalizer.ADMIN_PHONE_E164)
        // Support Imo contact must remain untouched
        assertEquals("0705856132", RitaConfig.SUPPORT_IMO_NUMBER)
    }

    @Test
    fun normalizeAdminPhone_normalizesAllAcceptedIranianVariants() {
        val variants = listOf(
            "09107677699",
            "9107677699",
            "+989107677699",
            "00989107677699",
            "989107677699",
            "+9809107677699",
            "009809107677699",
            "9809107677699",
            "۰۹۱۰۷۶۷۷۶۹۹",
            "٠٩١٠٧٦٧٧٦٩٩",
            "0910 767 7699",
            "+98 910-767-7699",
            "  09107677699  "
        )
        for (raw in variants) {
            assertEquals("Variant '$raw' must normalize to default admin identifier", "09107677699", PhoneNormalizer.normalizeAdminPhone(raw))
            assertTrue("Variant '$raw' must be detected as reserved admin phone", PhoneNormalizer.isAdminPhone(raw))
        }
    }

    @Test
    fun isAdminPhone_rejectsOldAdminAndOrdinaryAndNearMissNumbers() {
        val nonAdminNumbers = listOf(
            "",
            "   ",
            "0705856132",
            "+93705856132",
            "09123456789",
            "+989123456789",
            "09107677698",
            "09107677690",
            "091076776990",
            "009107677699",
            "+939107677699",
            "0989107677699"
        )
        for (raw in nonAdminNumbers) {
            assertFalse("Non-admin or near-miss number '$raw' must NOT match default admin identifier", PhoneNormalizer.isAdminPhone(raw))
        }
    }

    @Test
    fun isAdminPhone_supportsUpdatedVerifiedAdminPhone() {
        assertTrue(PhoneNormalizer.isAdminPhone("+989121112233", "09121112233"))
        assertTrue(PhoneNormalizer.isAdminPhone("۰۹۱۲ ۱۱۱ ۲۲۳۳", "+989121112233"))
        assertFalse(PhoneNormalizer.isAdminPhone("09107677699", "09121112233"))

        assertTrue(PhoneNormalizer.isAdminPhone("+93701234567", "0701234567"))
        assertFalse(PhoneNormalizer.isAdminPhone("09107677699", "0701234567"))
    }

    @Test
    fun adminPhone_validatesToExpectedIranianE164() {
        val iran = CountryCodes.all.first { it.isoCode == "IR" }
        val result = PhoneNormalizer.validateForCountry(iran, "09107677699")
        assertTrue(result.isValid)
        assertEquals("+989107677699", result.e164)
        assertTrue(PhoneNormalizer.isAdminPhone(result.e164!!))
    }

    @Test
    fun normalizeAdminPhone_preservesNonAdminInputWithoutFalseMatch() {
        assertEquals("09123456789", PhoneNormalizer.normalizeAdminPhone("۰۹۱۲-۳۴۵-۶۷۸۹"))
        assertEquals("+93701234567", PhoneNormalizer.normalizeAdminPhone("+93 70 123 4567"))
    }

    @Test
    fun toE164ForAdminPhone_convertsFormatsCorrectly() {
        assertEquals("+989107677699", PhoneNormalizer.toE164ForAdminPhone("09107677699"))
        assertEquals("+989107677699", PhoneNormalizer.toE164ForAdminPhone("+989107677699"))
        assertEquals("+989107677699", PhoneNormalizer.toE164ForAdminPhone("00989107677699"))
        assertEquals("+989107677699", PhoneNormalizer.toE164ForAdminPhone("۰۹۱۰ ۷۶۷ ۷۶۹۹"))
        assertEquals("+93701234567", PhoneNormalizer.toE164ForAdminPhone("0701234567"))
    }
}
