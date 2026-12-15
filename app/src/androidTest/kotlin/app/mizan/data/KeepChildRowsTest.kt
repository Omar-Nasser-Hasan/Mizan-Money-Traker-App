// Copyright (c) 2026 Mizan contributors
package app.mizan.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.mizan.data.db.AppDatabase
import app.mizan.data.db.CurrencyEntity
import app.mizan.data.repository.MizanRepository
import app.mizan.domain.assets.Asset
import app.mizan.domain.assets.AssetTransaction
import app.mizan.domain.assets.AssetTransactionKind
import app.mizan.domain.assets.AssetType
import app.mizan.domain.ports.GoldPriceProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Saving a parent row again must never delete the child rows that cascade from it. */
@RunWith(AndroidJUnit4::class)
class KeepChildRowsTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: MizanRepository

    @Before
    fun open() =
        runBlocking {
            database =
                Room
                    .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
                    .allowMainThreadQueries()
                    .build()
            repository =
                MizanRepository(
                    database.currencyDao(),
                    database,
                    database.fxRateDao(),
                    database.accountDao(),
                    database.referenceDataDao(),
                    database.incomeSetupDao(),
                    database.inboxDao(),
                    database.planningDao(),
                    database.ledgerDao(),
                    database.assetDao(),
                    object : GoldPriceProvider {
                        override suspend fun latest() = null
                    },
                    ApplicationProvider.getApplicationContext(),
                    OkHttpClient(),
                    Clock.fixed(Instant.parse("2026-10-19T12:00:00Z"), ZoneOffset.UTC),
                )
            database.currencyDao().upsertAll(
                listOf(CurrencyEntity("EGP", "Pound", "EGP", 2, true), CurrencyEntity("USD", "Dollar", "$", 2, true)),
            )
        }

    @After
    fun close() = database.close()

    @Test
    fun editingAHoldingKeepsEveryLot() =
        runBlocking {
            repository.saveAccount("cash", "Cash", "CASH", "#000000", "wallet", "EGP", 100_000)
            val asset = Asset("gold", "21K gold", AssetType.GOLD, "21K", "EGP", "g")
            repository.saveAsset(asset)
            repository.postAssetTrade(
                AssetTransaction(
                    "buy",
                    asset.id,
                    AssetTransactionKind.BUY,
                    LocalDate.parse("2026-10-19"),
                    BigDecimal.ONE,
                    BigDecimal("50"),
                    0,
                    5_000,
                ),
                "cash",
                2,
                BigDecimal.ONE,
            )

            repository.saveAsset(asset.copy(name = "Renamed gold"))

            assertEquals(
                "Renamed gold",
                repository
                    .observeAssets()
                    .first()
                    .single()
                    .name,
            )
            assertEquals(listOf("buy"), repository.observeAllAssetTransactions().first().map { it.id })
        }

    @Test
    fun savingAnAccountAgainKeepsTheBucketsItDoesNotMention() =
        runBlocking {
            repository.saveAccount(
                "wallet",
                "Wallet",
                "CASH",
                "#000000",
                "wallet",
                "EGP",
                0,
                buckets = mapOf("EGP" to 1_000L, "USD" to 500L),
            )

            repository.saveAccount("wallet", "Wallet renamed", "CASH", "#000000", "wallet", "EGP", 2_000)

            val buckets = repository.observeBuckets("wallet").first().associate { it.currency to it.openingMinor }
            assertEquals(mapOf("EGP" to 2_000L, "USD" to 500L), buckets)
            assertEquals(
                "Wallet renamed",
                repository
                    .observeAccounts()
                    .first()
                    .single()
                    .name,
            )
        }
}
