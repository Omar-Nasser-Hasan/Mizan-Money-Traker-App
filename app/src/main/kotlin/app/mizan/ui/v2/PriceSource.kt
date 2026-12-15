// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.annotation.StringRes
import app.mizan.R

/** How a holding's displayed price was found; the label is resolved where it is shown. */
enum class PriceSource(
    @StringRes val label: Int,
) {
    MANUAL(R.string.price_source_manual),
    AUTO(R.string.price_source_auto),
    DERIVED(R.string.price_source_derived),
    LAST_TRADE(R.string.wealth_last_trade),
    NONE(R.string.wealth_no_saved_price),
}
