// Copyright (c) 2026 Mizan contributors
package app.mizan.data.io

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ExportFilesTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun `files older than the limit are deleted and newer ones kept`() {
        val now = 10 * ExportFiles.MAX_AGE_MILLIS
        val old = folder.newFile("old.csv").also { it.setLastModified(now - ExportFiles.MAX_AGE_MILLIS - 1) }
        val fresh = folder.newFile("fresh.csv").also { it.setLastModified(now - 1_000) }
        assertTrue(ExportFiles.purge(folder.root, now) == 1)
        assertFalse(old.exists())
        assertTrue(fresh.exists())
    }

    @Test fun `a missing directory is fine`() {
        assertTrue(ExportFiles.purge(java.io.File(folder.root, "none"), 0L) == 0)
    }
}
