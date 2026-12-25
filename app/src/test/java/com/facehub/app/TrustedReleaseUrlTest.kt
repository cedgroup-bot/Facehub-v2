package com.facehub.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrustedReleaseUrlTest {
    @Test
    fun acceptsOnlyCanonicalGithubReleaseApkUrl() {
        assertTrue(isTrustedReleaseApkUrl(
            "https://github.com/cedgroup-bot/Facehub-v2/releases/download/v1.0.3/facehub-release.apk"
        ))
    }

    @Test
    fun rejectsUntrustedHostsAndNonStandardPorts() {
        assertFalse(isTrustedReleaseApkUrl(
            "https://evil.example/cedgroup-bot/Facehub-v2/releases/download/v1.0.3/facehub-release.apk"
        ))
        assertFalse(isTrustedReleaseApkUrl(
            "https://github.com:8443/cedgroup-bot/Facehub-v2/releases/download/v1.0.3/facehub-release.apk"
        ))
    }

    @Test
    fun rejectsCredentialsQueriesFragmentsAndUnexpectedPaths() {
        assertFalse(isTrustedReleaseApkUrl(
            "https://user@github.com/cedgroup-bot/Facehub-v2/releases/download/v1.0.3/facehub-release.apk"
        ))
        assertFalse(isTrustedReleaseApkUrl(
            "https://github.com/cedgroup-bot/Facehub-v2/releases/download/v1.0.3/facehub-release.apk?redirect=other"
        ))
        assertFalse(isTrustedReleaseApkUrl(
            "https://github.com/cedgroup-bot/Facehub-v2/releases/download/v1.0.3/other.apk"
        ))
    }
}
