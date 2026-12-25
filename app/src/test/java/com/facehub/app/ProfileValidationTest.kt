package com.facehub.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ProfileValidationTest {
    @Test
    fun normalizesUsernameForSaving() {
        assertEquals("cedrick_123", ProfileValidation.normalizeUsername("  @Cedrick_123  "))
    }

    @Test
    fun normalizesUsernameForLookup() {
        assertEquals("facehub_user", ProfileValidation.normalizeLookupUsername("@Facehub_User"))
    }

    @Test
    fun rejectsUsernameOutsideAllowedFormat() {
        listOf("ab", "a".repeat(25), "has space", "bad-name", "name!", "").forEach { value ->
            assertThrows(IllegalArgumentException::class.java) {
                ProfileValidation.normalizeUsername(value)
            }
        }
    }

    @Test
    fun acceptsDisplayNameAtSixtyUnicodeCodePoints() {
        val name = "😀".repeat(60)
        val result = ProfileValidation.validate("member_123", name, "")
        assertEquals(name, result.displayName)
    }

    @Test
    fun rejectsDisplayNameOverSixtyUnicodeCodePoints() {
        assertThrows(IllegalArgumentException::class.java) {
            ProfileValidation.validate("member_123", "😀".repeat(61), "")
        }
    }

    @Test
    fun trimsProfileFieldsAndAcceptsBioAtLimit() {
        val bio = "😀".repeat(300)
        val result = ProfileValidation.validate("  @Member_123 ", "  Facehub Member  ", " $bio ")
        assertEquals("member_123", result.username)
        assertEquals("Facehub Member", result.displayName)
        assertEquals(bio, result.bio)
    }

    @Test
    fun rejectsBioOverThreeHundredUnicodeCodePoints() {
        assertThrows(IllegalArgumentException::class.java) {
            ProfileValidation.validate("member_123", "Facehub Member", "😀".repeat(301))
        }
    }

    @Test
    fun rejectsBlankDisplayName() {
        assertThrows(IllegalArgumentException::class.java) {
            ProfileValidation.validate("member_123", "   ", "")
        }
    }
}
