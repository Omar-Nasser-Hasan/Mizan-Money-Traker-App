// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.annotation.StringRes
import app.mizan.R

/** Typed destinations retained across activity and process recreation. */
sealed interface V2Route {
    val path: String

    @get:StringRes val titleRes: Int
    val presentation: V2Presentation

    data object Home : V2Route by screen("home", R.string.ui_home)

    data object Records : V2Route by screen("records", R.string.ui_records)

    data object ExpenseEntry : V2Route by form("entry:EXPENSE", R.string.shortcut_add_expense)

    data object ZakatEntry : V2Route by form("entry:zakat", R.string.route_log_zakat_payment)

    data object IncomeEntry : V2Route by form("entry:INCOME", R.string.shortcut_add_income)

    data object TransferEntry : V2Route by form("entry:TRANSFER", R.string.record_transfer)

    data class CardPayment(
        val cardId: String,
    ) : V2Route by form("entry:card-payment:$cardId", R.string.account_pay_card)

    data class RecordDetail(
        val id: String,
    ) : V2Route by screen("record:$id", R.string.route_record_details)

    data class EditEntry(
        val id: String,
    ) : V2Route by form("entry:edit:$id", R.string.record_edit_record)

    data class InboxDraftEntry(
        val id: String,
    ) : V2Route by form("entry:inbox:$id", R.string.route_review_bank_draft)

    data class AccountDetail(
        val id: String,
    ) : V2Route by screen("account:$id", R.string.route_account_details)

    data object NewAccount : V2Route by form("accounts:new", R.string.account_new_account)

    data class EditAccount(
        val id: String,
    ) : V2Route by form("accounts:edit:$id", R.string.account_edit_account)

    data object Currencies : V2Route by screen("currencies", R.string.p13_currencies)

    data object Categories : V2Route by screen("categories", R.string.p13_categories)

    data object Templates : V2Route by screen("templates", R.string.p13_templates)

    data object Settings : V2Route by screen("settings", R.string.app_settings_2)

    data object Notifications : V2Route by screen("notifications", R.string.p13_notifications)

    data object Backup : V2Route by screen("backup", R.string.p13_backup)

    data object More : V2Route by screen("more", R.string.p13_more)

    data object Budgets : V2Route by screen("plan:budgets", R.string.home_budgets)

    data object NewBudget : V2Route by form("plan:budget:new", R.string.route_new_budget)

    data class EditBudget(
        val id: String,
    ) : V2Route by form("plan:budget:edit:$id", R.string.route_edit_budget)

    data object PlannedPayments : V2Route by screen("plan:planned", R.string.stats_planned_payments)

    data object NewPlannedPayment : V2Route by form("plan:planned:new", R.string.route_new_planned_payment)

    data class EditPlannedPayment(
        val id: String,
    ) : V2Route by form("plan:planned:edit:$id", R.string.route_edit_planned_payment)

    data class PlannedEntry(
        val id: String,
        val dueDate: String,
    ) : V2Route by form("plan:planned-entry:$id:$dueDate", R.string.route_confirm_planned_payment)

    data object Debts : V2Route by screen("plan:debts", R.string.debt_debts)

    data object NewDebt : V2Route by form("plan:debt:new", R.string.route_new_debt)

    data class EditDebt(
        val id: String,
    ) : V2Route by form("plan:debt:edit:$id", R.string.route_edit_debt)

    data object Goals : V2Route by screen("plan:goals", R.string.debt_goals)

    data object NewGoal : V2Route by form("plan:goal:new", R.string.route_new_goal)

    data class EditGoal(
        val id: String,
    ) : V2Route by form("plan:goal:edit:$id", R.string.goal_edit_goal)

    data object BalanceStats : V2Route by screen("stats:balance", R.string.stats_balance)

    data object CashFlowStats : V2Route by screen("stats:cashflow", R.string.stats_cash_flow)

    data object SpendingStats : V2Route by screen("stats:spending", R.string.stats_spending)

    data object PeriodSelector : V2Route by sheet("stats:period", R.string.period_select_period)

    data object Wealth : V2Route by screen("wealth", R.string.ui_wealth)

    data object BuyAsset : V2Route by form("asset:buy", R.string.route_buy_asset)

    data class AssetDetail(
        val id: String,
    ) : V2Route by screen("asset:$id", R.string.route_asset_details)

    data class AssetTrade(
        val id: String,
        val selling: Boolean,
    ) : V2Route by form(
            "asset:trade:$id:${if (selling) "SELL" else "BUY"}",
            if (selling) R.string.route_sell_asset else R.string.route_buy_asset,
        )

    data object Prices : V2Route by screen("prices", R.string.p13_update_prices)

    // Destinations the existing backend requires but that did not have a supplied Stitch mockup.
    data object DataSources : V2Route by screen("settings:data-sources", R.string.p13_sources)

    data object QuickEntrySettings : V2Route by screen("settings:quick-entry", R.string.p13_quick)

    data object About : V2Route by screen("about", R.string.p13_about)

    data object Zakat : V2Route by screen("zakat", R.string.p13_zakat)

    data object WalletImport : V2Route by screen("wallet-import", R.string.p13_import)

    data object Export : V2Route by screen("export", R.string.p13_export)

    data object Trash : V2Route by screen("trash", R.string.p13_trash)

    data object Inbox : V2Route by screen("inbox", R.string.inbox_inbox)

    data object VoiceReview : V2Route by sheet("voice:review", R.string.route_voice_review)

    data object AddHolding : V2Route by form("asset:holding:new", R.string.holding_add_holding)

    data object HyperOsGuide : V2Route by screen("battery-guide", R.string.route_battery_and_autostart)

    data object SecuritySettings : V2Route by screen("security:settings", R.string.route_security_settings)

    data object RestrictedSettingsGuide : V2Route by screen("sms:restricted-settings", R.string.route_sms_and_notification_access)

    companion object {
        /** Concrete representatives make every destination navigable and testable without fabricated data. */
        val destinations: List<V2Route> =
            listOf(
                Home,
                Records,
                ExpenseEntry,
                IncomeEntry,
                TransferEntry,
                CardPayment("sample"),
                RecordDetail("sample"),
                EditEntry("sample"),
                InboxDraftEntry("sample"),
                AccountDetail("sample"),
                NewAccount,
                EditAccount("sample"),
                Currencies,
                Categories,
                Templates,
                Settings,
                Notifications,
                Backup,
                More,
                Budgets,
                NewBudget,
                PlannedPayments,
                NewPlannedPayment,
                Debts,
                NewDebt,
                EditDebt("sample"),
                Goals,
                NewGoal,
                EditGoal("sample"),
                BalanceStats,
                CashFlowStats,
                SpendingStats,
                PeriodSelector,
                Wealth,
                BuyAsset,
                AssetDetail("sample"),
                AssetTrade("sample", false),
                Prices,
                DataSources,
                QuickEntrySettings,
                About,
                Zakat,
                WalletImport,
                Export,
                Trash,
                Inbox,
                VoiceReview,
                AddHolding,
                HyperOsGuide,
                SecuritySettings,
                RestrictedSettingsGuide,
            )

        fun fromPath(path: String): V2Route? =
            when {
                path == BuyAsset.path -> {
                    BuyAsset
                }

                path == AddHolding.path -> {
                    AddHolding
                }

                path.startsWith("asset:trade:") -> {
                    val parts = path.removePrefix("asset:trade:").split(':', limit = 2)
                    if (parts.size == 2 && parts[0].isNotBlank()) {
                        AssetTrade(parts[0], parts[1] == "SELL")
                    } else {
                        null
                    }
                }

                path.startsWith(
                    "entry:edit:",
                ) && path.removePrefix("entry:edit:").isNotBlank() -> {
                    EditEntry(path.removePrefix("entry:edit:"))
                }

                path.startsWith(
                    "entry:inbox:",
                ) && path.removePrefix("entry:inbox:").isNotBlank() -> {
                    InboxDraftEntry(path.removePrefix("entry:inbox:"))
                }

                path.startsWith(
                    "entry:card-payment:",
                ) && path.removePrefix("entry:card-payment:").isNotBlank() -> {
                    CardPayment(path.removePrefix("entry:card-payment:"))
                }

                path.startsWith(
                    "accounts:edit:",
                ) && path.removePrefix("accounts:edit:").isNotBlank() -> {
                    EditAccount(path.removePrefix("accounts:edit:"))
                }

                path.startsWith("plan:budget:edit:") && path.removePrefix("plan:budget:edit:").isNotBlank() -> {
                    EditBudget(path.removePrefix("plan:budget:edit:"))
                }

                path.startsWith("plan:planned:edit:") && path.removePrefix("plan:planned:edit:").isNotBlank() -> {
                    EditPlannedPayment(path.removePrefix("plan:planned:edit:"))
                }

                path.startsWith("plan:debt:edit:") && path.removePrefix("plan:debt:edit:").isNotBlank() -> {
                    EditDebt(path.removePrefix("plan:debt:edit:"))
                }

                path.startsWith("plan:goal:edit:") && path.removePrefix("plan:goal:edit:").isNotBlank() -> {
                    EditGoal(path.removePrefix("plan:goal:edit:"))
                }

                path.startsWith("plan:planned-entry:") -> {
                    path
                        .removePrefix("plan:planned-entry:")
                        .split(':', limit = 2)
                        .takeIf {
                            it.size ==
                                2
                        }?.let { PlannedEntry(it[0], it[1]) }
                }

                path.startsWith("record:") && path.removePrefix("record:").isNotBlank() -> {
                    RecordDetail(path.removePrefix("record:"))
                }

                path.startsWith("account:") && path.removePrefix("account:").isNotBlank() -> {
                    AccountDetail(path.removePrefix("account:"))
                }

                path.startsWith("asset:") && path.removePrefix("asset:").isNotBlank() -> {
                    AssetDetail(path.removePrefix("asset:"))
                }

                else -> {
                    destinations.firstOrNull { it.path == path }
                }
            }
    }
}

enum class V2Presentation { SCREEN, FORM, SHEET }

private data class StaticRoute(
    override val path: String,
    @StringRes override val titleRes: Int,
    override val presentation: V2Presentation,
) : V2Route

private fun screen(
    path: String,
    @StringRes titleRes: Int,
): V2Route = StaticRoute(path, titleRes, V2Presentation.SCREEN)

private fun form(
    path: String,
    @StringRes titleRes: Int,
): V2Route = StaticRoute(path, titleRes, V2Presentation.FORM)

private fun sheet(
    path: String,
    @StringRes titleRes: Int,
): V2Route = StaticRoute(path, titleRes, V2Presentation.SHEET)
