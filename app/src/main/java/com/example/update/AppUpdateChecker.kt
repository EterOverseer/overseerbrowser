package com.example.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Strict MAJOR.MINOR.PATCH semantic version comparator.
 * Accepts optional leading 'v'/'V' prefix and safely distinguishes 1.10.0 > 1.9.0.
 */
data class SemanticVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
) : Comparable<SemanticVersion> {

    override fun compareTo(other: SemanticVersion): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        return patch.compareTo(other.patch)
    }

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        private val VERSION_REGEX = Regex("^[vV]?(\\d+)\\.(\\d+)\\.(\\d+)(?:[+-].*)?$")
        private val STRICT_RELEASE_REGEX = Regex("^[vV]?(\\d+)\\.(\\d+)\\.(\\d+)$")

        fun parse(raw: String?, allowSuffix: Boolean = true): SemanticVersion? {
            val cleaned = raw?.trim().orEmpty()
            if (cleaned.isEmpty()) return null
            val match = (if (allowSuffix) VERSION_REGEX else STRICT_RELEASE_REGEX)
                .matchEntire(cleaned) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].toIntOrNull() ?: return null
            val patch = match.groupValues[3].toIntOrNull() ?: return null
            if (major < 0 || minor < 0 || patch < 0) return null
            return SemanticVersion(major, minor, patch)
        }
    }
}

data class GitHubReleaseInfo(
    val tagName: String,
    val version: SemanticVersion,
    val name: String,
    val body: String,
    val htmlUrl: String,
    val apkDownloadUrl: String,
    val publishedAt: String,
    val isDraft: Boolean,
    val isPrerelease: Boolean,
)

enum class UpdateErrorKind {
    OFFLINE_OR_NETWORK,
    RATE_LIMITED,
    SERVER_ERROR,
    PARSE_ERROR,
}

sealed interface UpdateCheckResult {
    data class UpdateAvailable(
        val installedVersion: String,
        val latestRelease: GitHubReleaseInfo,
    ) : UpdateCheckResult

    data class UpToDate(
        val installedVersion: String,
        val latestRelease: GitHubReleaseInfo?,
    ) : UpdateCheckResult

    data class InstalledNewer(
        val installedVersion: String,
        val latestRelease: GitHubReleaseInfo,
    ) : UpdateCheckResult

    data class Error(
        val kind: UpdateErrorKind,
        val message: String,
    ) : UpdateCheckResult
}

/**
 * Checks GitHub Releases API for EterOverseer/Overseer-browser.
 * - Ignores draft and prerelease entries.
 * - Uses true SemVer comparison (1.10.0 > 1.9.0, v-prefix safe).
 * - Never prompts to downgrade when installed version > latest stable release.
 * - Caches successful responses for 5 minutes (bypassed when forceRefresh = true).
 */
class AppUpdateChecker(
    private val client: OkHttpClient = defaultHttpClient(),
) {
    @Volatile
    private var cachedAtMs: Long = 0L

    @Volatile
    private var cachedResult: UpdateCheckResult? = null

    @Volatile
    private var cachedInstalledVersion: String = ""

    suspend fun checkForUpdates(
        installedVersionName: String,
        forceRefresh: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            val prev = cachedResult
            if (prev != null &&
                prev !is UpdateCheckResult.Error &&
                cachedInstalledVersion == installedVersionName &&
                (nowMs - cachedAtMs) in 0L until CACHE_TTL_MS
            ) {
                return@withContext prev
            }
        }

        val request = Request.Builder()
            .url(RELEASES_API_URL)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "Overseer-Browser/${installedVersionName.ifBlank { "unknown" }}")
            .get()
            .build()

        val result = try {
            client.newCall(request).execute().use { response ->
                when {
                    response.code == 403 || response.code == 429 -> {
                        val remaining = response.header("X-RateLimit-Remaining")
                        val msg = if (remaining == "0" || response.code == 429) {
                            "GitHub API rate limit reached. Please try again later."
                        } else {
                            "Access denied by GitHub Releases API (HTTP ${response.code})."
                        }
                        UpdateCheckResult.Error(UpdateErrorKind.RATE_LIMITED, msg)
                    }
                    response.code == 404 -> {
                        UpdateCheckResult.UpToDate(installedVersionName, null)
                    }
                    !response.isSuccessful -> {
                        UpdateCheckResult.Error(
                            UpdateErrorKind.SERVER_ERROR,
                            "Unable to check updates (HTTP ${response.code}).",
                        )
                    }
                    else -> {
                        val bodyStr = response.body?.string().orEmpty()
                        val releases = parseReleasesJson(bodyStr)
                            ?: return@use UpdateCheckResult.Error(
                                UpdateErrorKind.PARSE_ERROR,
                                "Unexpected response from GitHub Releases API.",
                            )
                        evaluateUpdate(installedVersionName, releases)
                    }
                }
            }
        } catch (_: IOException) {
            UpdateCheckResult.Error(
                UpdateErrorKind.OFFLINE_OR_NETWORK,
                "Cannot reach GitHub. Check your internet connection and retry.",
            )
        } catch (t: Throwable) {
            UpdateCheckResult.Error(
                UpdateErrorKind.PARSE_ERROR,
                t.message?.takeIf { it.isNotBlank() } ?: "Update check failed.",
            )
        }

        if (result !is UpdateCheckResult.Error) {
            cachedResult = result
            cachedInstalledVersion = installedVersionName
            cachedAtMs = nowMs
        }
        result
    }

    companion object {
        const val REPO_OWNER = "EterOverseer"
        const val REPO_NAME = "Overseer-browser"
        const val LATEST_RELEASE_PAGE_URL =
            "https://github.com/$REPO_OWNER/$REPO_NAME/releases/latest"
        const val RELEASES_API_URL =
            "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases?per_page=15"
        const val CACHE_TTL_MS = 5L * 60L * 1000L

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()

        fun selectLatestStableRelease(releases: List<GitHubReleaseInfo>): GitHubReleaseInfo? =
            releases
                .filter { !it.isDraft && !it.isPrerelease }
                .maxByOrNull { it.version }

        fun evaluateUpdate(
            installedVersionName: String,
            releases: List<GitHubReleaseInfo>,
        ): UpdateCheckResult {
            val latest = selectLatestStableRelease(releases)
                ?: return UpdateCheckResult.UpToDate(installedVersionName, null)
            val installed = SemanticVersion.parse(installedVersionName, allowSuffix = true)
                ?: return UpdateCheckResult.UpToDate(installedVersionName, null)
            val majorMinorComparison = compareValuesBy(
                latest.version,
                installed,
                SemanticVersion::major,
                SemanticVersion::minor,
            )
            return when {
                majorMinorComparison > 0 -> UpdateCheckResult.UpdateAvailable(installedVersionName, latest)
                majorMinorComparison < 0 -> UpdateCheckResult.InstalledNewer(installedVersionName, latest)
                else -> UpdateCheckResult.UpToDate(installedVersionName, latest)
            }
        }

        /**
         * Pure-Kotlin parser for GitHub Releases JSON array (no Android org.json dependency
         * so unit tests execute directly on the JVM without Robolectric).
         */
        fun parseReleasesJson(rawJson: String): List<GitHubReleaseInfo>? {
            val trimmed = rawJson.trim()
            if (trimmed.isEmpty()) return null
            val root = try {
                MiniJsonParser(trimmed).parseValue()
            } catch (_: Throwable) {
                return null
            }
            val list = root as? List<*> ?: return null
            return list.mapNotNull { item ->
                @Suppress("UNCHECKED_CAST")
                val obj = item as? Map<String, Any?> ?: return@mapNotNull null
                val isDraft = obj["draft"] as? Boolean ?: false
                val isPrerelease = obj["prerelease"] as? Boolean ?: false
                val tagName = (obj["tag_name"] as? String)?.trim().orEmpty()
                // Ignore drafts and prereleases early; skip non-SemVer tags safely.
                if (isDraft || isPrerelease) return@mapNotNull null
                val version = SemanticVersion.parse(tagName, allowSuffix = false)
                    ?: return@mapNotNull null
                val htmlUrl = (obj["html_url"] as? String)?.trim()
                    ?.takeIf { it.startsWith("https://") }
                    ?: LATEST_RELEASE_PAGE_URL
                val assets = (obj["assets"] as? List<*>).orEmpty()
                val apkUrl = assets.mapNotNull { asset ->
                    @Suppress("UNCHECKED_CAST")
                    val m = asset as? Map<String, Any?> ?: return@mapNotNull null
                    val name = (m["name"] as? String)?.lowercase().orEmpty()
                    val dlUrl = (m["browser_download_url"] as? String)?.trim().orEmpty()
                    if (name.endsWith(".apk") && dlUrl.startsWith("https://")) dlUrl else null
                }.firstOrNull().orEmpty()
                GitHubReleaseInfo(
                    tagName = tagName,
                    version = version,
                    name = (obj["name"] as? String)?.trim().orEmpty().ifBlank { tagName },
                    body = (obj["body"] as? String)?.trim().orEmpty(),
                    htmlUrl = htmlUrl,
                    apkDownloadUrl = apkUrl,
                    publishedAt = (obj["published_at"] as? String)?.trim().orEmpty(),
                    isDraft = isDraft,
                    isPrerelease = isPrerelease,
                )
            }
        }
    }
}

private class MiniJsonParser(private val src: String) {
    private var pos = 0

    fun parseValue(): Any? {
        skipWs()
        if (pos >= src.length) throw IllegalArgumentException("EOF")
        return when (val ch = src[pos]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> if (src.startsWith("true", pos)) { pos += 4; true } else throw IllegalArgumentException("bad bool")
            'f' -> if (src.startsWith("false", pos)) { pos += 5; false } else throw IllegalArgumentException("bad bool")
            'n' -> if (src.startsWith("null", pos)) { pos += 4; null } else throw IllegalArgumentException("bad null")
            '-', in '0'..'9' -> parseNumber()
            else -> throw IllegalArgumentException("unexpected $ch")
        }
    }

    private fun parseObject(): Map<String, Any?> {
        pos++ // '{'
        val map = LinkedHashMap<String, Any?>()
        skipWs()
        if (pos < src.length && src[pos] == '}') { pos++; return map }
        while (true) {
            skipWs()
            val key = parseString()
            skipWs()
            if (pos >= src.length || src[pos++] != ':') throw IllegalArgumentException("expected ':'")
            map[key] = parseValue()
            skipWs()
            when {
                pos < src.length && src[pos] == ',' -> pos++
                pos < src.length && src[pos] == '}' -> { pos++; return map }
                else -> throw IllegalArgumentException("expected ',' or '}'")
            }
        }
    }

    private fun parseArray(): List<Any?> {
        pos++ // '['
        val list = ArrayList<Any?>()
        skipWs()
        if (pos < src.length && src[pos] == ']') { pos++; return list }
        while (true) {
            list.add(parseValue())
            skipWs()
            when {
                pos < src.length && src[pos] == ',' -> pos++
                pos < src.length && src[pos] == ']' -> { pos++; return list }
                else -> throw IllegalArgumentException("expected ',' or ']'")
            }
        }
    }

    private fun parseString(): String {
        if (pos >= src.length || src[pos++] != '"') throw IllegalArgumentException("expected '\"'")
        val sb = StringBuilder()
        while (pos < src.length) {
            val ch = src[pos++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (pos >= src.length) throw IllegalArgumentException("EOF in escape")
                    when (val e = src[pos++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            val hex = src.substring(pos, (pos + 4).coerceAtMost(src.length))
                            val code = hex.toIntOrNull(16) ?: throw IllegalArgumentException("bad \\u")
                            sb.append(code.toChar())
                            pos += 4
                        }
                        else -> throw IllegalArgumentException("bad escape \\$e")
                    }
                }
                else -> sb.append(ch)
            }
        }
        throw IllegalArgumentException("unterminated string")
    }

    private fun parseNumber(): Number {
        val start = pos
        if (src[pos] == '-') pos++
        while (pos < src.length && (src[pos] in '0'..'9' || src[pos] == '.' || src[pos] == 'e' || src[pos] == 'E' || src[pos] == '+' || src[pos] == '-')) {
            if ((src[pos] == '+' || src[pos] == '-') && pos > start && src[pos - 1] != 'e' && src[pos - 1] != 'E') break
            pos++
        }
        val token = src.substring(start, pos)
        return token.toLongOrNull() ?: token.toDoubleOrNull() ?: throw IllegalArgumentException("bad number")
    }

    private fun skipWs() {
        while (pos < src.length && src[pos].isWhitespace()) pos++
    }
}
