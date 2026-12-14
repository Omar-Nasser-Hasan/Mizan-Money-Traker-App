// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.ledger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EntrySaveTest {
    @Test
    fun `save needs a valid amount`() {
        listOf("100", "1,000").forEach { assertTrue(it, save(amount = it).allowed) }
        listOf("", "0", "1,5", "5+").forEach { amount ->
            assertFalse(amount, save(amount = amount).allowed)
            assertFalse(amount, save(isTransfer = true, amount = amount).allowed)
        }
    }

    @Test
    fun `a blank fee means no fee`() {
        val result = save(isTransfer = true, fee = "", suggestion = 5_000L)

        assertTrue(result.allowed)
        assertEquals(0L, result.feeMinor)
    }

    @Test
    fun `a typed fee is posted`() {
        assertEquals(150L, save(isTransfer = true, fee = "1.50").feeMinor)
    }

    @Test
    fun `an invalid fee blocks a transfer and is never posted`() {
        listOf("1,5", "0", "abc", "1.005").forEach { fee ->
            val result = save(isTransfer = true, fee = fee)

            assertFalse(fee, result.allowed)
            assertEquals(fee, 0L, result.feeMinor)
        }
    }

    @Test
    fun `a blank amount received takes the market suggestion`() {
        val result = save(isTransfer = true, received = "", suggestion = 5_000L)

        assertTrue(result.allowed)
        assertEquals(5_000L, result.receivedMinor)
    }

    @Test
    fun `a blank amount received without a suggestion blocks the transfer and asks for it`() {
        listOf(null, 0L).forEach { suggestion ->
            val result = save(isTransfer = true, received = "", suggestion = suggestion)

            assertFalse("$suggestion", result.allowed)
            assertTrue("$suggestion", result.needsReceived)
            assertEquals("$suggestion", 0L, result.receivedMinor)
        }
    }

    @Test
    fun `an amount received is only asked for once the rest can be judged`() {
        assertFalse(save(isTransfer = true, amount = "", received = "").needsReceived)
        assertFalse(save(isTransfer = true, received = "1,5").needsReceived)
        assertFalse(save(isTransfer = true, received = "", suggestion = 5_000L).needsReceived)
        assertFalse(save(isTransfer = false).needsReceived)
    }

    @Test
    fun `nothing saves until the currency's decimals are loaded`() {
        assertFalse(save(decimalsKnown = false).allowed)
        assertFalse(save(isTransfer = true, received = "100", decimalsKnown = false).allowed)
        assertTrue(save(isTransfer = true, received = "100").allowed)
    }

    @Test
    fun `a typed amount received wins over the suggestion`() {
        assertEquals(120_000L, save(isTransfer = true, received = "1,200", suggestion = 5_000L).receivedMinor)
    }

    @Test
    fun `an invalid amount received is never replaced by the suggestion`() {
        listOf("1,5", "0", "5÷0", "EGP 5").forEach { received ->
            val result = save(isTransfer = true, received = received, suggestion = 5_000L)

            assertEquals(received, 0L, result.receivedMinor)
            assertFalse(received, result.allowed)
        }
    }

    @Test
    fun `fee and amount received do not block other kinds`() {
        assertTrue(save(isTransfer = false, fee = "1,5", received = "1,5").allowed)
    }

    private fun save(
        isTransfer: Boolean = false,
        amount: String = "100",
        fee: String = "",
        received: String = "",
        suggestion: Long? = null,
        decimalsKnown: Boolean = true,
    ) = EntrySave.of(
        isTransfer,
        EntryCalculator.parse(amount, 2),
        EntryCalculator.parse(fee, 2),
        EntryCalculator.parse(received, 2),
        suggestion,
        decimalsKnown,
    )
}
