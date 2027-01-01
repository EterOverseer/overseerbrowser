package com.example

import com.example.data.backup.BackupDestinationType
import com.example.data.backup.SmbServerProfile
import com.example.data.backup.SmbStorageConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmbStorageModelsUnitTest {

    @Test
    fun `validate rejects empty host invalid port traversal path and missing username`() {
        assertNotNull(SmbServerProfile(host = "", shareName = "backups", username = "u").validate())
        assertNotNull(SmbServerProfile(host = "nas/local", shareName = "backups", username = "u").validate())
        assertNotNull(SmbServerProfile(host = "192.168.1.10", port = 0, shareName = "backups", username = "u").validate())
        assertNotNull(SmbServerProfile(host = "192.168.1.10", port = 70000, shareName = "backups", username = "u").validate())
        assertNotNull(SmbServerProfile(host = "192.168.1.10", shareName = "bad/share", username = "u").validate())
        assertNotNull(SmbServerProfile(host = "192.168.1.10", shareName = "backups", remotePath = "../escape", username = "u").validate())
        assertNotNull(SmbServerProfile(host = "192.168.1.10", shareName = "backups", anonymous = false, username = "").validate())

        assertNull(
            SmbServerProfile(
                host = "192.168.1.10",
                port = 445,
                shareName = "backups",
                remotePath = "2seekr-backup",
                username = "nasuser",
            ).validate(),
        )
        assertNull(
            SmbServerProfile(
                host = "nas.local",
                shareName = "public",
                anonymous = true,
            ).validate(),
        )
    }

    @Test
    fun `config CRUD and json roundtrip never contain password fields`() {
        val serverA = SmbServerProfile(
            id = "smb_a",
            displayName = "Home NAS",
            host = "192.168.1.50",
            port = 445,
            shareName = "Backups",
            remotePath = "/overseer/2seekr-backup/",
            username = "admin",
            domain = "WORKGROUP",
        )
        val serverB = SmbServerProfile(
            id = "smb_b",
            displayName = "Guest Share",
            host = "192.168.1.60",
            shareName = "Public",
            anonymous = true,
        )

        var cfg = SmbStorageConfig().upsert(serverA).upsert(serverB)
        assertEquals(2, cfg.servers.size)
        assertEquals("smb_a", cfg.selectedServerId)

        cfg = cfg.select("smb_b")
        assertEquals("smb_b", cfg.selectedServerId)

        val encoded = cfg.encode()
        assertFalse(encoded.lowercase().contains("password"))
        assertFalse(encoded.lowercase().contains("passwd"))
        assertFalse(encoded.lowercase().contains("secret"))

        val decoded = SmbStorageConfig.decode(encoded)
        assertEquals(2, decoded.servers.size)
        assertEquals("smb_b", decoded.selectedServerId)
        assertEquals("overseer/2seekr-backup", decoded.findById("smb_a")?.normalizedRemotePath())
        assertTrue(decoded.findById("smb_b")?.anonymous == true)

        val afterDelete = decoded.remove("smb_b")
        assertEquals(1, afterDelete.servers.size)
        assertEquals("smb_a", afterDelete.selectedServerId)
    }

    @Test
    fun `destination type parser falls back to LOCAL`() {
        assertEquals(BackupDestinationType.SMB, BackupDestinationType.fromId("smb"))
        assertEquals(BackupDestinationType.LOCAL, BackupDestinationType.fromId("local"))
        assertEquals(BackupDestinationType.LOCAL, BackupDestinationType.fromId("unknown"))
    }
}
