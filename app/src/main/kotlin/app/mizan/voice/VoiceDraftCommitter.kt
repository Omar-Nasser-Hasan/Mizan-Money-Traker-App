// Copyright (c) 2026 Mizan contributors
package app.mizan.voice

import app.mizan.domain.entry.DraftRecord
import app.mizan.domain.ledger.LedgerPosting
import java.math.BigDecimal
import java.time.LocalDate

class VoiceDraftCommitter(
    private val postBatch: suspend (List<LedgerPosting>) -> Unit,
) {
    suspend fun saveAll(
        drafts: List<DraftRecord>,
        accounts: Set<String>,
        ratesToEgp: Map<String, BigDecimal>,
        payeeIds: Map<String, String> = emptyMap(),
        bookingRates: Map<Pair<String, LocalDate>, BigDecimal> = emptyMap(),
    ): Int {
        check(
            VoiceSaveFault.ACCOUNT,
            drafts.all { draft ->
                if (draft.kind == app.mizan.domain.entry.DraftKind.INCOME && draft.incomeAllocations.isNotEmpty()) {
                    draft.incomeAllocations.all { it.accountId in accounts }
                } else {
                    draft.accountId in accounts
                }
            },
        )
        check(VoiceSaveFault.AMOUNT, drafts.all { it.amountMinor != null })
        check(VoiceSaveFault.CATEGORY, drafts.all { it.categoryId != null })
        check(VoiceSaveFault.PAYMENT_TYPE, drafts.all { it.paymentType != null })

        fun rate(draft: DraftRecord) = bookingRates[draft.currency to draft.date] ?: ratesToEgp[draft.currency]
        check(VoiceSaveFault.RATE, drafts.all { (rate(it) ?: BigDecimal.ZERO) > BigDecimal.ZERO })
        val postings =
            drafts.map { draft ->
                VoiceDraftPoster.posting(
                    draft,
                    requireNotNull(draft.accountId),
                    requireNotNull(rate(draft)),
                    payeeId =
                        draft.payee
                            ?.trim()
                            ?.lowercase()
                            ?.let(payeeIds::get),
                )
            }
        if (postings.isNotEmpty()) postBatch(postings)
        return postings.size
    }
}

private fun check(
    fault: VoiceSaveFault,
    ok: Boolean,
) {
    if (!ok) throw VoiceSaveException(fault)
}

/** What stopped a reviewed voice batch from saving; the screen shows its own text for each. */
enum class VoiceSaveFault(
    val message: String,
) {
    ACCOUNT("Choose an account for each voice draft before saving."),
    AMOUNT("Enter an amount for each voice draft before saving."),
    CATEGORY("Choose a category for each voice draft before saving."),
    PAYMENT_TYPE("Choose the cash, bank, or card source for each voice draft before saving."),
    RATE("A booking rate is required for every voice draft currency."),
}

class VoiceSaveException(
    val fault: VoiceSaveFault,
) : IllegalArgumentException(fault.message)
