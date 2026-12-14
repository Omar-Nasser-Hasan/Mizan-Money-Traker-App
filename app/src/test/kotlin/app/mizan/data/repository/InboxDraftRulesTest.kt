// Copyright (c) 2026 Mizan contributors
package app.mizan.data.repository

import app.mizan.domain.entry.SmsParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Instant

class InboxDraftRulesTest {
    // A real redacted Banque Misr sample; the unread case changes only its amount.
    private val message =
        "Thank you for using BM credit card *****4417 " +
            "now debited by EGP 470 at FAWRY*PANCAKES   on 03/10/2026 , available now EGP 22990.85 For more info join https://bnkmsr.com/online"

    private fun draft(text: String) = requireNotNull(SmsParser.parse("Banque Misr", text, Instant.EPOCH)).toInboxDraft("SMS", 1L)

    private val read = draft(message)
    private val unread = draft(message.replace("EGP 470", "EGP 4,7"))

    @Test
    fun `an unread amount is stored as not read and never guessed`() {
        assertEquals(0L, unread.amountMinor)
        assertEquals(2_299_085L, unread.balanceMinor)
    }

    @Test
    fun `an unread draft offers no amount to show or to match by`() {
        assertNull(unread.readAmountMinor)
        assertEquals(47_000L, read.readAmountMinor)
    }

    @Test
    fun `an unread draft cannot be confirmed`() {
        val refused = assertThrows(IllegalStateException::class.java) { requireConfirmable(unread) }

        assertEquals("The amount was not read; enter it in Entry", refused.message)
        assertEquals(read, requireConfirmable(read))
    }

    @Test
    fun `a handled or missing draft cannot be confirmed`() {
        assertThrows(IllegalStateException::class.java) { requireConfirmable(read.copy(status = "CONFIRMED")) }
        assertThrows(IllegalStateException::class.java) { requireConfirmable(null) }
    }
}
