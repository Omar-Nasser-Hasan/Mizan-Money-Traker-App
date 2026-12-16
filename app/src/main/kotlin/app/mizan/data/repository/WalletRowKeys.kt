// Copyright (c) 2026 Mizan contributors
package app.mizan.data.repository

import app.mizan.domain.io.WalletImportRecord
import java.security.MessageDigest

/** A Wallet row is identified by what it says, so importing a longer export again skips the rows already imported. */
internal object WalletRowKeys {
    /** One key per record: its content hash plus how many identical rows came before it in the file. */
    fun keys(records: List<WalletImportRecord>): List<String> {
        val seen = HashMap<String, Int>()
        return records.map { record ->
            val content =
                listOf(
                    record.date.toString(),
                    record.account.trim(),
                    record.kind.name,
                    record.category.trim(),
                    record.amountMinor.toString(),
                    record.currency,
                    record.note.orEmpty().trim(),
                    record.destination.orEmpty().trim(),
                ).joinToString("|")
            val occurrence = seen.merge(content, 1, Int::plus) ?: 1
            "wallet-${sha256(content).take(HASH_LENGTH)}-$occurrence"
        }
    }

    /** The key earlier versions gave a row: a hash of the whole file and mapping, plus the row's position. */
    fun legacyKeys(
        csv: String,
        mapping: Map<String, String>,
        count: Int,
    ): List<String> {
        val digest = sha256(csv + mapping.toSortedMap())
        return List(count) { "wallet-$digest-$it" }
    }

    private fun sha256(value: String): String =
        MessageDigest
            .getInstance("SHA-256")
            .digest(value.encodeToByteArray())
            .joinToString("") { "%02x".format(it) }

    private const val HASH_LENGTH = 32
}
