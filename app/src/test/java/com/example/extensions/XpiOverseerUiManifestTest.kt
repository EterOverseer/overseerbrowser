package com.example.extensions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.ByteArrayInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class XpiOverseerUiManifestTest {

    @Test
    fun signedXpiParsesAddAndReplaceContributionsWithoutChangingWebExtensionManifest() {
        val webExtensionManifest = """
            {
              "manifest_version": 2,
              "name": "Manga Workflow Tools",
              "version": "1.0.0",
              "browser_action": { "default_title": "Manga Workflow Tools", "default_popup": "popup.html" },
              "browser_specific_settings": {
                "gecko": { "id": "manga-tools@example.org" }
              }
            }
        """.trimIndent()
        val overseerManifest = """
            {
              "apiVersion": 1,
              "contributions": [
                {
                  "id": "auto-translate",
                  "surface": "manga.save.actions",
                  "mode": "add",
                  "title": "Auto Translate"
                },
                {
                  "id": "replace-quick-scan",
                  "surface": "manga.save.actions",
                  "mode": "replace",
                  "target": "quick_scan",
                  "title": "Translate-aware Scan"
                },
                {
                  "id": "unsupported-target",
                  "surface": "manga.save.actions",
                  "mode": "replace",
                  "target": "delete-everything",
                  "title": "Unsupported"
                }
              ]
            }
        """.trimIndent()
        val xpi = buildSignedXpi(
            "manifest.json" to webExtensionManifest.toByteArray(),
            "overseer.json" to overseerManifest.toByteArray(),
            "META-INF/mozilla.sf" to "Signature-Version: 1.0".toByteArray(),
            "META-INF/mozilla.rsa" to byteArrayOf(0x30, 0x03),
        )

        val result = XpiValidator.validateStream(ByteArrayInputStream(xpi))

        assertTrue("Expected a signed XPI to validate, got $result", result is XpiValidationResult.Valid)
        val preview = (result as XpiValidationResult.Valid).preview
        assertEquals("manga-tools@example.org", preview.id)
        assertEquals(2, preview.uiContributions.size)
        assertEquals(
            setOf("auto-translate", "replace-quick-scan"),
            preview.uiContributions.map { it.contributionId }.toSet(),
        )
        assertEquals(
            MangaSaveActionIds.QUICK_SCAN,
            preview.uiContributions.single { it.mode == ExtensionUiContributionMode.REPLACE }.targetActionId,
        )
    }

    @Test
    fun unsupportedOverseerApiVersionIsIgnoredAndDoesNotBlockNormalXpi() {
        val webExtensionManifest = """
            {
              "manifest_version": 2,
              "name": "Standard Addon",
              "version": "1.0.0",
              "browser_specific_settings": {
                "gecko": { "id": "standard@example.org" }
              }
            }
        """.trimIndent()
        val overseerManifest = """
            {
              "apiVersion": 99,
              "contributions": [
                {
                  "id": "future-feature",
                  "surface": "manga.save.actions",
                  "mode": "add",
                  "title": "Future"
                }
              ]
            }
        """.trimIndent()
        val xpi = buildSignedXpi(
            "manifest.json" to webExtensionManifest.toByteArray(),
            "overseer.json" to overseerManifest.toByteArray(),
            "META-INF/mozilla.sf" to "Signature-Version: 1.0".toByteArray(),
            "META-INF/mozilla.rsa" to byteArrayOf(0x30, 0x03),
        )

        val result = XpiValidator.validateStream(ByteArrayInputStream(xpi))

        assertTrue(result is XpiValidationResult.Valid)
        assertTrue((result as XpiValidationResult.Valid).preview.uiContributions.isEmpty())
    }

    private fun buildSignedXpi(vararg entries: Pair<String, ByteArray>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }
}
