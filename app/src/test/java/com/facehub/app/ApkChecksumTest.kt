package com.facehub.app

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ApkChecksumTest {
    @Test
    fun sha256MatchesKnownVector() {
        val file = File.createTempFile("facehub-checksum", ".apk")
        try {
            file.writeText("abc")
            assertEquals(
                "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                ApkChecksum.sha256(file)
            )
        } finally {
            file.delete()
        }
    }

    @Test
    fun modifiedFileProducesDifferentChecksum() {
        val file = File.createTempFile("facehub-checksum", ".apk")
        try {
            file.writeText("original")
            val original = ApkChecksum.sha256(file)
            file.writeText("modified")
            assertNotEquals(original, ApkChecksum.sha256(file))
        } finally {
            file.delete()
        }
    }
}
