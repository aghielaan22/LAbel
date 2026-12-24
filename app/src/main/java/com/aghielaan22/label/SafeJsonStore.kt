package com.aghielaan22.label

import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Crash-safe atomic JSON file helper with last-known-good `.bak` recovery
 * and corruption quarantine so user data is never silently overwritten.
 */
object SafeJsonFile {
    data class ReadOutcome(
        val content: String?,
        val recoveredFromBackup: Boolean = false,
        val quarantinedPath: String? = null
    )

    fun writeAtomic(target: File, content: String): Boolean {
        val parent = target.parentFile
        if (parent != null && !parent.exists() && !parent.mkdirs()) return false
        val tmp = File(parent, "${target.name}.tmp")
        val backup = File(parent, "${target.name}.bak")
        return try {
            FileOutputStream(tmp).use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
                try {
                    out.fd.sync()
                } catch (_: IOException) {
                    // Best-effort fsync on filesystems that support it
                }
            }
            if (target.exists()) {
                // Keep last-known-good copy before replacing primary
                target.copyTo(backup, overwrite = true)
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            true
        } catch (_: Exception) {
            tmp.delete()
            false
        }
    }

    fun readWithRecovery(
        target: File,
        nowMs: Long = System.currentTimeMillis(),
        validator: (String) -> Boolean
    ): ReadOutcome {
        val backup = File(target.parentFile, "${target.name}.bak")
        if (target.exists()) {
            val primary = runCatching { target.readText(Charsets.UTF_8) }.getOrNull()
            if (primary != null && validator(primary)) {
                return ReadOutcome(content = primary)
            }
            val quarantined = quarantine(target, nowMs)
            if (backup.exists()) {
                val backupText = runCatching { backup.readText(Charsets.UTF_8) }.getOrNull()
                if (backupText != null && validator(backupText)) {
                    writeAtomic(target, backupText)
                    return ReadOutcome(
                        content = backupText,
                        recoveredFromBackup = true,
                        quarantinedPath = quarantined
                    )
                }
            }
            return ReadOutcome(content = null, quarantinedPath = quarantined)
        }
        if (backup.exists()) {
            val backupText = runCatching { backup.readText(Charsets.UTF_8) }.getOrNull()
            if (backupText != null && validator(backupText)) {
                writeAtomic(target, backupText)
                return ReadOutcome(content = backupText, recoveredFromBackup = true)
            }
        }
        return ReadOutcome(content = null)
    }

    private fun quarantine(file: File, nowMs: Long): String? {
        return try {
            val dest = File(file.parentFile, "${file.name}.corrupt-$nowMs")
            if (file.renameTo(dest)) dest.absolutePath else null
        } catch (_: Exception) {
            null
        }
    }
}
