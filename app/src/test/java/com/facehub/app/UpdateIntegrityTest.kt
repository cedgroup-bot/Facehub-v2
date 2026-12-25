package com.facehub.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateIntegrityTest {
    @Test
    fun acceptsOnlyAFullSha256HexDigest() {
        assertTrue(isValidSha256("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"))
        assertTrue(isValidSha256("BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD"))
        assertFalse(isValidSha256(""))
        assertFalse(isValidSha256("abc123"))
        assertFalse(isValidSha256("g".repeat(64)))
    }

    @Test
    fun computesKnownSha256Digest() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            sha256Bytes("abc".toByteArray())
        )
    }
}
