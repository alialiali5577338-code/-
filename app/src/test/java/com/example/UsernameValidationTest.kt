package com.example

import com.example.core.validation.UsernameValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UsernameValidationTest {

    @Test
    fun normalize_handlesEnglishPersianArabicVariantsAndDigits() {
        assertEquals("ali_akbari", UsernameValidator.normalize("  @Ali_Akbari  "))
        assertEquals("user_123", UsernameValidator.normalize("User_۱۲۳"))
        assertEquals("rita_99", UsernameValidator.normalize("@RITA_٩٩"))
        assertEquals("علی_اکبری", UsernameValidator.normalize("  @علي_اکبری  "))
        assertEquals("کریم_۱۲۳".replace("۱۲۳", "123"), UsernameValidator.normalize("كريم_۱۲۳"))
        assertEquals("زهرا_ه", UsernameValidator.normalize("زهرا_ة"))
    }

    @Test
    fun validate_acceptsEnglishPersianAndMixedUsernames() {
        val valid = listOf(
            "ali",
            "ali_akbari",
            "user_123",
            "shirali2026",
            "a1_b2",
            "علی",
            "علی_اکبری",
            "شیرعلی_2026",
            "ریتا_user",
            "محمد۱۲۳",
            "آرش_غور"
        )
        for (name in valid) {
            val res = UsernameValidator.validate(name)
            assertTrue("Expected '$name' to be valid (error=${res.errorMessageFa})", res.isValid)
            assertNull(res.errorMessageFa)
        }
    }

    @Test
    fun containsPersian_detectsScriptAccurately() {
        assertTrue(UsernameValidator.containsPersian("علی_اکبری"))
        assertTrue(UsernameValidator.containsPersian("علي123"))
        assertFalse(UsernameValidator.containsPersian("ali_akbari"))
        assertFalse(UsernameValidator.containsPersian("user_123"))
    }

    @Test
    fun validate_rejectsInvalidLengthCharactersAndEdges() {
        val invalid = listOf(
            "",
            "   ",
            "ab",
            "عل",
            "a".repeat(25),
            "ا".repeat(25),
            "12345",
            "۱۲۳۴۵",
            "___",
            "_ali",
            "ali_",
            "_علی",
            "علی_",
            "ali akbari",
            "علی اکبری",
            "ali-akbari",
            "ali.akbari",
            "ali@123"
        )
        for (name in invalid) {
            val res = UsernameValidator.validate(name)
            assertFalse("Expected '$name' to be rejected", res.isValid)
            assertNotNull(res.errorMessageFa)
        }
    }

    @Test
    fun validate_rejectsEnglishAndPersianReservedUsernames() {
        val reserved = listOf("admin", "Administrator", "@main_admin", "rita", "support", "modir", "مدیر", "ادمین", "ریتا", "پشتیبانی")
        for (name in reserved) {
            val res = UsernameValidator.validate(name)
            assertFalse("Expected reserved username '$name' to be rejected", res.isValid)
            assertTrue(res.errorMessageFa!!.contains("رزرو"))
        }
    }
}
