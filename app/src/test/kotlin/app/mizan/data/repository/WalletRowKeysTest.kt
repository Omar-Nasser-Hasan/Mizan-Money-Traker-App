// Copyright (c) 2026 Mizan contributors
package app.mizan.data.repository

import app.mizan.domain.io.WalletImportKind
import app.mizan.domain.io.WalletImportRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WalletRowKeysTest {
    private fun row(
        day: String = "2026-10-01",
        amount: Long = 5_000,
        note: String? = "lunch",
    ) = WalletImportRecord(LocalDate.parse(day), "Cash", "Food", "EGP", amount, WalletImportKind.EXPENSE, note)

    @Test fun `a row keeps its key when the export grows or is reordered`() {
        val a = row("2026-10-01", 1_000)
        val b = row("2026-10-02", 2_000)
        val first = WalletRowKeys.keys(listOf(a, b))
        val longer = WalletRowKeys.keys(listOf(row("2026-09-30", 300), b, a, row("2026-10-03", 400)))
        assertEquals(first[0], longer[2])
        assertEquals(first[1], longer[1])
    }

    @Test fun `identical rows get distinct keys by occurrence`() {
        val keys = WalletRowKeys.keys(listOf(row(), row(), row()))
        assertEquals(3, keys.toSet().size)
        assertEquals(keys, WalletRowKeys.keys(listOf(row(), row(), row())))
    }

    @Test fun `any difference in the row changes the key`() {
        val base = WalletRowKeys.keys(listOf(row())).single()
        listOf(row(day = "2026-10-02"), row(amount = 5_001), row(note = "dinner"), row(note = null)).forEach {
            assertNotEquals(base, WalletRowKeys.keys(listOf(it)).single())
        }
    }

    @Test fun `legacy keys depend on the whole file and the position`() {
        val one = WalletRowKeys.legacyKeys("a,b", emptyMap(), 2)
        val other = WalletRowKeys.legacyKeys("a,b,c", emptyMap(), 2)
        assertEquals(2, one.size)
        assertTrue(one.none { it in other })
    }
}
