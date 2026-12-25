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
    fun acceptsOnlyDirectHttpsFacehubReleaseApkUrls() {
        assertTrue(isTrustedFacehubReleaseApkUrl(
            "https://github.com/cedgroup-bot/Facehub-v2/releases/download/v1.0.3/facehub-release.apk"
        ))
        assertFalse(isTrustedFacehubReleaseApkUrl(
            "http://github.com/cedgroup-bot/Facehub-v2/releases/download/v1.0.3/facehub-release.apk"
        ))
        assertFalse(isTrustedFacehubReleaseApkUrl(
            "https://evil.example/cedgroup-bot/Facehub-v2/releases/download/v1.0.3/facehub-release.apk"
        ))
        assertFalse(isTrustedFacehubReleaseApkUrl(
            "https://github.com/cedgroup-bot/Facehub-v2/releases/download/v1.0.3/facehub-release.apk?redirect=evil"
        ))
        assertFalse(isTrustedFacehubReleaseApkUrl(
            "https://github.com/cedgroup-bot/Facehub-v2/releases/v1.0.3/facehub-release.apk"
        ))
        assertFalse(isTrustedFacehubReleaseApkUrl(
            "https://github.com/cedgroup-bot/Facehub-v2/releases/download/v1.0.3/facehub-releaseXapk"
        ))
        assertFalse(isTrustedFacehubReleaseApkUrl(
            "https://user@github.com/cedgroup-bot/Facehub-v2/releases/download/v1.0.3/facehub-release.apk"
        ))
    }

    @Test
    fun computesKnownSha256Digest() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            sha256Bytes("abc".toByteArray())
        )
    }
    @Test
    fun verifiesManifestSignatureAndRejectsTampering() {
        val keyPair = java.security.KeyPairGenerator.getInstance("EC").apply {
            initialize(java.security.spec.ECGenParameterSpec("secp256r1"))
        }.generateKeyPair()
        val manifest = """{"versionCode":5,"versionName":"1.0.4"}""".toByteArray()
        val signer = java.security.Signature.getInstance("SHA256withECDSA")
        signer.initSign(keyPair.private)
        signer.update(manifest)
        val signatureHex = signer.sign().toHexString()
        val publicKeyHex = keyPair.public.encoded.toHexString()

        assertTrue(verifyManifestSignature(manifest, signatureHex, publicKeyHex))
        assertFalse(verifyManifestSignature(
            """{"versionCode":6,"versionName":"1.0.5"}""".toByteArray(),
            signatureHex,
            publicKeyHex
        ))
    }

    @Test
    fun rejectsUnknownKeysMalformedSignaturesAndMissingConfiguration() {
        val trusted = java.security.KeyPairGenerator.getInstance("EC").apply {
            initialize(java.security.spec.ECGenParameterSpec("secp256r1"))
        }.generateKeyPair()
        val unknown = java.security.KeyPairGenerator.getInstance("EC").apply {
            initialize(java.security.spec.ECGenParameterSpec("secp256r1"))
        }.generateKeyPair()
        val manifest = "signed manifest".toByteArray()
        val signer = java.security.Signature.getInstance("SHA256withECDSA")
        signer.initSign(trusted.private)
        signer.update(manifest)
        val signatureHex = signer.sign().toHexString()

        assertFalse(verifyManifestSignature(manifest, signatureHex, unknown.public.encoded.toHexString()))
        assertFalse(verifyManifestSignature(manifest, "not-hex", trusted.public.encoded.toHexString()))
        assertFalse(verifyManifestSignature(manifest, signatureHex, ""))
    }

    private fun ByteArray.toHexString(): String =
        joinToString("") { byte -> "%02x".format(byte) }

}
