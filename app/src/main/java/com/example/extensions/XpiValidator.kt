package com.example.extensions

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Validates imported `.xpi` WebExtension archives before handing them to
 * GeckoView's [org.mozilla.geckoview.WebExtensionController.install].
 *
 * Security rules:
 * - Enforces Zip Slip safety and archive size limits.
 * - Inspects manifest.json and META-INF Mozilla signature files.
 * - Never bypasses Mozilla signature validation; unsigned XPIs are explicitly flagged.
 */
object XpiValidator {
    private const val MAX_ENTRY_COUNT = 2000
    private const val MAX_TOTAL_UNCOMPRESSED_BYTES = 100L * 1024L * 1024L // 100 MB
    private const val MAX_MANIFEST_BYTES = 2L * 1024L * 1024L // 2 MB
    private const val MAX_OVERSEER_BYTES = 128L * 1024L // 128 KB

    fun validateStream(input: InputStream): XpiValidationResult {
        var manifestJson: String? = null
        var overseerJson: String? = null
        var hasMozillaSf = false
        var hasMozillaRsa = false
        var hasCoseSig = false
        var entryCount = 0
        var totalBytes = 0L

        try {
            ZipInputStream(input.buffered()).use { zis ->
                val buffer = ByteArray(8192)
                while (true) {
                    val entry = zis.nextEntry ?: break
                    entryCount++
                    if (entryCount > MAX_ENTRY_COUNT) {
                        return XpiValidationResult.Invalid("Archive exceeds maximum entry limit ($MAX_ENTRY_COUNT files).")
                    }
                    val normalizedName = entry.name.replace('\\', '/').trimStart('/')
                    if (normalizedName.contains("../") || normalizedName == "..") {
                        return XpiValidationResult.Invalid("Unsafe path detected inside XPI archive: ${entry.name}")
                    }
                    val lower = normalizedName.lowercase()
                    when {
                        lower == "meta-inf/mozilla.sf" -> hasMozillaSf = true
                        lower == "meta-inf/mozilla.rsa" -> hasMozillaRsa = true
                        lower == "meta-inf/cose.sig" -> hasCoseSig = true
                    }

                    if ((lower == "manifest.json" || lower == "overseer.json") && !entry.isDirectory) {
                        val out = ByteArrayOutputStream()
                        var readTotal = 0L
                        val maxEntryBytes = if (lower == "manifest.json") MAX_MANIFEST_BYTES else MAX_OVERSEER_BYTES
                        while (true) {
                            val read = zis.read(buffer)
                            if (read <= 0) break
                            readTotal += read
                            totalBytes += read
                            if (readTotal > maxEntryBytes) {
                                val entryName = if (lower == "manifest.json") "manifest.json" else "overseer.json"
                                return XpiValidationResult.Invalid("$entryName exceeds its safety size limit.")
                            }
                            if (totalBytes > MAX_TOTAL_UNCOMPRESSED_BYTES) {
                                return XpiValidationResult.Invalid("XPI uncompressed size exceeds 100 MB safety limit.")
                            }
                            out.write(buffer, 0, read)
                        }
                        if (lower == "manifest.json") {
                            manifestJson = out.toString("UTF-8")
                        } else {
                            overseerJson = out.toString("UTF-8")
                        }
                    } else if (!entry.isDirectory) {
                        while (true) {
                            val read = zis.read(buffer)
                            if (read <= 0) break
                            totalBytes += read
                            if (totalBytes > MAX_TOTAL_UNCOMPRESSED_BYTES) {
                                return XpiValidationResult.Invalid("XPI uncompressed size exceeds 100 MB safety limit.")
                            }
                        }
                    }
                    zis.closeEntry()
                }
            }
        } catch (e: Exception) {
            return XpiValidationResult.Invalid("Corrupted or unreadable XPI archive: ${e.message ?: "invalid ZIP"}")
        }

        val rawManifest = manifestJson
            ?: return XpiValidationResult.Invalid("Missing manifest.json at the root of the XPI archive.")

        val json = runCatching { JSONObject(rawManifest) }.getOrNull()
            ?: return XpiValidationResult.Invalid("manifest.json is not valid JSON.")

        val manifestVersion = json.optInt("manifest_version", 2)
        if (manifestVersion !in 2..3) {
            return XpiValidationResult.Invalid("Unsupported manifest_version: $manifestVersion (expected 2 or 3).")
        }
        val name = json.optString("name").trim()
        val version = json.optString("version").trim()
        if (name.isBlank() || version.isBlank()) {
            return XpiValidationResult.Invalid("manifest.json must declare both \"name\" and \"version\".")
        }

        val description = json.optString("description").trim()
        val developer = json.optString("author").trim().ifBlank { "Unknown Developer" }

        val bss = json.optJSONObject("browser_specific_settings")
            ?: json.optJSONObject("applications")
        val geckoId = bss?.optJSONObject("gecko")?.optString("id").orEmpty().trim()
        val effectiveId = geckoId.ifBlank { "${name.lowercase().replace(Regex("[^a-z0-9]+"), "-")}@local.xpi" }

        val rawPermissions = jsonArrayToList(json.optJSONArray("permissions"))
        val rawHostPermissions = jsonArrayToList(json.optJSONArray("host_permissions"))
        val optionalPermissions = jsonArrayToList(json.optJSONArray("optional_permissions"))

        val splitOrigins = rawPermissions.filter { ExtensionPermissionExplainer.isOriginPattern(it) }
        val apiPermissions = rawPermissions.filterNot { ExtensionPermissionExplainer.isOriginPattern(it) }
        val allOrigins = (rawHostPermissions + splitOrigins).distinct()

        val hasSignature = (hasMozillaSf && hasMozillaRsa) || hasCoseSig
        val (compat, compatNote) = ExtensionPermissionExplainer.assessCompatibility(
            permissions = apiPermissions,
            manifestVersion = manifestVersion,
        )

        val browserActionPopup = json.optJSONObject("browser_action")?.optString("default_popup")?.trim().orEmpty()
        val actionPopup = json.optJSONObject("action")?.optString("default_popup")?.trim().orEmpty()
        val pageActionPopup = json.optJSONObject("page_action")?.optString("default_popup")?.trim().orEmpty()
        val hasDeclaredPopup = browserActionPopup.isNotEmpty() || actionPopup.isNotEmpty() || pageActionPopup.isNotEmpty()
        val preview = XpiManifestPreview(
            id = effectiveId,
            name = name,
            version = version,
            description = description,
            manifestVersion = manifestVersion,
            developer = developer,
            permissions = apiPermissions,
            hostPermissions = allOrigins,
            optionalPermissions = optionalPermissions,
            hasMozillaSignatureFiles = hasSignature,
            compatibility = compat,
            compatibilityNote = compatNote,
            entryCount = entryCount,
            totalBytes = totalBytes,
            hasDeclaredPopup = hasDeclaredPopup,
            uiContributions = parseOverseerContributions(overseerJson, effectiveId),
        )

        return if (hasSignature) {
            XpiValidationResult.Valid(preview)
        } else {
            XpiValidationResult.Unsigned(
                preview = preview,
                reason = "This XPI does not contain Mozilla signature files (META-INF/mozilla.sf + mozilla.rsa or cose.sig). " +
                    "Standard GeckoView releases enforce Mozilla Add-on signing and will reject unsigned XPI installations.",
            )
        }
    }

    private fun parseOverseerContributions(
        rawJson: String?,
        extensionId: String,
    ): List<ExtensionUiContribution> {
        if (rawJson.isNullOrBlank()) return emptyList()
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
        if (root.optInt("apiVersion", 0) != 1) return emptyList()
        val entries = root.optJSONArray("contributions") ?: return emptyList()
        if (entries.length() > 64) return emptyList()

        val parsed = ArrayList<ExtensionUiContribution>()
        val seenIds = HashSet<String>()
        for (index in 0 until entries.length()) {
            val item = entries.optJSONObject(index) ?: continue
            val contributionId = item.optString("id").trim()
            if (contributionId.isBlank() || !seenIds.add(contributionId)) continue
            val surfaceId = item.optString("surface").trim()
            val mode = ExtensionUiContributionMode.fromManifestValue(item.optString("mode"))
                ?: continue
            val title = item.optString("title").trim().take(80)
            val target = item.optString("target").trim().takeIf { it.isNotEmpty() }
            val contribution = ExtensionUiContribution(
                extensionId = extensionId,
                contributionId = contributionId,
                surfaceId = surfaceId,
                mode = mode,
                title = title,
                targetActionId = target,
            )
            if (ExtensionUiContributionPolicy.isValid(contribution) &&
                surfaceId == ExtensionUiSurfaces.MANGA_SAVE_ACTIONS
            ) {
                parsed += contribution
            }
        }
        return parsed
    }

    private fun jsonArrayToList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val list = ArrayList<String>(array.length())
        for (i in 0 until array.length()) {
            val value = array.optString(i)?.trim().orEmpty()
            if (value.isNotEmpty()) list.add(value)
        }
        return list
    }
}
