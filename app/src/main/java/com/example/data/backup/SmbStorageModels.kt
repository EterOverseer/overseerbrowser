package com.example.data.backup

import java.util.UUID

enum class BackupDestinationType(val id: String) {
    LOCAL("local"),
    SMB("smb"),
    ;

    companion object {
        fun fromId(raw: String?): BackupDestinationType =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: LOCAL
    }
}

/**
 * SMB server profile metadata.
 * SECURITY INVARIANT: Passwords are NEVER stored here or in DataStore;
 * they live strictly inside [SmbCredentialVault] backed by Android Keystore AES-GCM.
 */
data class SmbServerProfile(
    val id: String = "smb_${UUID.randomUUID().toString().replace("-", "").take(12)}",
    val displayName: String = "",
    val host: String = "",
    val port: Int = DEFAULT_PORT,
    val shareName: String = "",
    val remotePath: String = BackupService.FOLDER_NAME,
    val username: String = "",
    val domain: String = "",
    val anonymous: Boolean = false,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
) {
    fun normalizedRemotePath(): String {
        val parts = remotePath
            .replace('\\', '/')
            .split('/')
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != "." && it != ".." }
        return parts.joinToString("/")
    }

    fun effectiveDisplayName(): String =
        displayName.trim().ifBlank { "$host/$shareName".trim('/') }

    fun validate(): String? {
        val cleanHost = host.trim()
        if (cleanHost.isEmpty()) return "กรุณาระบุ Host / IP ของเซิร์ฟเวอร์ SMB"
        if (cleanHost.contains("/") || cleanHost.contains("\\") || cleanHost.contains(" ")) {
            return "รูปแบบ Host ไม่ถูกต้อง"
        }
        if (port !in 1..65535) return "Port ต้องอยู่ระหว่าง 1 ถึง 65535"
        val cleanShare = shareName.trim().trim('/', '\\')
        if (cleanShare.isEmpty() || cleanShare.contains("/") || cleanShare.contains("\\")) {
            return "กรุณาระบุชื่อ Share ให้ถูกต้อง (ไม่ต้องใส่ /)"
        }
        val rawSegments = remotePath.replace('\\', '/').split('/')
        if (rawSegments.any { it.trim() == ".." }) {
            return "Remote path ต้องไม่มี '..'"
        }
        if (!anonymous && username.trim().isEmpty()) {
            return "กรุณาระบุ Username หรือเปิดใช้ Anonymous"
        }
        return null
    }

    companion object {
        const val DEFAULT_PORT = 445
    }
}

data class SmbStorageConfig(
    val servers: List<SmbServerProfile> = emptyList(),
    val selectedServerId: String = "",
) {
    fun selectedServer(): SmbServerProfile? =
        servers.firstOrNull { it.id == selectedServerId } ?: servers.firstOrNull()

    fun findById(id: String?): SmbServerProfile? =
        if (id.isNullOrBlank()) null else servers.firstOrNull { it.id == id }

    fun upsert(profile: SmbServerProfile, nowMs: Long = System.currentTimeMillis()): SmbStorageConfig {
        val cleaned = profile.copy(
            displayName = profile.displayName.trim(),
            host = profile.host.trim(),
            port = profile.port.coerceIn(1, 65535),
            shareName = profile.shareName.trim().trim('/', '\\'),
            remotePath = profile.normalizedRemotePath(),
            username = if (profile.anonymous) "" else profile.username.trim(),
            domain = if (profile.anonymous) "" else profile.domain.trim(),
            createdAtMs = profile.createdAtMs.takeIf { it > 0L } ?: nowMs,
            updatedAtMs = nowMs,
        )
        val idx = servers.indexOfFirst { it.id == cleaned.id }
        val nextList = if (idx >= 0) {
            servers.toMutableList().apply { set(idx, cleaned) }
        } else {
            servers + cleaned
        }
        val nextSelected = selectedServerId.takeIf { sel -> nextList.any { it.id == sel } } ?: cleaned.id
        return SmbStorageConfig(servers = nextList, selectedServerId = nextSelected)
    }

    fun remove(serverId: String): SmbStorageConfig {
        val nextList = servers.filterNot { it.id == serverId }
        val nextSelected = if (selectedServerId == serverId) {
            nextList.firstOrNull()?.id.orEmpty()
        } else {
            selectedServerId
        }
        return SmbStorageConfig(servers = nextList, selectedServerId = nextSelected)
    }

    fun select(serverId: String): SmbStorageConfig =
        if (servers.any { it.id == serverId }) copy(selectedServerId = serverId) else this

    fun encode(): String {
        if (servers.isEmpty() && selectedServerId.isBlank()) return ""
        val sb = StringBuilder(256)
        val writer = BrowserDataBackupCodec.JsonWriter(sb)
        writer.beginObject()
        writer.keyString("selectedServerId", selectedServerId)
        writer.key("servers")
        writer.beginArray()
        servers.forEach { s ->
            writer.beginObject()
            writer.keyString("id", s.id)
            writer.keyString("displayName", s.displayName)
            writer.keyString("host", s.host)
            writer.keyInt("port", s.port)
            writer.keyString("shareName", s.shareName)
            writer.keyString("remotePath", s.normalizedRemotePath())
            writer.keyString("username", s.username)
            writer.keyString("domain", s.domain)
            writer.keyBoolean("anonymous", s.anonymous)
            writer.keyLong("createdAtMs", s.createdAtMs)
            writer.keyLong("updatedAtMs", s.updatedAtMs)
            writer.endObject()
        }
        writer.endArray()
        writer.endObject()
        return sb.toString()
    }

    companion object {
        fun decode(raw: String?): SmbStorageConfig {
            val cleaned = raw?.trim().orEmpty()
            if (cleaned.isEmpty()) return SmbStorageConfig()
            return try {
                val root = BrowserDataBackupCodec.JsonParser(cleaned).parseRootObject()
                val selected = root.stringOrNull("selectedServerId").orEmpty()
                val servers = root.arrayOfObjects("servers").mapNotNull { obj ->
                    val id = obj.stringOrNull("id")?.trim().orEmpty()
                    val host = obj.stringOrNull("host")?.trim().orEmpty()
                    val shareName = obj.stringOrNull("shareName")?.trim().orEmpty()
                    if (id.isEmpty() || host.isEmpty() || shareName.isEmpty()) return@mapNotNull null
                    SmbServerProfile(
                        id = id,
                        displayName = obj.stringOrNull("displayName").orEmpty(),
                        host = host,
                        port = obj.intOrDefault("port", SmbServerProfile.DEFAULT_PORT).coerceIn(1, 65535),
                        shareName = shareName,
                        remotePath = obj.stringOrNull("remotePath").orEmpty(),
                        username = obj.stringOrNull("username").orEmpty(),
                        domain = obj.stringOrNull("domain").orEmpty(),
                        anonymous = obj.booleanOrDefault("anonymous", false),
                        createdAtMs = obj.longOrDefault("createdAtMs", 0L),
                        updatedAtMs = obj.longOrDefault("updatedAtMs", 0L),
                    )
                }.distinctBy { it.id }
                val validSelected = selected.takeIf { sel -> servers.any { it.id == sel } }
                    ?: servers.firstOrNull()?.id.orEmpty()
                SmbStorageConfig(servers = servers, selectedServerId = validSelected)
            } catch (_: Throwable) {
                SmbStorageConfig()
            }
        }
    }
}
