// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.ledger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EntryPresetTest {
    private val decimals = mapOf("EGP" to 2, "JPY" to 0, "KWD" to 3)

    @Test
    fun `a template switches to its own currency and writes its amount with those decimals`() {
        assertEquals(EntryPreset("KWD", "1.234"), EntryPreset.fill("KWD", 1_234L, "EGP", decimals::get))
        assertEquals(EntryPreset("JPY", "500"), EntryPreset.fill("JPY", 500L, "EGP", decimals::get))
    }

    @Test
    fun `typed text is re-checked against the template's currency and never rounded`() {
        val preset = EntryPreset.fill("JPY", null, "EGP", decimals::get)

        assertEquals(EntryPreset("JPY", null), preset)
        assertEquals(
            EntryAmount.Invalid(EntryAmount.Error.TOO_MANY_DECIMALS),
            EntryCalculator.parse("1.5", decimals.getValue(preset.currency)),
        )
    }

    @Test
    fun `a template without a currency keeps the current one`() {
        assertEquals(EntryPreset("EGP", "12.50"), EntryPreset.fill(null, 1_250L, "EGP", decimals::get))
    }

    @Test
    fun `an amount is not written while the currency's decimals are unknown`() {
        assertNull(EntryPreset.fill("USD", 1_250L, "EGP", decimals::get).expression)
    }
}
