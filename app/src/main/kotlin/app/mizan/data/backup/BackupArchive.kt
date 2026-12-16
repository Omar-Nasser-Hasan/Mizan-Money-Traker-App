// Copyright (c) 2026 Mizan contributors
package app.mizan.data.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.datastore.preferences.core.Preferences
import androidx.room.RoomDatabase
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.WeekFields

data class BackupPreview(
    val createdAt: Instant,
    val databaseSha256: String,
    val bytes: Int,
    val rowCounts: Map<String, Int>,
    val attachmentCount: Int,
)

/** A backup that was written, and the receipts that could not be read and so are not in it. */
data class BackupResult(
    val file: File,
    val skippedReceipts: List<String>,
)

/** The backup was made by a newer version of Mizan than this one, so its data cannot be read safely. */
class BackupTooNewException(
    val backupVersion: Int,
    val appVersion: Int,
) : IllegalStateException("Backup schema $backupVersion is newer than this app's $appVersion")

/**
 * The restore failed after the database was closed. The previous database and receipts are back in place,
 * but this process's Room instance is closed, so the app has to be restarted to open them again.
 */
class BackupRestoreRolledBackException(
    cause: Throwable,
) : IllegalStateException("Restore failed and the previous data was put back", cause)

class BackupArchive(
    private val context: Context,
    private val database: RoomDatabase,
    private val databaseName: String = "mizan.db",
) {
    fun create(
        passphrase: CharArray,
        preferences: ByteArray? = null,
    ): BackupResult {
        val directory = File(context.filesDir, "backups").apply { mkdirs() }
        val snapshot = File.createTempFile("snapshot-", ".db", context.cacheDir)
        val (databaseBytes, rowCounts) =
            try {
                val escapedSnapshotPath = snapshot.absolutePath.replace("'", "''")
                database.openHelper.writableDatabase.execSQL("VACUUM INTO '$escapedSnapshotPath'")
                // Counted in the snapshot itself, so a write during the backup cannot make them disagree.
                snapshot.readBytes() to tableCounts(snapshot, BACKUP_TABLES)
            } finally {
                snapshot.delete()
            }
        val staging = File(context.cacheDir, "backup-receipts-${System.nanoTime()}").apply { mkdirs() }
        try {
            val (receipts, skipped) = copyReceipts(staging)
            val schemaVersion = database.openHelper.writableDatabase.version
            val rows = rowCounts.entries.joinToString(",") { "\"${it.key}\":${it.value}" }
            val manifest =
                "{\"schemaVersion\":$schemaVersion,\"createdAt\":\"${Instant.now()}\",\"databaseSha256\":\"${sha256(databaseBytes)}\"," +
                    "\"databaseBytes\":${databaseBytes.size},\"attachmentSha256\":\"${attachmentHash(receipts)}\",\"rowCounts\":{$rows}}"
            val file = File(directory, "mizan-${System.currentTimeMillis()}.mzbak")
            BackupCrypto.write(file, BackupParts(databaseBytes, manifest, preferences, receipts), passphrase)
            rotate(directory)
            return BackupResult(file, skipped)
        } finally {
            staging.deleteRecursively()
        }
    }

    fun preview(
        file: File,
        passphrase: CharArray,
    ): BackupPreview {
        val staging = stagingDirectory()
        try {
            return verified(BackupCrypto.read(file, passphrase, staging)).preview
        } finally {
            staging.deleteRecursively()
        }
    }

    /**
     * Replaces the database and receipts with a backup. The file is decrypted once, and everything that can fail is
     * checked before any app file is touched. [applyPreferences] runs last; if it, or any step after Room was closed,
     * fails, the previous database and receipts are put back and [BackupRestoreRolledBackException] says the app must
     * be restarted. The caller must restart the process after a successful restore too.
     */
    fun restore(
        file: File,
        passphrase: CharArray,
        applyPreferences: (Preferences?) -> Unit = {},
    ) {
        val staging = stagingDirectory()
        try {
            val backup = verified(BackupCrypto.read(file, passphrase, staging))
            val destination = context.getDatabasePath(databaseName)
            val replacement = File(destination.parentFile, "mizan-restored.db")
            try {
                replacement.writeBytes(backup.contents.database)
                require(
                    replacement.length() ==
                        backup.contents.database.size
                            .toLong(),
                ) { "Restored database is incomplete" }
                if (tableCounts(replacement, backup.preview.rowCounts.keys) !=
                    backup.preview.rowCounts
                ) {
                    error("Backup row counts do not match")
                }
                rewriteAttachmentUris(replacement, backup.contents.attachments.keys)
            } catch (failure: Exception) {
                replacement.delete()
                throw failure
            }
            swap(destination, replacement, backup.contents.attachments, backup.preferences, applyPreferences)
        } finally {
            staging.deleteRecursively()
        }
    }

    private fun swap(
        destination: File,
        replacement: File,
        receipts: Map<String, File>,
        preferences: Preferences?,
        applyPreferences: (Preferences?) -> Unit,
    ) {
        val stamp = System.currentTimeMillis()
        val previous = File(destination.parentFile, "$BEFORE_RESTORE_DATABASE$stamp.db")
        val attachmentDirectory = File(context.filesDir, "attachments")
        val previousAttachments = File(context.filesDir, "$BEFORE_RESTORE_ATTACHMENTS$stamp")
        val stagedAttachments = File(context.cacheDir, "restore-attachments-$stamp").also { it.mkdirs() }
        var closed = false
        var movedDatabase = false
        var movedAttachments = false
        try {
            receipts.forEach { (id, source) -> source.copyTo(File(stagedAttachments, id), overwrite = true) }
            database.close()
            closed = true
            File("${destination.path}-wal").delete()
            File("${destination.path}-shm").delete()
            if (destination.exists()) {
                require(destination.renameTo(previous)) { "Could not preserve the current database" }
                movedDatabase = true
            }
            require(replacement.renameTo(destination)) { "Could not activate restored database" }
            if (attachmentDirectory.exists()) {
                require(attachmentDirectory.renameTo(previousAttachments)) { "Could not preserve existing receipt files" }
                movedAttachments = true
            }
            require(stagedAttachments.renameTo(attachmentDirectory)) { "Could not activate restored receipt files" }
            applyPreferences(preferences)
        } catch (failure: Exception) {
            // Put everything back as it was; the previous data stays the app's data.
            runCatching {
                File("${destination.path}-wal").delete()
                File("${destination.path}-shm").delete()
                replacement.delete()
                if (movedDatabase) {
                    destination.delete()
                    previous.renameTo(destination)
                }
                if (movedAttachments) {
                    attachmentDirectory.deleteRecursively()
                    previousAttachments.renameTo(attachmentDirectory)
                }
            }
            stagedAttachments.deleteRecursively()
            throw if (closed) BackupRestoreRolledBackException(failure) else failure
        }
    }

    fun localBackups(): List<File> =
        File(context.filesDir, "backups")
            .listFiles { file -> file.extension == "mzbak" }
            ?.sortedByDescending(File::lastModified)
            .orEmpty()

    private class Verified(
        val contents: BackupContents,
        val preview: BackupPreview,
        val preferences: Preferences?,
    )

    /** Checks a decrypted backup without touching any app file: version, checksums and the preferences it carries. */
    private fun verified(contents: BackupContents): Verified {
        val manifest = contents.manifest
        val backupVersion =
            field(manifest, "schemaVersion")?.toIntOrNull() ?: error("Backup manifest is invalid")
        val appVersion = database.openHelper.writableDatabase.version
        if (backupVersion > appVersion) throw BackupTooNewException(backupVersion, appVersion)
        val expected = field(manifest, "databaseSha256") ?: error("Backup manifest is invalid")
        require(expected == sha256(contents.database)) { "Backup checksum does not match" }
        field(manifest, "attachmentSha256")?.let {
            require(it == attachmentHash(contents.attachments)) { "Backup attachments checksum does not match" }
        }
        val created = field(manifest, "createdAt")?.let(Instant::parse) ?: error("Backup creation date is missing")
        val preferences = contents.preferences?.let(PreferenceBackup::decode)
        val preview =
            BackupPreview(created, expected, contents.database.size, parseRowCounts(manifest), contents.attachments.size)
        return Verified(contents, preview, preferences)
    }

    private fun field(
        manifest: String,
        name: String,
    ): String? = Regex("\\\"$name\\\":\\\"?([^\\\",}]+)").find(manifest)?.groupValues?.get(1)

    private fun stagingDirectory(): File = File(context.cacheDir, "restore-read-${System.nanoTime()}")

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_BYTES)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun attachmentHash(attachments: Map<String, File>): String =
        sha256(
            attachments
                .toSortedMap()
                .entries
                .joinToString("|") { (id, receipt) -> "$id:${sha256(receipt)}" }
                .encodeToByteArray(),
        )

    /** Streams every receipt into [staging]. One that cannot be opened is skipped and reported, not fatal. */
    private fun copyReceipts(staging: File): Pair<Map<String, File>, List<String>> {
        val copied = mutableMapOf<String, File>()
        val skipped = mutableListOf<String>()
        database.openHelper.readableDatabase.query("SELECT id, uri FROM attachments").use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0)
                val uri = Uri.parse(cursor.getString(1))
                val target = File(staging, id)
                val readable =
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { input -> target.outputStream().use { input.copyTo(it) } } !=
                            null
                    }.getOrDefault(false)
                if (readable) copied[id] = target else skipped += id
            }
        }
        return copied to skipped
    }

    private fun rewriteAttachmentUris(
        databaseFile: File,
        attachmentIds: Set<String>,
    ) {
        SQLiteDatabase.openDatabase(databaseFile.path, null, SQLiteDatabase.OPEN_READWRITE).use { restored ->
            restored.beginTransaction()
            try {
                attachmentIds.forEach { id ->
                    val uri = File(context.filesDir, "attachments/$id").toURI().toString()
                    restored.execSQL("UPDATE attachments SET uri = ? WHERE id = ?", arrayOf(uri, id))
                }
                restored.setTransactionSuccessful()
            } finally {
                restored.endTransaction()
            }
        }
    }

    private fun rotate(directory: File) {
        val backups =
            directory
                .listFiles { file -> file.extension == "mzbak" }
                ?.sortedByDescending(File::lastModified)
                .orEmpty()
        val cairo = ZoneId.of("Africa/Cairo")
        val daily = backups.distinctBy { Instant.ofEpochMilli(it.lastModified()).atZone(cairo).toLocalDate() }.take(7)
        val weeks =
            backups
                .filterNot { it in daily }
                .distinctBy {
                    Instant
                        .ofEpochMilli(it.lastModified())
                        .atZone(cairo)
                        .toLocalDate()
                        .let { date -> date.year to date.get(WeekFields.ISO.weekOfWeekBasedYear()) }
                }.take(4)
        backups.filterNot { it in daily || it in weeks }.forEach(File::delete)
    }

    private fun tableCounts(
        databaseFile: File,
        tables: Collection<String>,
    ): Map<String, Int> =
        SQLiteDatabase.openDatabase(databaseFile.path, null, SQLiteDatabase.OPEN_READONLY).use { snapshot ->
            tables.associateWith { table ->
                snapshot.rawQuery("SELECT COUNT(*) FROM $table", null).use { cursor ->
                    cursor.moveToFirst()
                    cursor.getInt(0)
                }
            }
        }

    private fun parseRowCounts(manifest: String): Map<String, Int> =
        BACKUP_TABLES
            .mapNotNull { table ->
                Regex("\\\"$table\\\":(\\d+)")
                    .find(manifest)
                    ?.groupValues
                    ?.get(1)
                    ?.toIntOrNull()
                    ?.let { table to it }
            }.toMap()

    companion object {
        private const val BEFORE_RESTORE_DATABASE = "mizan-before-restore-"
        private const val BEFORE_RESTORE_ATTACHMENTS = "attachments-before-restore-"
        private const val BUFFER_BYTES = 8192

        /** Removes what a restore kept in case it failed. Called once the app has started successfully on the restored data. */
        fun deletePreRestoreCopies(context: Context) {
            context.getDatabasePath("mizan.db").parentFile?.listFiles { file -> file.name.startsWith(BEFORE_RESTORE_DATABASE) }?.forEach {
                it.delete()
            }
            context.filesDir.listFiles { file -> file.name.startsWith(BEFORE_RESTORE_ATTACHMENTS) }?.forEach { it.deleteRecursively() }
        }
    }
}

/** Every table of the database. A table missing here is restored but never counted, so the table-list test compares it with the schema. */
internal val BACKUP_TABLES =
    listOf(
        "currencies",
        "fx_rates",
        "accounts",
        "account_buckets",
        "categories",
        "labels",
        "payees",
        "income_sources",
        "split_templates",
        "split_lines",
        "record_templates",
        "budgets",
        "planned_payments",
        "planned_occurrences",
        "debts",
        "budget_alerts",
        "transactions",
        "entries",
        "attachments",
        "record_labels",
        "payment_source_balances",
        "tracker_effects",
        "inbox_drafts",
        "assets",
        "asset_transactions",
        "price_snapshots",
        "goals",
        "goal_links",
        "goal_contributions",
    )
