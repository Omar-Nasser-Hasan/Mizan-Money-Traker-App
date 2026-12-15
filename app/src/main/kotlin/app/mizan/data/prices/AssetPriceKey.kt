// Copyright (c) 2026 Mizan contributors
package app.mizan.data.prices

import app.mizan.data.db.AssetEntity

/** The price snapshot key an asset is valued with: a gold coin is priced per coin, gold bars and jewellery per gram. */
fun AssetEntity.priceKey(): String =
    when {
        type != "GOLD" -> "MANUAL:$id"
        goldForm == "COIN" -> "GOLD_POUND"
        else -> "GOLD_${symbolOrKarats.uppercase()}"
    }
