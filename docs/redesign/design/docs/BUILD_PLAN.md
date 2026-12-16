# Build plan

Screen ids match `screens/{dark,light}/<Id>.png` and `html/<Id>.dc.html`.

## Phase 0: foundation
1. Copy `design/compose/*.kt` into `app/src/main/kotlin/app/mizan/ui/v2/theme/`, and the fonts into `res/font/`.
2. Wire `MizanTheme` to the existing theme setting (System / Dark / Light / True black).
3. Build every composable in `COMPONENTS.md`, starting with `AmountText` (including Hide amounts), `FormActionBar`, `MizanBottomNav` and `BottomSheet`.
4. Build a component gallery screen in all three themes, plus a screenshot test.

## Phase 1: Home and Records
`Home`, `HomeHidden`, `HomeLoading`, `Records`, `RecordsEmpty`, `RecordFilters`, `PeriodSheet`, `RecordDetail`, `RecordDetailLinked`, `RecordUpdated`, `Trash`, `Inbox`, `VoiceReview`

## Phase 2: Entry
`AddExpense`, `AddIncome`, `AddTransfer`, `AddInvestment`, `AddExpenseError`, `EditDebtRecord`, `DiscardChanges`, `CategorySheet`, `IncomeSplitSheet`, `IncomeSplitError`, `MoreDetailsSheet`

## Phase 3: Accounts
`AccountDetail`, `CardDetail`, `AccountEditor`, `FixBalanceSheet`, `PayCardSheet`

## Phase 4: Stats
`StatsCashFlow`, `StatsSpending`, `StatsBalance`, `StatsTracker`, `StatsOutlook`, `StatsReports`

## Phase 5: Plan
`PlanBudgets`, `BudgetEditor`, `BudgetSpentSheet`, `PlanPlanned`, `PlannedEditor`, `PlannedTransferError`, `PlanGoals`, `GoalDetail`, `GoalEditor`, `PlanDebts`, `DebtEditor`, `DeleteDebtDialog`, `RepaymentSheet`

## Phase 6: Wealth
`Wealth`, `WealthInflation`, `OtherCurrencies`, `AssetDetail`, `BuyAsset`, `SellAsset`, `AddHolding`, `LinkLotSheet`, `UpdatePrices`

## Phase 7: More, Settings, onboarding
`More`, `Settings`, `Currencies`, `Categories`, `Templates`, `Notifications`, `Security`, `Backup`, `BackupPassphrase`, `DataSources`, `QuickEntry`, `About`, `Zakat`, `ImportData`, `ExportData`, `BatteryGuide`, `SmsGuide`, `Welcome`, `OnboardAccounts`, `OnboardSplit`, `OnboardCategories`, `OnboardSecure`, `AppLock`

## Definition of done (each screen)
- [ ] It matches the dark and light PNGs on a phone: layout, spacing, type and colours.
- [ ] It uses only theme tokens and shared composables.
- [ ] It's bound to real data; nothing in the designs is copied as data.
- [ ] It has loading (skeleton), empty, error-with-retry, and stale/offline where rates or prices appear.
- [ ] Hide amounts masks every amount on the screen.
- [ ] It works at 1.3x font, with Arabic user text RTL, 48 dp targets and TalkBack labels.
- [ ] Every "goes to" link in `SCREENS.md` is wired.
- [ ] It has a Compose UI test (populated, empty, loading) and a screenshot saved to `docs/ui/shots/`.
- [ ] The money rules, the ledger and the schema are unchanged.
