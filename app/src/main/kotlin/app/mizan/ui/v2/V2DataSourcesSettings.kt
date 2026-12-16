// Copyright (c) 2026 Mizan contributors
@file:Suppress("ktlint:standard:function-naming")

package app.mizan.ui.v2

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mizan.R
import app.mizan.data.repository.MizanRepository
import app.mizan.data.settings.SettingFlag
import app.mizan.ui.v2.theme.Mizan
import app.mizan.ui.v2.theme.MizanType
import kotlinx.coroutines.launch

@Composable
fun V2DataSourcesScreen(
    repository: MizanRepository,
    onNavigate: (V2Route) -> Unit,
) {
    val state by repository.settings.snapshots.collectAsStateWithLifecycle(null)
    val prices by remember(repository) { repository.observeLatestPrices() }.collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    V2SettingsList {
        if (state == null) {
            items(3) { Skeleton(Modifier.fillMaxWidth(), 80.dp) }
        } else {
            item {
                ListCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.p13_gold_provider), style = MizanType.section)
                        Toggle(
                            state!![SettingFlag.GOLD_AUTO],
                            { scope.launch { repository.settings.set(SettingFlag.GOLD_AUTO, it) } },
                            stringResource(R.string.p13_gold_auto),
                        )
                        Text(stringResource(R.string.p13_gold_provider_note))
                        MizanButton(stringResource(R.string.p13_provider_link), {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://getdaleelak.com")))
                        }, kind = MizanButtonKind.Ghost)
                    }
                }
            }
            item {
                ListCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.p13_stock_provider), style = MizanType.section)
                        Text(stringResource(R.string.p13_stock_manual))
                        MizanButton(stringResource(R.string.p13_update_prices), { onNavigate(V2Route.Prices) })
                    }
                }
            }
            item {
                ListCard {
                    V2SettingRow(
                        "currency_exchange",
                        stringResource(R.string.p13_currencies),
                        stringResource(R.string.p13_fx_provider),
                    ) { onNavigate(V2Route.Currencies) }
                }
            }
            prices.forEach { price ->
                item(key = "${price.key}:${price.asOf}") {
                    ListCard {
                        Column(Modifier.padding(16.dp)) {
                            Text(price.assetId ?: price.key, style = MizanType.section)
                            Text(price.source)
                            Text(
                                java.time.Instant
                                    .ofEpochMilli(price.asOf)
                                    .atZone(java.time.ZoneId.of("Africa/Cairo"))
                                    .toString(),
                            )
                        }
                    }
                }
            }
            item { Text(stringResource(R.string.p13_price_fallback), color = Mizan.colors.dim) }
        }
    }
}
