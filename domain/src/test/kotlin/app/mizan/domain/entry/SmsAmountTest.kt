// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.entry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsAmountTest {
    @Test
    fun `an unread amount is stored as the marker and reads back as not read`() {
        assertEquals(SmsAmount.NOT_READ, SmsAmount.stored(null))
        assertFalse(SmsAmount.isRead(SmsAmount.stored(null)))
    }

    @Test
    fun `a parsed amount is stored unchanged and counts as read`() {
        assertEquals(1L, SmsAmount.stored(1L))
        assertTrue(SmsAmount.isRead(1L))
    }
}
