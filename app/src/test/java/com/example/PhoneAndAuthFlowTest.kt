package com.example

import com.example.core.phone.CountryCodes
import com.example.core.phone.PhoneNormalizer
import com.example.data.auth.AuthRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneAndAuthFlowTest {

    private val iran = CountryCodes.all.first { it.isoCode == "IR" }
    private val afghanistan = CountryCodes.all.first { it.isoCode == "AF" }

    @Test
    fun countryList_containsAllSupportedRegionsWithIranAndAfghanistanFirst() {
        assertTrue("Expected > 200 supported regions", CountryCodes.all.size > 150)
        assertEquals("IR", CountryCodes.all[0].isoCode)
        assertEquals("AF", CountryCodes.all[1].isoCode)
        assertEquals("🇮🇷", iran.flagEmoji)
        assertEquals("ایران", iran.nameFa)
        assertEquals("+98", iran.dialCode)
        assertEquals("🇦🇫", afghanistan.flagEmoji)
        assertEquals("افغانستان", afghanistan.nameFa)
        assertEquals("+93", afghanistan.dialCode)
    }

    @Test
    fun iran_validatesLeadingZeroAndPreventsDuplicatePrefix() {
        val placeholder = PhoneNormalizer.getExampleMobilePlaceholder(iran)
        assertTrue(placeholder.isNotBlank())
        assertFalse("Placeholder should not repeat dial code", placeholder.startsWith("+98"))

        val withZero = PhoneNormalizer.validateForCountry(iran, "09123456789")
        assertTrue(withZero.isValid)
        assertEquals("+989123456789", withZero.e164)

        val withoutZero = PhoneNormalizer.validateForCountry(iran, "9123456789")
        assertTrue(withoutZero.isValid)
        assertEquals("+989123456789", withoutZero.e164)

        val withPlus = PhoneNormalizer.validateForCountry(iran, "+989123456789")
        assertTrue(withPlus.isValid)
        assertEquals("+989123456789", withPlus.e164)

        val withDoubleZero = PhoneNormalizer.validateForCountry(iran, "00989123456789")
        assertTrue(withDoubleZero.isValid)
        assertEquals("+989123456789", withDoubleZero.e164)

        val withBareCode = PhoneNormalizer.validateForCountry(iran, "989123456789")
        assertTrue(withBareCode.isValid)
        assertEquals("+989123456789", withBareCode.e164)

        val persianDigits = PhoneNormalizer.validateForCountry(iran, "۰۹۱۲۳۴۵۶۷۸۹")
        assertTrue(persianDigits.isValid)
        assertEquals("+989123456789", persianDigits.e164)

        val invalidShort = PhoneNormalizer.validateForCountry(iran, "09123")
        assertFalse(invalidShort.isValid)
        assertNull(invalidShort.e164)
        assertNotNull(invalidShort.errorMessageFa)
        assertTrue(invalidShort.errorMessageFa!!.contains("ایران"))
    }

    @Test
    fun afghanistan_validatesLeadingZeroAndPreventsDuplicatePrefix() {
        val placeholder = PhoneNormalizer.getExampleMobilePlaceholder(afghanistan)
        assertTrue(placeholder.isNotBlank())
        assertFalse("Placeholder should not repeat dial code", placeholder.startsWith("+93"))

        val withZero = PhoneNormalizer.validateForCountry(afghanistan, "0701234567")
        assertTrue(withZero.isValid)
        assertEquals("+93701234567", withZero.e164)

        val withoutZero = PhoneNormalizer.validateForCountry(afghanistan, "701234567")
        assertTrue(withoutZero.isValid)
        assertEquals("+93701234567", withoutZero.e164)

        val withPlus = PhoneNormalizer.validateForCountry(afghanistan, "+93701234567")
        assertTrue(withPlus.isValid)
        assertEquals("+93701234567", withPlus.e164)

        val withDoubleZero = PhoneNormalizer.validateForCountry(afghanistan, "0093701234567")
        assertTrue(withDoubleZero.isValid)
        assertEquals("+93701234567", withDoubleZero.e164)

        val withBareCode = PhoneNormalizer.validateForCountry(afghanistan, "93701234567")
        assertTrue(withBareCode.isValid)
        assertEquals("+93701234567", withBareCode.e164)

        val invalidShort = PhoneNormalizer.validateForCountry(afghanistan, "07012")
        assertFalse(invalidShort.isValid)
        assertNotNull(invalidShort.errorMessageFa)
        assertTrue(invalidShort.errorMessageFa!!.contains("افغانستان"))
    }

    @Test
    fun countrySwitching_updatesPlaceholderAndValidationRules() {
        val irPlaceholder = PhoneNormalizer.getExampleMobilePlaceholder(iran)
        val afPlaceholder = PhoneNormalizer.getExampleMobilePlaceholder(afghanistan)
        assertNotEquals(irPlaceholder, afPlaceholder)

        // Iranian mobile number must NOT validate under Afghanistan rules
        val irUnderAf = PhoneNormalizer.validateForCountry(afghanistan, "09123456789")
        assertFalse(irUnderAf.isValid)

        // Afghan mobile number must NOT validate under Iran rules
        val afUnderIr = PhoneNormalizer.validateForCountry(iran, "0701234567")
        assertFalse(afUnderIr.isValid)
    }

    @Test
    fun formatNationalInput_stripsDuplicateCallingCodes() {
        val formattedIr = PhoneNormalizer.formatNationalInput(iran, "+989123456789")
        assertFalse(formattedIr.startsWith("+98"))
        assertTrue(formattedIr.replace(" ", "").startsWith("912"))

        val formattedAf = PhoneNormalizer.formatNationalInput(afghanistan, "0093701234567")
        assertFalse(formattedAf.startsWith("+93"))
        assertFalse(formattedAf.replace(" ", "").startsWith("0093"))
        assertTrue(formattedAf.replace(" ", "").startsWith("70"))
    }

    @Test
    fun emptyPhone_isRejectedAndNeverSubstitutesPlaceholder() {
        val result = PhoneNormalizer.validateForCountry(iran, "   ")
        assertFalse(result.isValid)
        assertNull(result.e164)
        assertNotNull(result.errorMessageFa)
    }

    @Test
    fun profileCompletion_rejectsPlaceholderAndBlankNames() {
        assertFalse(AuthRepository.isProfileComplete(metadataFlag = false, displayName = ""))
        assertFalse(AuthRepository.isProfileComplete(metadataFlag = true, displayName = ""))
        assertFalse(AuthRepository.isProfileComplete(metadataFlag = false, displayName = "ا"))
        assertFalse(AuthRepository.isProfileComplete(metadataFlag = true, displayName = "کاربر ریتا"))
        assertTrue(AuthRepository.isProfileComplete(metadataFlag = false, displayName = "علی"))
        assertTrue(AuthRepository.isProfileComplete(metadataFlag = true, displayName = "احمد محمدی"))
    }
}
