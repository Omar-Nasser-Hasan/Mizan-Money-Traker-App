// Copyright (c) 2026 Mizan contributors
package app.mizan.data.io

import java.io.File

/** Exports are unencrypted copies of the ledger, so they are not kept: files older than an hour are deleted. */
object ExportFiles {
    const val MAX_AGE_MILLIS = 60 * 60 * 1000L

    /** Deletes the files in [directory] last written more than [maxAgeMillis] before [now]; returns how many went. */
    fun purge(
        directory: File,
        now: Long,
        maxAgeMillis: Long = MAX_AGE_MILLIS,
    ): Int = directory.listFiles().orEmpty().count { file -> file.isFile && now - file.lastModified() > maxAgeMillis && file.delete() }
}
