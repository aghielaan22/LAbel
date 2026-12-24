package com.aghielaan22.label

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateUrlPolicyTest {
    @Test
    fun allowsOnlyHttpsGitHubReleaseHosts() {
        assertTrue(UpdateUrlPolicy.isAllowedUpdateUrl("https://github.com/aghielaan22/LAbel/releases/download/v1.3.4/app-release.apk"))
        assertTrue(UpdateUrlPolicy.isAllowedUpdateUrl("https://objects.githubusercontent.com/github-production-release-asset/123"))
        assertTrue(UpdateUrlPolicy.isAllowedUpdateUrl("https://release-assets.githubusercontent.com/asset/123"))

        assertFalse(UpdateUrlPolicy.isAllowedUpdateUrl("http://github.com/aghielaan22/LAbel/releases/latest"))
        assertFalse(UpdateUrlPolicy.isAllowedUpdateUrl("https://evil.example.com/app-release.apk"))
        assertFalse(UpdateUrlPolicy.isAllowedUpdateUrl("https://github.com@evil.example.com/app-release.apk"))
    }
}
