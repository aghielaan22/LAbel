package com.aghielaan22.label

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeJsonStoreTest {
    @Test
    fun writesAtomicallyAndRecoversFromBackupWhenPrimaryCorrupt() {
        val dir = Files.createTempDirectory("label-safejson").toFile()
        try {
            val file = File(dir, "state.json")
            assertTrue(SafeJsonFile.writeAtomic(file, """{"v":1}"""))
            assertTrue(SafeJsonFile.writeAtomic(file, """{"v":2}"""))

            // Corrupt primary file
            file.writeText("{not-json")
            val outcome = SafeJsonFile.readWithRecovery(file, nowMs = 12345L) { it.startsWith("{") && it.endsWith("}") }
            assertTrue(outcome.recoveredFromBackup)
            assertEquals("""{"v":1}""", outcome.content)
            assertNotNull(outcome.quarantinedPath)
            assertTrue(File(outcome.quarantinedPath!!).exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun quarantinesWhenBothPrimaryAndBackupAreCorrupt() {
        val dir = Files.createTempDirectory("label-safejson-both").toFile()
        try {
            val file = File(dir, "state.json")
            val bak = File(dir, "state.json.bak")
            file.writeText("bad1")
            bak.writeText("bad2")

            val outcome = SafeJsonFile.readWithRecovery(file, nowMs = 999L) { it.startsWith("{") }
            assertNull(outcome.content)
            assertFalse(outcome.recoveredFromBackup)
            assertNotNull(outcome.quarantinedPath)
        } finally {
            dir.deleteRecursively()
        }
    }
}
