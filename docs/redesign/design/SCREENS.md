# Screen map

Every screen of the redesign. PNGs are 2x (780 px wide = 390 dp). Tall screens are shown at full scroll height. Each screen exists in dark (`screens/dark/<Id>.png`, `html/<Id>.dc.html`) and light (`screens/light/<Id>.png`, `html/<Id>Light.dc.html`).


## Onboarding and lock

| Id | Screen | Goes to |
|---|---|---|
| `Welcome` | Welcome | Backup, OnboardAccounts |
| `OnboardAccounts` | Onboarding, accounts | Home, OnboardSplit |
| `OnboardSplit` | Onboarding, income split | Home, OnboardCategories |
| `OnboardCategories` | Onboarding, categories | Home, OnboardSecure |
| `OnboardSecure` | Onboarding, secure it | Home |
| `AppLock` | App lock | Home |

## Home

| Id | Screen | Goes to |
|---|---|---|
| `Home` | Home | AccountDetail, AccountEditor, AddExpense, CardDetail, Inbox, PlanBudgets, PlanDebts, PlanPlanned, RecordDetail, Records, Settings, StatsCashFlow, Wealth |
| `HomeHidden` | Home, amounts hidden | AccountDetail, AccountEditor, AddExpense, CardDetail, Home, Inbox, PlanBudgets, PlanDebts, PlanPlanned, Records, Settings, StatsCashFlow, Wealth |
| `HomeLoading` | Home, loading | Home, PlanBudgets, Records, Settings, StatsCashFlow, Wealth |

## Records, inbox and trash

| Id | Screen | Goes to |
|---|---|---|
| `Records` | Records | AddExpense, Home, Inbox, PeriodSheet, PlanBudgets, RecordDetail, RecordFilters, Settings, StatsCashFlow, Wealth |
| `RecordsEmpty` | Records, no results | AddExpense, Home, Inbox, PeriodSheet, PlanBudgets, RecordFilters, Records, Settings, StatsCashFlow, Wealth |
| `RecordFilters` | Record filters | CategorySheet, Home, PlanBudgets, Records, Settings, StatsCashFlow, Wealth |
| `PeriodSheet` | Period selector | Home, PlanBudgets, Records, Settings, StatsCashFlow, Wealth |
| `RecordDetail` | Record detail | AddExpense, Records |
| `RecordDetailLinked` | Record detail, linked to lot | Records |
| `RecordUpdated` | Record updated, undo | AddExpense, Records |
| `Trash` | Trash | More |
| `Inbox` | Inbox | AddExpense, Records |
| `VoiceReview` | Voice review | AddExpense, Inbox |

## Add and edit a record

| Id | Screen | Goes to |
|---|---|---|
| `AddExpense` | Add expense | AddIncome, AddInvestment, AddTransfer, CategorySheet, Home, MoreDetailsSheet, Templates |
| `AddIncome` | Add income | AddExpense, AddInvestment, AddTransfer, Home, IncomeSplitSheet, MoreDetailsSheet, Templates |
| `AddTransfer` | Add transfer | AddExpense, AddIncome, AddInvestment, Home, Templates |
| `AddInvestment` | Add investment | AddExpense, AddIncome, AddTransfer, Home, Templates |
| `AddExpenseError` | Add expense, invalid amount | AddExpense, AddIncome, AddInvestment, AddTransfer, CategorySheet, Home, MoreDetailsSheet, Templates |
| `EditDebtRecord` | Edit debt record, locked | AddExpense, AddIncome, AddInvestment, AddTransfer, Home, Templates |
| `DiscardChanges` | Discard changes dialog | AddExpense, AddIncome, AddInvestment, AddTransfer, CategorySheet, Home, MoreDetailsSheet, Records, Templates |
| `CategorySheet` | Choose category | AddExpense |
| `IncomeSplitSheet` | Income split | AddIncome |
| `IncomeSplitError` | Income split, invalid | AddIncome |
| `MoreDetailsSheet` | More details | AddExpense |

## Accounts

| Id | Screen | Goes to |
|---|---|---|
| `AccountDetail` | Account detail | AccountEditor, AddExpense, FixBalanceSheet, Home, RecordDetail, Records |
| `CardDetail` | Credit card detail | AccountEditor, AddExpense, Home, PayCardSheet, RecordDetail |
| `AccountEditor` | New account | Home |
| `FixBalanceSheet` | Fix balance | AccountDetail |
| `PayCardSheet` | Pay card | CardDetail |

## Stats

| Id | Screen | Goes to |
|---|---|---|
| `StatsCashFlow` | Stats, cash flow | Home, PeriodSheet, PlanBudgets, Records, Settings, StatsBalance, StatsOutlook, StatsReports, StatsSpending, StatsTracker, Wealth |
| `StatsSpending` | Stats, spending | Home, PeriodSheet, PlanBudgets, Records, Settings, StatsBalance, StatsCashFlow, StatsOutlook, StatsReports, StatsTracker, Wealth |
| `StatsBalance` | Stats, balance | Home, PeriodSheet, PlanBudgets, Records, Settings, StatsCashFlow, StatsOutlook, StatsReports, StatsSpending, StatsTracker, Wealth |
| `StatsTracker` | Stats, cash and bank tracker | Home, PayCardSheet, PeriodSheet, PlanBudgets, Records, Settings, StatsBalance, StatsCashFlow, StatsOutlook, StatsReports, StatsSpending, Wealth |
| `StatsOutlook` | Stats, outlook | Home, PeriodSheet, PlanBudgets, Records, Settings, StatsBalance, StatsCashFlow, StatsReports, StatsSpending, StatsTracker, Wealth |
| `StatsReports` | Stats, reports | Home, PeriodSheet, PlanBudgets, Records, Settings, StatsBalance, StatsCashFlow, StatsOutlook, StatsSpending, StatsTracker, Wealth |

## Plan: budgets, planned, goals, debts

| Id | Screen | Goes to |
|---|---|---|
| `PlanBudgets` | Plan, budgets | BudgetEditor, BudgetSpentSheet, Home, PlanDebts, PlanGoals, PlanPlanned, Records, Settings, StatsCashFlow, Wealth |
| `BudgetEditor` | New budget | CategorySheet, PlanBudgets |
| `BudgetSpentSheet` | Budget breakdown | Home, PlanBudgets, RecordDetail, Records, Settings, StatsCashFlow, Wealth |
| `PlanPlanned` | Plan, planned payments | Home, PlanBudgets, PlanDebts, PlanGoals, PlannedEditor, Records, Settings, StatsCashFlow, Wealth |
| `PlannedEditor` | New planned payment | PlanPlanned |
| `PlannedTransferError` | Planned transfer, currency error | PlanPlanned |
| `PlanGoals` | Plan, goals | GoalDetail, GoalEditor, Home, PlanBudgets, PlanDebts, PlanPlanned, Records, Settings, StatsCashFlow, Wealth |
| `GoalDetail` | Goal detail | GoalEditor, PlanGoals |
| `GoalEditor` | New goal | PlanGoals |
| `PlanDebts` | Plan, debts | DebtEditor, Home, PlanBudgets, PlanGoals, PlanPlanned, Records, RepaymentSheet, Settings, StatsCashFlow, Wealth |
| `DebtEditor` | Edit debt | DeleteDebtDialog, PlanDebts |
| `DeleteDebtDialog` | Delete debt | DebtEditor, Home, PlanBudgets, PlanDebts, PlanGoals, PlanPlanned, Records, Settings, StatsCashFlow, Wealth |
| `RepaymentSheet` | Add repayment | Home, PlanBudgets, PlanDebts, Records, Settings, StatsCashFlow, Wealth |

## Wealth and holdings

| Id | Screen | Goes to |
|---|---|---|
| `Wealth` | Wealth | AssetDetail, BuyAsset, Home, OtherCurrencies, PlanBudgets, Records, Settings, StatsCashFlow, UpdatePrices, WealthInflation |
| `WealthInflation` | After inflation | Wealth |
| `OtherCurrencies` | Other currencies | Currencies, Wealth |
| `AssetDetail` | Holding detail | BuyAsset, LinkLotSheet, SellAsset, UpdatePrices, Wealth |
| `BuyAsset` | Buy | AssetDetail |
| `SellAsset` | Sell | AssetDetail |
| `AddHolding` | Add holding | Wealth |
| `LinkLotSheet` | Link records to lot | AssetDetail |
| `UpdatePrices` | Update prices | Wealth |

## More and settings

| Id | Screen | Goes to |
|---|---|---|
| `More` | More | About, Backup, ExportData, Home, ImportData, Inbox, Settings, Trash, Zakat |
| `Settings` | Settings | BatteryGuide, Categories, Currencies, DataSources, More, Notifications, QuickEntry, Security, SmsGuide, Templates |
| `Currencies` | Currencies and rates | Settings |
| `Categories` | Categories and labels | Settings |
| `Templates` | Templates | Settings |
| `Notifications` | Notifications | BatteryGuide, Settings |
| `Security` | Security | Settings |
| `Backup` | Backup | More |
| `BackupPassphrase` | Backup passphrase | Backup |
| `DataSources` | Data sources | Settings |
| `QuickEntry` | Quick entry | Settings |
| `About` | About and logs | More |
| `Zakat` | Zakat calculator | More |
| `ImportData` | Import | More |
| `ExportData` | Export | More |
| `BatteryGuide` | Keep Mizan running | Settings |
| `SmsGuide` | Allow SMS reading | Settings |
