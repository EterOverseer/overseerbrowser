package com.example

import com.example.update.AppUpdateChecker
import com.example.update.SemanticVersion
import com.example.update.UpdateCheckResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerUnitTest {

    @Test
    fun `semver comparison handles v-prefix and multi-digit minor versions`() {
        val v19 = SemanticVersion.parse("v1.9.0")!!
        val v110 = SemanticVersion.parse("1.10.0")!!
        val v1101 = SemanticVersion.parse("V1.10.1")!!
        val v200 = SemanticVersion.parse("2.0.0")!!

        assertTrue(v110 > v19)
        assertTrue(v1101 > v110)
        assertTrue(v200 > v1101)
        assertEquals(0, SemanticVersion.parse("v1.2.3")!!.compareTo(SemanticVersion.parse("1.2.3")!!))
        assertNull(SemanticVersion.parse("not-a-version"))
    }

    @Test
    fun `parser ignores drafts and prereleases and detects update accurately`() {
        val json = """
            [
              {
                "tag_name": "v2.0.0-beta.1",
                "name": "Beta",
                "draft": false,
                "prerelease": true,
                "html_url": "https://github.com/EterOverseer/Overseer-browser/releases/tag/v2.0.0-beta.1",
                "assets": []
              },
              {
                "tag_name": "v3.0.0",
                "name": "Draft",
                "draft": true,
                "prerelease": false,
                "html_url": "https://github.com/EterOverseer/Overseer-browser/releases/tag/v3.0.0",
                "assets": []
              },
              {
                "tag_name": "v1.10.0",
                "name": "Overseer-Browser v1.10.0",
                "body": "Bug fixes and streaming backup",
                "draft": false,
                "prerelease": false,
                "published_at": "2026-12-20T00:00:00Z",
                "html_url": "https://github.com/EterOverseer/Overseer-browser/releases/tag/v1.10.0",
                "assets": [
                  {
                    "name": "Overseer-Browser-v1.10.0.apk",
                    "browser_download_url": "https://github.com/EterOverseer/Overseer-browser/releases/download/v1.10.0/Overseer-Browser-v1.10.0.apk"
                  }
                ]
              },
              {
                "tag_name": "v1.9.0",
                "name": "Older",
                "draft": false,
                "prerelease": false,
                "html_url": "https://github.com/EterOverseer/Overseer-browser/releases/tag/v1.9.0",
                "assets": []
              }
            ]
        """.trimIndent()

        val releases = AppUpdateChecker.parseReleasesJson(json)
        assertNotNull(releases)
        assertEquals(2, releases!!.size)

        val avail = AppUpdateChecker.evaluateUpdate("1.9.0", releases)
        assertTrue(avail is UpdateCheckResult.UpdateAvailable)
        assertEquals("v1.10.0", (avail as UpdateCheckResult.UpdateAvailable).latestRelease.tagName)
        assertTrue(avail.latestRelease.apkDownloadUrl.endsWith(".apk"))

        val upToDate = AppUpdateChecker.evaluateUpdate("1.10.0", releases)
        assertTrue(upToDate is UpdateCheckResult.UpToDate)

        // Installed newer than latest published -> must NOT prompt downgrade.
        val newer = AppUpdateChecker.evaluateUpdate("1.11.0", releases)
        assertTrue(newer is UpdateCheckResult.InstalledNewer)
    }

    @Test
    fun `invalid json returns null safely`() {
        assertNull(AppUpdateChecker.parseReleasesJson(""))
        assertNull(AppUpdateChecker.parseReleasesJson("{not-an-array}"))
    }
    @Test
    fun `patch-only version changes do not trigger update notifications`() {
        val latest = AppUpdateChecker.parseReleasesJson(
            """[{"tag_name":"v1.10.9","draft":false,"prerelease":false,"html_url":"https://github.com/EterOverseer/Overseer-browser/releases/tag/v1.10.9"}]""",
        )!!
        assertTrue(AppUpdateChecker.evaluateUpdate("1.10.1", latest) is UpdateCheckResult.UpToDate)
        assertTrue(AppUpdateChecker.evaluateUpdate("1.10.9", latest) is UpdateCheckResult.UpToDate)
        assertTrue(AppUpdateChecker.evaluateUpdate("1.9.99", latest) is UpdateCheckResult.UpdateAvailable)
        assertTrue(AppUpdateChecker.evaluateUpdate("1.11.0", latest) is UpdateCheckResult.InstalledNewer)
        assertTrue(AppUpdateChecker.evaluateUpdate("invalid", latest) is UpdateCheckResult.UpToDate)
    }

}
