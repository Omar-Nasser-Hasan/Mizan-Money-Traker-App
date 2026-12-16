// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.entry

import app.mizan.domain.ledger.SplitLine
import app.mizan.domain.ledger.SplitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.system.measureNanoTime

class VoiceParserTest {
    private val today = LocalDate.of(2026, 10, 17)
    private val context =
        ParserContext(
            accounts = listOf(ParserAccount("fun", setOf("fun", "الفن")), ParserAccount("cash", setOf("cash", "كاش"))),
            categories =
                listOf(
                    ParserCategory("food", setOf("food", "طعام")),
                    ParserCategory("transport", setOf("transport", "مواصلات")),
                    ParserCategory("fuel", setOf("fuel", "وقود")),
                    ParserCategory("utilities", setOf("utilities", "مرافق")),
                    ParserCategory("charity", setOf("charity", "صدقه")),
                ),
            learnedPayees = mapOf("starbucks" to "food"),
            today = today,
        )

    @Test fun `confidence adds the category bonus even when an account was found`() {
        val draft = VoiceParser.parse("spent 5 on lunch from fun", context).single()
        assertEquals(100, draft.confidence)
    }

    @Test fun `forgot is not the income word got`() {
        assertEquals(DraftKind.EXPENSE, VoiceParser.parse("spent 40 on a forgot password fee", context).single().kind)
        assertEquals(DraftKind.INCOME, VoiceParser.parse("got 40 from fun", context).single().kind)
    }

    @Test fun `eighty English and Egyptian Arabic fixtures are exact`() {
        val english =
            listOf("lunch" to "food", "taxi" to "transport", "fuel" to "fuel", "coffee" to "food", "electricity" to "utilities")
                .flatMap { (phrase, category) ->
                    (1..8).map { amount -> Fixture("spent $amount on $phrase from fun", amount * 100L, category, "fun") }
                }
        val arabic =
            listOf("غداء" to "food", "تاكسي" to "transport", "بنزين" to "fuel", "قهوة" to "food", "كهرباء" to "utilities")
                .flatMap { (phrase, category) ->
                    (1..8).map { amount ->
                        val arabicAmount = amount.toString().map { "٠١٢٣٤٥٦٧٨٩"[it.digitToInt()] }.joinToString("")
                        Fixture("دفعت $arabicAmount جنيه في $phrase من الفن", amount * 100L, category, "fun")
                    }
                }
        val fixtures = english + arabic
        assertEquals(80, fixtures.size)
        fixtures.forEach { fixture -> assertFixture(fixture) }
    }

    @Test fun `splits multiple English and Arabic records while carrying the account`() {
        val english = VoiceParser.parse("spent 120 on lunch from fun and 50 taxi", context)
        val arabic = VoiceParser.parse("دفعت ١٢٠ غداء من الفن و ٥٠ تاكسي", context)
        listOf(english, arabic).forEach { drafts ->
            assertEquals(2, drafts.size)
            assertEquals(listOf(12_000L, 5_000L), drafts.map { it.amountMinor })
            assertEquals(listOf("food", "transport"), drafts.map { it.categoryId })
            assertEquals(listOf("fun", "fun"), drafts.map { it.accountId })
        }
    }

    @Test fun `a comma inside a number groups thousands and never splits or becomes a decimal point`() {
        val drafts = VoiceParser.parse("coffee 1,000", context)

        assertEquals(listOf<Long?>(100_000L), drafts.map { it.amountMinor })
    }

    @Test fun `records split on an Arabic comma or a comma followed by a space`() {
        listOf("قهوة 50، أكل 120", "coffee 50, food 120", "coffee 1,050، food 120").forEach { transcript ->
            assertEquals(transcript, 2, VoiceParser.parse(transcript, context).size)
        }
    }

    @Test fun `an unreadable amount is kept as a draft without an amount`() {
        listOf("coffee 1,5", "coffee 0", "coffee 1.005", "coffee .5").forEach { transcript ->
            val drafts = VoiceParser.parse(transcript, context)

            assertEquals(transcript, 1, drafts.size)
            assertEquals(transcript, null, drafts.single().amountMinor)
        }
    }

    @Test fun `an unreadable amount is not merged into the income before it`() {
        val drafts = VoiceParser.parse("received 2000 EGP, put 1,5 in investments", context)

        assertEquals(listOf<Long?>(200_000L, null), drafts.map { it.amountMinor })
    }

    @Test fun `spoken words and thousands suffixes are read without guessing`() {
        fun amount(transcript: String) = VoiceParser.parse(transcript, context).single()

        assertEquals(5_000L, amount("دفعت خمسين تاكسي").amountMinor)
        assertEquals(150_000L, amount("spent 1.5k on lunch").amountMinor)
        assertEquals(1_500L, amount("spent 1.5k yen on lunch").amountMinor)
        assertEquals("KWD", amount("spent 50 kwd on lunch").currency)
        assertEquals(50_000L, amount("spent 50 kwd on lunch").amountMinor)
    }

    @Test fun `extracts currency relative dates income and learned payee`() {
        val drafts = VoiceParser.parse("received 12.5 dollars at Starbucks yesterday from cash", context)
        assertEquals(1, drafts.size)
        assertEquals(DraftKind.INCOME, drafts.single().kind)
        assertEquals(1_250L, drafts.single().amountMinor)
        assertEquals("USD", drafts.single().currency)
        assertEquals(today.minusDays(1), drafts.single().date)
        assertEquals("cash", drafts.single().accountId)
        assertEquals("food", drafts.single().categoryId)
    }

    @Test fun `recognizes explicit cash debit and credit card payment sources`() {
        val drafts =
            listOf("spent 20 EGP on lunch cash", "spent 20 EGP on lunch debit card", "spent 20 EGP on lunch credit card")
                .map { VoiceParser.parse(it, context).single() }
        assertEquals(
            listOf(
                app.mizan.domain.ledger.PaymentType.CASH,
                app.mizan.domain.ledger.PaymentType.DEBIT,
                app.mizan.domain.ledger.PaymentType.CREDIT,
            ),
            drafts.map { it.paymentType },
        )
    }

    @Test fun `uses saved split amounts for income and explicit destination overrides it across one session`() {
        val investmentContext =
            context.copy(
                accounts = context.accounts + ParserAccount("invest", setOf("Investment", "investments")),
                defaultIncomeSplitLines =
                    listOf(
                        SplitLine("fun-line", "saved", "fun", SplitMode.PERCENT, 5000),
                        SplitLine("invest-line", "saved", "invest", SplitMode.PERCENT, 5000),
                    ),
                defaultIncomeRemainderAccountId = "fun",
            )

        val drafts =
            VoiceParser.parse(
                "received 2000 EGP, received 300 EGP and put it in investments, spent 40 EGP cash",
                investmentContext,
            )

        assertEquals(3, drafts.size)
        assertEquals(listOf("fun", "invest"), drafts[0].incomeAllocations.map { it.accountId })
        assertEquals(listOf(100_000L, 100_000L), drafts[0].incomeAllocations.map { it.amountMinor })
        assertEquals(listOf("invest"), drafts[1].incomeAllocations.map { it.accountId })
        assertEquals(30_000L, drafts[1].incomeAllocations.single().amountMinor)
        assertEquals(4_000L, drafts[2].amountMinor)
        assertEquals(app.mizan.domain.ledger.PaymentType.CASH, drafts[2].paymentType)
    }

    @Test fun `normalization and parsing stay below fifty milliseconds for fixture corpus`() {
        val inputs = (1..80).map { "spent $it on coffee from fun" }
        inputs.forEach { VoiceParser.parse(it, context) }
        val elapsed = inputs.maxOf { input -> measureNanoTime { VoiceParser.parse(input, context) } }
        assertTrue("slowest parse took ${elapsed / 1_000_000.0} ms", elapsed < 50_000_000)
    }

    private fun assertFixture(fixture: Fixture) {
        val draft = VoiceParser.parse(fixture.input, context).single()
        assertEquals(fixture.amountMinor, draft.amountMinor)
        assertEquals(fixture.input, fixture.categoryId, draft.categoryId)
        assertEquals(fixture.accountId, draft.accountId)
        assertEquals(DraftKind.EXPENSE, draft.kind)
        assertEquals("EGP", draft.currency)
    }

    private data class Fixture(
        val input: String,
        val amountMinor: Long,
        val categoryId: String,
        val accountId: String,
    )
}
