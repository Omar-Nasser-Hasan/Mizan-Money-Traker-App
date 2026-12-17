# Changelog

## Version 0.0.6

- Version bumped to 0.0.6 (versionCode 6).

## Fix known income counting (Unallocated)

- 0.0.5 counted every income ever received into an excluded account as known money, including records from before the tracker that never moved Bank, which showed about EGP 164,000 in Unallocated. Only live income whose stored tracker effect added its whole amount to Cash/Bank in the entry's own currency now counts.

## Version 0.0.5

- Version bumped to 0.0.5 (versionCode 5).

## Fix Unallocated after full-amount income

- Income now moves Bank/Cash by its full amount, so a share that landed in an account excluded from reconciliation (for example Investments) showed up as Unallocated. Those income shares are now counted as known money, so a USD split income with an excluded share leaves Unallocated unchanged, and including the account later does not count it twice.

## Version 0.0.4

- Version bumped to 0.0.4 (versionCode 4).

## Track split income by its full amount

- Income, including split income, moves Cash/Bank by its full amount by the receipt method. A USD $263 income split three ways now adds $263 to Bank USD, not only the lines in included accounts.
- A one-time correction on first start completes live income records saved with the partial effect since 0.0.3.

## Version 0.0.3

- Version bumped to 0.0.3 (versionCode 3).

## Fix card rate drift and follow-ups

- Unallocated values credit-card balances at the EGP stored on the card's records, not today's rate, so a USD card no longer moves Unallocated when only the USD rate changes.
- Pay card must be in one currency only when the target is a credit card; other transfers keep their target-currency choice.
- The double-tap Save test finds the Save button by its click action.

## Owner fixes (c): Cash and Bank per currency (Room v19)

- **Stats tracker** shows Cash and Bank as one line per currency (for example Cash: EGP 2,000 and USD 10), each in its own currency and never added across currencies. Under each, an EGP total at today's rates appears when a foreign currency is held, with the rate age; a currency with no rate is left out and shows "No rate". Card owed stays EGP; a card purchase in another currency adds to it in EGP at the rate stored on the record. Unallocated is one EGP figure, each currency compared on its own and converted once at today's rate.
- **Move** (Withdraw/Deposit) and **Pay card** work per currency; Pay card is in the currency the money leaves in and is refused when the card holds no balance in it. The Edit sheet edits one currency's Cash and Bank at a time, plus Card owed in EGP.
- **Room 18 → 19.** `payment_source_balances` is one row per currency (PK `currency`) and `tracker_effects` one row per record and currency (PK `txnId, currency`). The migration turns the one balance row and every stored effect into EGP rows; no amount changes. `app/schemas/19.json` exported. Backups from v13, v17 and v18 restore into v19.
- Tests: domain (per-currency rules, per-currency Unallocated, invariants including rate moves and missing rates), migration step 18→19 and the 13→19 chain, v13/v17/v18 backup restore, repository tests on a real database (dollar cash, dollar card purchase, Move, snapshot with a moved rate and a currency with no rate).

## Owner fixes (b): tracker jump

- **Cause.** The tracker moved Cash or Bank by the whole amount of a record, while Unallocated only counts accounts included in the check (the Investment account is left out by default). A split income with a line into the Investment account, an Investment record, a buy or sale made from it, an expense paid from it, and a debt settled into an excluded account therefore raised or lowered Cash by money the included accounts never saw, and the difference appeared as Unallocated (for example 14,000 income split 4,000 / 10,000: Cash +14,000, Unallocated 10,000).
- **Fix.** A record moves Cash, Bank and Card owed only by the part that lands in accounts that are included (and not archived) when it is saved. The stored effect is unchanged, so delete, Undo, restore and an unchanged edit still reverse exactly what was applied. SPEC §4.7 is updated.
- Stats shows the Cash/Bank/Card card only after the account balances and accounts have loaded, so Unallocated never flashes the whole of Cash + Bank.
- Entry Save, Save and add another, and the debt Save ignore a second tap while the first is saving (two taps in one frame used to post two records and move Cash twice).
- A line under Unallocated explains what it means.
- Tests: `TrackerInvariantTest` (the tracker and the included ledger move equally, 11 scenarios), `TrackerRulesTest`, repository tests on a real Room database, and a double-tap Save test.

## Owner fixes (a): unlock prompt on open

- **The system unlock prompt appears by itself** when the app opens, or comes back after the lock timeout, with the lock on. No tap is needed; fingerprint, face or the device PIN/password all work (`BIOMETRIC_STRONG or DEVICE_CREDENTIAL`).
- **Cancel leaves the app locked.** The locked screen shows its Unlock and Device PIN buttons and the prompt is not shown again until the app is left and re-entered, so there is no prompt loop. App content stays out of the screen behind a cancelled or failed prompt.
- The device PIN screen pausing the app does not count as leaving it. A prompt the system withdraws when the app goes to the background is asked again on return.
- Tests: `LockGateTest` (prompt wanted on start and timed-out return, cancel, no loop after the PIN screen, system withdrawal).

## Redesign phase 0: theme and shared components

- **One theme** in `ui/v2/theme/` (colours, spacing, shapes, Manrope type, `MizanTheme`) built from the `docs/redesign` handoff, wired to the existing Appearance setting (System, Light, Dark, True black; Dark by default). True black changes surfaces only. The old `MzTokens`, `MzTypography`, `MzShapes` and `MizanTheme` are gone and about 70 files use the new token names.
- **Shared components** to `docs/redesign/COMPONENTS.md`: AmountText, buttons, cards and rows, chips, segmented control, tabs, fields, amount input, keypad, toggle, top, back and close bars, bottom navigation with filled active icon, add button, form action bar, bottom sheet, confirm dialog, undo snackbar, empty state, skeleton, account card, month beam, notes and badges, progress bar, chart styling. Manrope fonts replaced with the handoff files.
- **Amount format** is now "EGP − 280.00": small code, sign, number with dimmed decimals; transfer and investment have no sign, investment shows an INVESTED tag; hidden is "EGP ••••". The AmountText colour fix: the whole-number part now takes the kind colour.
- Chart readouts and legends restyled (area fill 10%, dashed comparison lines, thinner donut).
- **Debug-only component gallery** (`DesignGalleryActivity`) with theme, Hide amounts and 1.3x switches, plus screenshot and component tests (3 themes x Hide amounts x font scale). Screenshots are in `docs/UI/shots/redesign-p0/`.
- `docs/**` is excluded from Spotless.

## Area 2 fixes (c): backup, restore, import and export

- **Wallet re-import skips what is already in** (finding 6). A row is keyed by what it says (date, account, kind, category, amount, currency, note, destination) plus how many identical rows came before it, instead of a hash of the whole file, so importing a longer export again adds only the new rows. The preview says "N already imported; they will be skipped", and Import is off when nothing is new. Rows imported by earlier versions are recognised by their old key too.
- **CSV cannot run a formula** (finding 7). Text cells that start with =, +, -, @, a tab or a carriage return get a leading apostrophe; amount and date columns stay raw, so a negative amount is still a number.
- **XLSX and PDF use each currency's real decimals** (finding 8): XLSX amounts are numeric cells (1.235 KWD, 500 JPY); the PDF wraps long lines, prints per-currency totals and "Page n of N". CSV keeps exact minor units.
- **Export files do not linger** (finding 8): files in the exports folder older than an hour are deleted at app start and before each export. Exports always hold the real amounts; with Hide amounts on, a dialog asks before exporting.
- **Restore is safe** (finding 9). The backup is decrypted once and checked before any app file is touched: a backup from a newer schema is refused with its own message, checksums and row counts must match, and the preferences must be readable. The database, receipts and preferences then switch as a unit: if any step fails, the previous database and receipts are put back and the preferences are restored, and the app restarts so Room opens the previous data. The safety copies kept during a restore are deleted at the next successful start.
- **Backup copes with a missing receipt**: a receipt file that cannot be read is skipped and the backup page says how many are not in it. Receipts are streamed through temporary files and the encrypted file, never all held in memory.
- Tests: row keys, CSV guard, XLSX decimals and text cells, PDF wrapping, totals and pages, export purge, backup crypto with streamed receipts (JVM); newer-schema refusal, rollback after the swap, safety-copy cleanup, missing receipt and byte-exact receipts (instrumented, real Room).

## Area 2 fixes (b): SMS inbox and widget

- **A bad date no longer kills the app** (finding 2). An HSBC date such as 31FEB26 or an unknown month, or a Banque Misr date such as 30/02/2026, makes the message unreadable (ignored) instead of throwing; Banque Misr dates are read strictly, so they are no longer clamped to the month's last day. The receiver also catches any failure while drafting.
- **SMS times are Cairo time** (finding 3). The IPN time and date-only messages were read as UTC; both are now Africa/Cairo (a date-only message is Cairo midnight).
- **The duplicate warning matches by day** (finding 3): a draft is a possible duplicate when a record has the same amount, currency and payee name on the draft's Cairo day (a message with a time: within two minutes), on any account, including hand-typed records. The unused `SmsParser.isPossibleDuplicate` is removed.
- **Multi-part SMS are joined** (finding 4) by sender and timestamp before reading. Reading bank-app notifications is switched off (the listener returns at once and its Settings toggle is gone) until the banking apps' package names are known.
- **Handled drafts forget the bank's text** (finding 5). Confirming, dismissing, rejecting and an automatic reversal dismissal blank `rawMessage`; drafts handled before this change are blanked once at startup (a plain UPDATE, no schema change).
- **The widget shows today's spend** (finding 10), labelled "Today", from expense records only on the Cairo day, masked by Hide amounts, refreshed after every ledger write (and every 30 minutes as a fallback).
- **The reminder receiver is no longer exported** (finding 16); the alarm and the boot broadcast still reach it.
- Tests: invalid dates, Cairo time and the duplicate window (JVM); blanking on confirm/reject/reversal and at startup, the day-level duplicate guard and the widget's spend query (instrumented, real Room); widget text.

## Area 2 fixes (a): assets, wealth and stats

- **A sale can no longer be backdated before its purchase** (finding 1). `AssetLotRules` replays a lot list and refuses a sale larger than the holding on its date; the repository checks it, inside the write, for a new trade, an edited lot, deleting a lot-linked record and restoring a deleted one, and answers with "This would leave a sale larger than the holding on its date. Change or remove the later sale first." The trade screen also checks the typed date. Same-day buys count before same-day sales.
- **A bad history no longer crashes a screen.** Wealth, Home, Stats, Goals and the asset detail read positions through `safePosition`; an asset whose history cannot be replayed is left out and named in a note on Wealth. If the Wealth figures fail altogether the screen shows "Wealth could not be calculated. Close this screen and open it again." instead of closing.
- **XIRR is faster** (finding 11): one `ln` per iteration, 20-digit precision, the loop stops on interval width, and it checks for cancellation each iteration. Results agree with the previous implementation to within 1 basis point (a frozen copy of the old one is a test).
- **Wealth cold start.** Dates are parsed once into a `WealthIndex` (sorted trades, prices and rates, prefix sums of entries) and every trend point is a binary search, instead of re-reading every record per date. All three stages stop at once when the ledger changes, and an equal ledger emission, or the startup price refresh, no longer restarts the chain.
- **A holding in a currency with no rate is never counted 1:1** (finding 12): no EGP value, left out of net worth, "No rate" badge. Zakat shows its total as incomplete when a bucket or holding has no rate.
- **CPI refresh backs off** (finding 13): a failed attempt is recorded and not retried for 24 hours.
- **Stats rounding** (finding 14): comparisons and averages round HALF_UP (they truncated); the weekday profile divides each weekday by how many times it occurred in the window.
- **One price rule** (finding 15): the newest price wins. `PriceResolver` and `GoldSpotFormula` (unused) are gone.
- Review fixes: the Other-currencies card shows the rate its value uses; Prices marks a quote stale after 24 hours (SPEC 8.2), not 2; Voice entry scores a recognised account and category at 100 and no longer reads "forgot" as "got" (income).
- Tests: lot rules (backdated sale, delete or edit of a relied-on lot, same-day order); XIRR equivalence, speed and cancellation; Wealth builders with a broken history, a no-rate holding, a pinned rate and entries by date; view model failure state, cancellation and no restart; refresh back-off; Prices stale; Zakat incomplete; HALF_UP golden values and weekday counts; Voice confidence and "forgot".

## Area 1 fixes (c): split income, gold coins and goals

- **A split can no longer silently post to one account** (finding 3). A remainder account that has no line of its own now receives what the lines leave. A split that cannot be applied (percentages over 100%, an invalid line) shows a message in Entry and disables Save; before, Entry swallowed the error and posted the whole income to one account.
- **Rounding leftovers go to a percentage line** (finding 8): the leftover is the percentage portion minus the percentage lines' rounded amounts, given to the largest percentage line. Fixed lines never change.
- **A split income converts once** (finding 15): the whole income is converted to EGP once and the base remainder goes to the largest line, so the entries add up to the converted total (3 + 3 + 4 at 48.755 is 488, not 487).
- **Gold coins are priced per coin everywhere** (finding 4): one shared `AssetEntity.priceKey()` replaces ten copies, so Goals and the Stats net-worth trend no longer value a coin at the per-gram price.
- **Goal allocations ignore deleted and reached goals** (finding 17), so their share of an account or asset is free again.
- **Outlook no longer counts money owed to you as expected income** (finding 12) unless "Include typical income (assumption)" is on; money you owe still counts as an outflow.
- Tests: split rounding (fixed line kept, leftover to the largest percentage line, remainder account outside the lines, over 100% refused), converted-once split entries, coin goal value, allocations of deleted/reached goals, and Outlook with and without the assumption.

## Area 1 fixes (b): planned payments and edit history

- **Editing no longer leaves a second copy** (finding 1). The original of an edit is edit history: it is not listed in Trash and cannot be restored on its own (`RestoreRefusedException`). After saving an edit, Entry shows "Record updated" with Undo, which removes the replacement and brings the original back with its tracker effect, debt principal and planned-payment link as they were. Originals that earlier edits left in Trash are hidden by the v18 migration, not deleted.
- **Mark paid from a notification moves the tracker** (finding 2). `markPlannedPaid` now goes through the same posting path as Entry's Mark paid, so the Cash/Bank/Card tracker, the card-payment mark and the stored effect are all written; before it wrote the record directly and skipped them.
- **A paid record keeps its planned link** (finding 9). Records store the planned payment and the due date they paid. Editing a paid record keeps the occurrence paid, now by the replacement; Entry's Mark paid used to drop the link.
- **Deleting a paid record reopens its occurrence** (finding 10); Undo (or restoring from Trash) marks it paid again. Records paid before the due date was stored learn it when deleted.
- **A planned transfer is in one currency** (finding 11). Plan's form blocks a destination in another currency with a message, the repository refuses it, and a posted planned transfer credits the destination with the same amount in the same currency instead of an unconverted amount in the destination's.
- **Restoring a repayment cannot over-repay a debt** (finding 18): the restore is refused with a message (Trash, Records, Record detail) when other repayments have used up what is owed.
- Tests (instrumented, real Room): Mark paid for an expense, income and card payment, twice; refused cross-currency transfers; Entry's Mark paid keeps the link; edit keeps paid and relinks; delete reopens and restore re-pays (also for records paid before v18); an edited original is not in Trash and cannot be restored; Undo of an edit for a plain record, a paid record and a debt origin; over-repayment restore.

## Area 1 fixes (a): budgets, periods and rates

- **Previous period follows the period kind** (finding 5). `StatPeriods.previous(period, shape)` takes a `PeriodShape`: a month-to-date compares with the first days of last month (clamped to its length), a year-to-date with the first days of last year, a week with the first days of the week before, a day with the day before, and a custom or All range with the same number of days just before it. Before, any range starting on the 1st was treated as a month, so a year-to-date or a week starting on the 1st compared with a month.
- **A new rollover budget starts with its plain limit** (finding 6, Room v18). Budgets keep a `createdAt`; a rollover carries only from a full period that began on or after it. Existing budgets get the start of the period of their earliest matching expense, or today when they have none. Editing a budget keeps its `createdAt`.
- **Budget alerts use the effective limit** (finding 7), the same limit and rollover the budget card shows, and the notification names that limit.
- **Weekly budgets follow the week-start setting** (finding 14), in the cards, the Entry budget line and alerts. Months are calendar months.
- **The forecast multiplies before dividing** (finding 16): spent × remaining days ÷ elapsed days, rounded HALF_UP once.
- **A balance with no rate is never counted 1:1** (finding 13). A non-EGP bucket whose currency has never had a rate has no EGP value and is left out of every EGP total (Home, Wealth, Stats, Goals, Zakat), shown with a "No rate" badge; its own-currency balance still shows. An opening rate uses the latest rate on or before the opening date, else the earliest known rate, else none.
- **A goal linked to an account or asset with no rate or price no longer crashes** (finding 19). The value counts as 0 and the goal is flagged incomplete.
- Room v18 (Migration 17→18, schema `18.json`): `budgets.createdAt`, `transactions.replacedById` and `transactions.plannedDueDate` (used by the next fixes) with their backfills; nothing is deleted. The old exported-schema, backup-restore (v13 and v17 archives) and chain tests cover it.
- Tests: previous-period shapes, forecast, week start, carry window and effective limit (domain); new budget without a fake carry, carry after a full period, week start, no-rate balances and goals (app); 17→18 backfills, the 13→18 chain and restoring v13 and v17 backups (instrumented).

## Version 0.0.2

- Bumped `versionCode` to 2 and `versionName` to 0.0.2 so the signed release can install as an upgrade; the previous release artifact was versionCode 1. No app code changed.

## Phase 1 review fixes

Reviewed the 36 commits from 9d62811 to c1ce4bf (migrations 13→17, backup and restore, the tracker rules, imports, thread use, dates, privacy and permissions). The review was targeted at the money, data-safety and privacy paths, not a line-by-line read of every screen.

- **Priced holdings round once.** A holding's value is quantity × price × (100 − resale deduction %) ÷ 100, rounded HALF_UP once. It used to round the gross and the deduction separately, which could be a minor unit off (0.5 g at EGP 0.05 less 10% is 2 piastres, not 3). Only displayed values and net worth change; no stored amount, trade total or cost basis does, because trades use their own rounding of quantity × price.
- **Goal shares round HALF_UP.** A goal's share of a linked account or holding (`allocation %` of its value, of its flow, of its gain) used integer division, which truncates; it now uses `MoneyMath.percentOf`.
- The two account bucket tests needed more than a scroll: Home lists accounts in a horizontal row, and Wealth had not loaded its list when the test scrolled. They now wait for their list, then scroll the right one. The full instrumented suite passes: 186 tests, 0 failures, 2 opt-in performance tests skipped.
- Tests: `valuation rounds once at the end…` (fails on the old code) and `a percentage share rounds half up instead of truncating`.

## Cleanup: crash log, strings, docs, SPEC

- **Crash log.** An uncaught exception is written to the local crash log on the failing thread, then handed to Android's handler. The log is private to the app (`filesDir/logs`), capped at 64 KiB (the oldest whole entries are dropped), never networked, kept out of backups and exports, and holds only the time, exception class names and stack frames. About's "Export log" is the only way out. Tests cover the cap, rotation on entry boundaries and what an entry may contain.
- **Removed unused code.** `NetWorthMath.percentChange` and its test (the 30-day net-worth change it fed is not shown anywhere); the unused domain types `IncomeSource`, `SplitTemplate`, `CategoryKind`, `CurrencyDefinition`, `BudgetScope`, `PlannedKind`, `DebtDirection`, `CreditUtilization`, `PageRequest`, `Page` and `LedgerRepository`; the DAO queries `archiveBudget` and `countActive`; `StatsSnapshot.balanceSeries`; and a dead "Goals arrive in P10" branch in Plan. `LedgerPorts.kt` is now `RecordQuery.kt`.
- **Every user-visible string is an English resource.** Entry messages, Wealth, Stats and chart labels, route titles, notifications and channels, and the home-screen widget moved to `strings.xml`. Display labels that double as logic keys keep their key and show a resource. Raw exception messages no longer reach the screen: each failing action shows its own string, import problems are structured (`ImportIssue`, a fault code plus row and column or id) and voice save problems use `VoiceSaveFault`.
- Home's upcoming list now sorts by due date; before, it sorted by the "Due ..." text, which put every debt after every payment.
- A budget alert notification shows amounts in EGP, not "EGP minor".
- **Delete debt** in the debt form is an outlined, red button set 16 dp below Save and Cancel, at least 52 dp high, and disabled once a delete has started. The question and Undo are unchanged.
- **Test isolation.** `home_shows_both_account_bucket_codes`, `wealth_lists_each_account_currency_bucket` and `populated_goals_screen_shows_live_goal` failed in the full suite only: the shared test database keeps every earlier test's accounts and goals, and a lazy list composes only the first rows, so the new row never existed on screen. The tests now scroll to their row. The app is fine: the lists scroll, so a real account is always reachable. `P15JourneysInstrumentedTest` (the lock_gate flake) passed three runs in a row and was not reproduced; no cause was found.
- **Docs.** SPEC gained 4.7 (tracker and stored effects, transfers and split income, Paid with, investment links, debt records and delete, CPI scope, amount reading, "Amount not read") and 6.3a (the fixed action bar), each marked (added 2026-12, Phase 1). ASSUMPTIONS gained a Step 5 section; the entry about a process-wide inflation cache was removed because it was removed from the code. README was rewritten, the UI audit regenerated and GAPS closed or given reasons and targets.

## Repayments without a debt

- The repayment totals no longer crash the Debts, Plan, Stats and Zakat screens when a repayment has no debt. **Delete debt, keep records** leaves exactly such a repayment as a plain record; the totals now skip it, the record stays in the ledger once and the account balance is unchanged.
- Tests: totals ignore a kept repayment, the record and balance stay as they were, and Debts, Wealth and Home open with one.

## Stats period, records list and Wealth cleanup

- Stats refreshes its Cairo calendar date every minute, so the current month moves on at midnight on the last day. The Month period is the whole calendar month; summaries stay elapsed to today and the charts keep the days still to come empty.
- **This month** in the period selector stores a rolling Month period instead of a fixed custom range.
- Records: the day header scrolls with its records (the separate pinned header is gone). Paging loads 80 rows first and then 40 at a time, keeps 400 rows, and the list marks day headers and records as separate content types so rows are reused.
- Savings and investment rate tiles show percentages on the axis and for the selected point, with dates.
- Home's last-30-days chart plots cash balances only, rebuilt from per-account ledger deltas, excluding accounts left out of totals.
- Removed the always-empty net-worth trend fields from the Wealth snapshot; the trend comes from the view model.
- Tests: the period sheet keeps `This month` as a rolling Month, a day header leaves the screen with its records, the Month period rolls over at midnight and in leap February, and a long form ends above the fixed bar at 1.3x font.

## Wealth calculations moved into a view model

- Wealth's snapshot, holdings performance, 30-day trend and after-inflation view are calculated by `V2WealthViewModel` on `Dispatchers.Default`, in stages: the snapshot and holdings first, then the trend, then the inflation view. A newer ledger change cancels a calculation still running. The screen only draws the result.
- The comparison of the whole ledger against a global inflation cache key, and the holdings calculation, no longer run during composition. The global `cachedInflationSnapshot` is gone.
- The CPI refresh (`refreshIfStale`, still at most once per 30 days) and the inflation repository are owned by the view model and started when Wealth is first opened, not from the composable.
- Tests: the calculations run on the injected dispatcher thread, the screen contains no ledger calculation, and an opt-in emulator timing test (`-e wealthPerf true`). On the emulator with 20,000 records the time to content is unchanged (about 0.5 to 1.0 s) and warm opens have shorter main-thread stalls (about 100 to 130 ms against 150 to 220 ms); a cold first open is not faster.

## Charts: day-aligned comparison, scroll-friendly inspection, cheaper labels

- Cash flow, previous period and same period last year are aligned by day (SPEC 7.3): day k of the earlier period sits at day k of the current one. A shorter earlier month holds its last cumulative value for the days it lacks and a longer one is cut, instead of being stretched across the chart. The current line stops at today.
- Inspecting a chart point works the same on every chart: tap, long-press then drag, or drag sideways. A drag that starts vertical scrolls the page, so a chart no longer traps the finger.
- The bar chart no longer applies its modifier twice, and its unused options (hide amounts, axis and point labels) are gone because nothing called them. Price history, savings and investment rate tiles, Home cash and account trends now show the date of the selected point; price history no longer forces its axis to zero.
- Date labels are built only when a chart reads them (three axis ticks and the selected point), not for every day of a long range.
- Tests: day alignment (domain), the aligned Cash flow series for a short and a long month, label count on a 9,800-day series, vertical swipe scroll, sideways drag and long-press inspection.

## Hide amounts everywhere, real currency decimals, exchange-rate age

- Entry split lines, the split sheet (fixed amounts are shown in major units and masked), the Transfer market suggestion and the budget line no longer print raw minor units; they follow Hide amounts. Debt settlement and account chips and the repaid / remaining line do the same, and lot chips in record and asset detail use the same formatter.
- Amounts use the decimals of their currency from the currencies table (new `LocalCurrencyDecimals`); the old KWD / JPY list is only a fallback. Account credit limits and goals use the currency's decimals instead of 2.
- Wealth, Other currencies: each row shows the date, source and age of its exchange rate, with a stale mark after 48 hours (SPEC 8.1). The last known value is still used offline.
- Tests: Hide amounts on Transfer suggestion, budget line, debt settlement chips and Wealth rate rows; decimals formatting and the 48 hour threshold.

## Save stays in view, chips scroll, the category list opens fully

- Entry, planned payment, budget, goal, debt, account, holding trade and add-holding forms keep their Save action (and Save and add another, Delete, Discard where they exist) in a fixed bar at the bottom. It stays above the keyboard and system bars at the default size and at 1.3x font, so an expense is saved in three taps: amount, category, Save.
- Every row of chips (accounts, currencies, categories, payment methods, filters, periods) scrolls sideways, so each option can be reached with a finger or TalkBack.
- The category sheet opens fully expanded and its list follows the height of the sheet, so "All categories" and every row are reachable without dragging the handle.
- The Reports page is a plain scrolling column, so every card and its share action exist at once.
- The planned-payment note "Planned payments never post automatically" sits next to Save.
- Tests: Entry, goal and planned-payment forms show their Save action without scrolling at 1.3x font; the last of twelve account chips can be scrolled to; the category sheet opens expanded. Fourteen existing instrumented tests only changed how they find Save (it is no longer inside the scrolling list); their assertions are unchanged.
## Restore debt Remind button

- The "Remind" button on active debt cards (next to "Add repayment", both lists) was removed by mistake in "Fix debt save, delete and restore". It is back exactly as before: it schedules the same debt reminder through the existing reminder worker, and closed debts show neither button. Due-date debt reminders were never affected.

## Fix stale instrumented tests

- Test-only: eleven instrumented tests asserted old behaviour and now check the current one: Mizan import across two accounts; Wallet import classifying by amount sign, not category name; the online-recognition and Browse all categories labels; the category picker sheet (dragged up, "› Others"); a recurring payment listed once per due date; the Wealth net worth hero beside the trend value; Cash Flow opening on its cumulative view; and debts, goals and planned payments isolated per test.
- `ledger_planning_wealth_voice_inbox_and_encrypted_restore_round_trip` passes again now that editing a holding keeps its lots; it also expects the 24K, 1.5% deduction valuation and a chosen voice category.

## Test debt status updates

- Tests now prove a debt's status after saving it, after editing a repayment or the loan, and after a refused duplicate: fully repaid closes it, a larger principal or a smaller repayment reopens it, and a principal below the repayments is refused. No behaviour change.

## Count every table in backups

- Backups now count the rows of goals, goal links and contributions, holdings, lots and price snapshots, so a restore checks them too; before, those six tables were restored without a count check. Backups made earlier have no such counts and still restore; only the tables they list are checked.
- A test compares the counted tables with the database's own table list, so a new table left out of the backup counts fails the build.

## Block duplicating linked records

- Duplicate on a loan, borrowing, repayment or a buy or sale posted from a holding now shows a message and creates nothing; a copy used to carry the debt or lot link and change the balances twice. Plain records duplicate as before, and the repository refuses linked records too.

## Block editing asset-linked records in Entry

- A record that belongs to a holding lot (a gold or stock buy or sale) can no longer be edited in Entry, where it used to turn into something else. Edit on its detail screen shows a message instead, Entry shows the message with a Back button if it is opened another way (such as Edit in the Records list), and the repository refuses to replace it. Edit the lot from the holding.

## Keep debt link when editing a debt record

- Editing a loan, borrowing or repayment in Entry used to turn it into a plain transfer and cut it from its debt. Its type, debt and currency are now locked, with a note to change them from the debt screen; amount, date, note, account and payment method still edit, and the debt balance, status and Cash/Bank tracker follow the edit.
- The repository refuses any edit that changes a debt record's kind or currency, takes a repayment above the principal, or lowers the principal below what was repaid.

## Keep asset lots when editing a holding

- **Warning:** earlier versions deleted every lot (buy and sell) of a holding when you edited its name, identifier, currency or resale deduction, because the save replaced the holding row and the lots went with it. Lots lost that way are not recoverable except from a backup made before the edit.
- Saving a holding or an account now updates the row in place, so lots and currency buckets are kept.

## Card payment and moving money

- Pay card takes money from one Cash or Bank account and posts it as a transfer to that card: the account and the card balance change, and the tracker lowers Cash or Bank and Card owed. It is never an expense.
- Stats can move money between Cash and Bank (withdraw or deposit) without creating a record, and never more than the side it leaves holds.
- Unallocated is the balances of reconciled accounts minus Cash + Bank − Card owed.
- The account form chooses whether an account is included in Cash/Bank/Card reconciliation.

## Debt save, delete and restore

- Saving a debt again no longer adds the principal a second time: the old posting's tracker effect is taken back before the new one applies, and the payment method is saved on the record. Saving with no changes moves nothing.
- Lending, borrowing and repayments ask for Cash or Bank.
- A debt can be deleted with its records (to Trash, returning what they took) or on its own (records stay, unlinked), with Undo. The form closes at once and a deleted debt cannot be saved again.
- Restoring one record of a deleted debt from Trash restores the debt and every record deleted with it. Deleting or restoring a repayment reopens or closes the debt.
- A deleted or closed debt no longer appears under upcoming on Home.
- Editing a record or opening a planned payment keeps its currency instead of the account's default.
- Debt, budget and planned-payment forms use the currency's real decimals and cannot save until they are loaded.
- Removed the Remind button from debt cards. Due-date debt reminders are unchanged.
- The debt form's currency choices scroll instead of clipping, and its settlement accounts include ones excluded from totals.

## Stored tracker effects and Room v17

- Each record now stores what it changed in Cash, Bank and Card owed, and delete, Undo, Trash restore and edit reverse exactly that. Records made before this upgrade are untracked and reverse nothing.
- Transfers move Cash/Bank/Card by the two account types; split income follows its receipt method; investment records, asset buys and sales, and duplicated records are tracked too. Buy and Sell gained a Cash/Bank/Card selector.
- Money moved from a Cash or Bank account into a card account is marked as a card payment.
- New accounts are flagged for Cash/Bank/Card reconciliation by type, like the accounts opted in by the upgrade.
- A bank message whose amount was not read is stored with no amount instead of 0.
- Room 13→17: reconciliation flag on accounts, card-payment flag on records, debt payment method, the tracker-effect table, and nullable Inbox amounts.
- Backups include the tracker figures, tracker effects and Inbox drafts, and a restore is refused when the row counts do not match.

## Amount parsing: one strict reader everywhere

- Voice, SMS, both imports, onboarding, record filters, payment-source balances, goals, budgets, planned payments and debts now read amounts with the same rules as Entry: "," only groups thousands, and typed or imported numbers are never rounded or guessed.
- Voice splits records only on "،" or a comma followed by a space, so "1,000" stays one amount. A number that cannot be read stays in review as "Amount not read" and blocks Save all. "50 kwd" is no longer read as 50 thousand.
- A bank message whose amount cannot be read reaches the Inbox as "Amount not read", with no amount and no Confirm; Edit opens Entry with a blank amount.
- An import row with an unreadable amount is reported by row number and fault, with a count of rejected rows; nothing is imported until the file is fixed.
- Screens with a rejected amount show an inline message and disable Save. A rejected record filter is shown and not applied.
- Entry waits for the currency's decimals before reading or saving, switches to a template's currency, and asks for an amount received on a transfer that has none.
- Amount fields in voice review, goals, budgets, planned payments, debts, payment-source balances and record filters are masked while Hide amounts is on.

## Amount entry: strict parsing

- "," and "٬" are accepted as thousands separators only, with valid grouping: "1,000" is one thousand, while "1,5", "12,50" and "1,00,000" are errors.
- The Entry amount can be typed or pasted as a calculation, including Arabic-Indic digits and "٫", and the keypad has an "=" key. Only the final result is rounded (HALF_UP); a typed number with more decimals than the currency allows is an error instead of being rounded. The keypad's minus sign is now parsed.
- Invalid input shows an inline error that TalkBack announces, and disables Save. Transfer fee and amount received follow the same rules instead of silently becoming no fee or the market suggestion. The three amount fields are masked while Hide amounts is on.
- Editing a saved record has a Discard changes action with confirmation; discarding leaves the original untouched.
- The Save rule and the blank transfer fee and amount received defaults moved into the domain module, with tests; behaviour is unchanged.

## Wealth inflation view and chart options (build repair)

- Repaired the build: HEAD passed an inflation repository to a Wealth screen that did not accept it yet.
- Added a bottom-of-Wealth summary with inflation-adjusted gain/loss, cumulative real return, annualized real XIRR when defined, inflation-restated contributions/withdrawals, and a monthly real-gain line chart.
- Wired the view to the cached monthly CAPMAS Urban CPI history and the existing real-return domain calculator; no front-end CPI feed or new persistence schema was added.
- The chart compares each month-end portfolio valuation in the latest available CPI purchasing-power basis. It remains unavailable when CPI history, dated funding flows, or a complete current holding valuation is missing.
- The after-inflation return and trend cover only the cash of non-archived Investment accounts enabled for wealth totals, plus priced holdings. Cash and Bank accounts and outstanding debts are excluded, so wallet salary and spending do not count as contributions or distributions.
- Cached the calculated inflation snapshot across Wealth-screen visits; account/holding records, prices, FX, CPI, and valuation date form its invalidation inputs. The on-screen cache lookup is lock-free.
- Real-return chart points no longer run the costly XIRR solver independently for every month; only the selected current return calculates annualized XIRR.
- Suppressed real-return figures when manually classified Investment records have no linked valued holding, and displayed the unlinked amount instead of presenting the cash outflow as an apparent portfolio loss.
- Fixed linked owned buy lots being counted a second time as external contributions; their purchase basis is no longer added when a linked investment-account record already represents the cash outflow.
- Added a regression case for a linked lot bought from existing Investment-account cash, asserting only the original funding is treated as a contribution.
- Wealth now lists each non-EGP balance by account and currency, with current EGP value, saved-rate history chart, average/high/low rates, and change since the first saved rate. The Wealth allocation split separates EGP cash from other currencies.
- Replaced the misleading net-worth change with a combined current-holdings gain/loss: sums the cost basis and market value across holdings, then shows the total difference and weighted return percentage.
- Line, area and multi-line charts support tap and drag to inspect a point; bar charts support tap and long-press drag. Drag selections clear when the gesture ends or is cancelled.
- Selected values show a date instead of a point index (the full date on Wealth); compact axis labels still show the first, middle, and last dates.
- The selected vertical guide divides the chart into a normal region before the point and a subtly dimmed region after it, updated as the finger moves. This applies to area, line, multi-line, and bar charts.
- Added the read-only `observeWealthEntries` query for historical per-account cash. The database schema and version are unchanged.

## Link existing Investment records to holdings

- Added single-record and batch linking flows that target an existing buy lot inside a holding, distinguished by its units, date, and purchase amount.
- Multiple Investment records can link to the same lot without changing its quantity, cost basis, or cash balance.
- Lot deletion and Undo now preserve a lot while other linked Investment records still refer to it.
- A linked Investment record shows its lot on the record screen with an **Unlink** action: it asks first, removes only the link (the lot, the amount and the cash balance are unchanged) and offers Undo. A linked record still cannot be edited in Entry; the message now says to Unlink first.
- Lot chips on the record and holding screens follow Hide amounts, and the new link screens use string resources.

## Investment record classification and monthly CPI cache

- Added a manual Investment transaction type when the selected account is an Investment account. Existing expense records can be edited and saved as Investment; changing classification does not alter the entry amount or account balance, and the old record follows the existing soft-delete replacement/Undo path.
- Investment-classified records are excluded from expense reporting and are included in investment activity totals. No existing records are reclassified automatically.
- CPI history remains locally available immediately, is checked at a monthly cadence, and is only replaced when CAPMAS month/value observations actually change. Unchanged refreshes do not emit new CPI history or trigger inflation recalculation.
- Corrected a CAPMAS feed anomaly that supplies June 2020's 5.6% annual rate in the monthly series; the official month-on-month figure is 0.1%, avoiding a false compounded CPI jump.

## Wealth and asset management follow-up

- Shared line and area charts now use a zero baseline for nonnegative data and round the upper axis to readable increments (including 22k → 25k, 26k → 30k, and 191k → 200k).
- Added a labeled 30-day net-worth trend to Wealth and replaced Account Details' 30-day balance bars with a line chart.
- Stats category labels now resolve archived categories too, avoiding raw category IDs for archived records.
- Asset Details can archive a holding with an Undo action; recorded buy lots can be edited with the linked transaction amount and date kept in sync.

## Consistent hide-amounts privacy

- Required an explicit privacy state for donut and composition chart legends and masked legend amounts, percentage labels, and center figures across Home, Stats, and Wealth.
- Masked account currency breakdowns and balance-fix captions, financial change comparisons, holding quantities, lot prices, asset metrics, and budget/goal progress percentages when amounts are hidden.
- Kept labels, currencies, dates, and chart shapes visible while removing the displayed financial figures from both text and accessibility semantics.

## Independent payment methods and consistent Home budgets

- Expense entry keeps the selected allocation account when switching between Cash, Debit card, and Credit card. Every active account is available for each method, without requiring a card or bank account; confirmed records continue updating the corresponding independent source balance.
- Applied the same account/payment independence to voice review and stopped deriving voice account matches from payment-method aliases.
- Home budgets now use Plan's shared forecast, planned-payment, account-scope, and rollover calculation. Spent and Budget limit are labeled; spent has no minus sign and uses neutral, warning, or expense text for On pace, Trending over, or Over respectively.

## Shared chart presentation

- Applied a common chart layout across Home, Stats, Balance Trend, period comparisons, and Asset Details: readable EGP axis ticks, dashed value guides, date labels, smooth plots, and a visible comparison legend.
- Preserved chart-specific meaning and the Mizan palette; filled area remains for balance/value trends, while period comparisons remain multi-line and wealth allocation remains a donut.
- Upgraded Home's 30-day net-worth sparkline to the same labeled chart style and kept amount privacy masking on chart axes and values.

## Chart clarity and savings targets

- Home now leads with included cash, shows net worth as a secondary figure, labels its 30-day net-worth chart, and corrects coin-price key and included-account handling so its total follows Wealth valuation.
- Added EGP value ticks to Stats line and area charts, honoring hide-amounts; Cash Flow now opens on cumulative net cash flow and retains the Trend switch.
- Reports now identify the selected period and show the saved/invested and income amounts behind each rate. Existing holdings are clarified as portfolio value rather than purchases during the selected period.
- Added a user-editable investing-rate target in Settings, defaulting to 15%, with validation from 0% to 100%.
- Added SettingsStore coverage for the investing target value and range validation.

## Wallet CSV classification

- Wallet CSV imports now classify transactions from the export's explicit type and transfer fields. Category names no longer create a transfer destination, preventing same-account transfer errors for expenses categorized as Financial investments. Typed asset purchases belong in the Mizan workbook, which carries holding details.
- Added regression coverage for Investment-account expenses and transfers marked only by the transfer flag.

## Wallet workbook import fix

- Made the Mizan workbook XML reader tolerate Android's built-in parser, which does not support the Xerces DOCTYPE feature, while explicitly rejecting DOCTYPE declarations and disabling external entity resolution.
- Added tests for DOCTYPE rejection and workbook parsing on Android's platform XML parser.

## Asset editing and app identity

- Expanded holding edits to cover the creation-form fields: type, name, gold form/karat or ticker, quote currency, price mode, and resale deduction; edits retain the asset ID, creation date, saved lots, and transaction history.
- Added correction controls for already-owned buy lots without linked cash transactions. Lot edits update quantity, purchase cost, date, and the current quote without changing cash or ledger statistics.
- Made the asset chart use selected-range market history when available and fall back to selected-range trade prices when saved market history is sparse; asset key changes now refresh the series.
- Replaced the generic Android launcher icon and balance-scale welcome/onboarding/unlock marks with a custom champagne portal emblem on the Mizan charcoal palette.
- Added a Room-backed journey assertion that edits holding metadata while preserving its original creation time and trade row.

## Follow-up — Owned holdings and offline voice

- Added an owned-lot action to existing asset details, retaining both amount paid and historical unit cost while leaving cash and expense statistics unchanged.
- Voice sessions now continue across speech-recognizer segments until Stop, then review all recognized clauses together. Income drafts use the saved default split dynamically; an explicitly named destination overrides it, and cash/bank source is confirmed before saving.
- Made the expense category picker vertically scrollable so categories below the initially visible rows remain reachable.
- Added editable EGP cash, bank, and credit-card-owed balances to Stats. Confirmed records adjust the selected source, transfers between supported account types move the totals, and editing the figures never changes account balances.
- Kept the cash/bank/card source summary only on the Stats Balance tab and reconciled it to included non-card account totals. Cash and bank portions reduce the Unallocated amount; card debt stays separate, and unclassified account money is no longer implicitly presented as cash.
- Voice review now requires an account and category, plus Cash, Debit card, or Credit card for each expense before saving; missing fields open for review.
- Expense entry filters source accounts by Cash, Bank, or Credit Card. Wealth shows aggregated cash, bank, and card owed; card payoff opens a prefilled transfer, and asset buys can use a card account.
- Extended Room journey assertions to verify actual paid cost, historical unit price, owned-lot premium, and card balance changes through manual payment.

## P15 — Integration and local release

- Retired the legacy UI and interface flag; finalized navigation, design tokens and paired screen gallery.
- Corrected remaining-debt valuation across Home, Wealth and Stats, retained last-trade asset values offline, and required booking-date FX for voice confirmation.
- Moved heavy valuations off the UI thread, retained Room flows and shared Stats calculations across tab changes.
- Applied theme text colors, Manrope, accessible field/icon/switch semantics and adaptive control sizing; chips grow for wrapped text at 1.3x and holding source captions stack without running together.
- Added real-Room ledger/planning/backup/voice/Inbox journeys, real notification threshold coverage, a 165-layout theme/window matrix and a single-run 50k performance harness.
- Added a CI placeholder/money audit, a packaged curated startup profile and persistent local release signing; verified the signed APK installs and launches on the emulator. The single provisional performance run exceeds the emulator budget; phone acceptance and known gaps remain documented separately.

## P1 — Visual polish verification

- Refreshed the live design-gallery captures for dark, light, and OLED themes after checking chart spacing, legends, ring typography, empty/error states, skeleton visibility, list amount signs, and the net-worth amount hierarchy on the API 37 Pixel_7_Pro emulator.

## P10 — Goals

- Added goal progress from allocated account and asset values, monthly funding projections, allocation-cap validation, manual contributions, pause/reach states, edit flows, and undoable deletion.
- Added debt creation and editing with ledger-backed lending/borrowing, partial repayments that close at zero, due reminders, and debt timeline entries in Planned and Outlook.

## P11 — Wealth

- Added the Wealth overview with live cash and holding values, allocation, month change, stale price ages, and account totals.
- Added holding detail with saved price history, dealer/source age, average and realized/unrealized P/L, holdings weight, XIRR, lots, and Buy/Sell shortcuts.
- Added Buy/Sell entry with quantity, price, fee, cash account, date, dealer-value impact, and ledger-backed ASSET_BUY/ASSET_SELL posting.
- Added Add holding for gold, EGX shares, funds, and other investments, including form/karat and price-mode metadata with a Room migration.
- Added offline-safe price management with editable 21K gold, derived 24K/18K/pound prices, Daleelak refresh and attribution, stale labels, and manual prices for other holdings.

## M10 — SMS and notification Inbox

- Added opt-in SMS and notification-listener capture, a versioned persistent Inbox, sender-template parsing, and pending-draft confirmation/rejection controls.

## M12 — Import, export, zakat, and performance

- Added a header-driven, no-write Wallet CSV preview, XLSX and PDF record exports, and the exact-minor-unit Zakat calculator foundation.
- Added sample-backed Banque Misr and HSBC parsing, reversal linking, transfer classification for ATM and Thndr, and balance-aware duplicate identity.

## M9 — Quick entry

- Added the Glance quick-entry widget, icon shortcuts, and Quick Settings expense tile.
- Added an on-device-only speech-to-review path, a deterministic English/Egyptian-Arabic multi-record parser, and local payee/category learning after explicit confirmation.

## M8 — Goals, Outlook, Credit, and Savings

- Added persisted goals with account or asset allocation links and manual contributions.
- Added goal progress, monthly-needed, ETA, and reached-prompt rules.
- Added Outlook forecast/timeline plus Credit, savings, invest-rate, and net-worth-trend statistics.

## M7 — Investments

- Added pure asset valuation, average-cost, realized-P/L, gold-ratio, price-fallback and XIRR rules with unit coverage.
- Added Room asset, asset transaction and price snapshot tables with a 6-to-7 migration test.
- Added Wealth holding creation, manual price entry, buy/sell posting, and scheduled best-effort dealer gold refresh.

## Unreleased

- Fixed shell back handling to unwind nested screens one at a time, kept Plan sections on the Plan root with one contextual add action, removed the Stats quick-add overlay, and made long record-category chips horizontally accessible. Cash-flow Trend and Cumulative now render distinct series with smoothed lines; offline voice errors explain how to enable an available recognition path; Add holding can record an already-owned lot and current price without a second cash deduction. Clarified budget progress measures spending against limits, not cash held. Added navigation, chart-toggle and owned-holding regression coverage.
- Settings import now reads the Mizan Import sheet in `.xlsx` workbooks while keeping Wallet CSV support. Typed ASSET_BUY and debt events post through the real ledger and asset/debt tables; the preview flags unresolved source rows and stable event IDs prevent duplicate imports.
- P15 makes the current interface the only shell, removes the legacy screens and runtime flag, routes first-run restore through the current Backup screen, and removes the unfinished destination browser. Domain models and data entities remain intact.
- P14 adds a Mizan-styled voice review sheet that parses Arabic/English with the existing recognizer and parser and persists reviewed batches atomically; Inbox now shows source, amount, merchant, suggestions and duplicate/reversal states with confirm-to-Entry, edit and dismiss actions; reversal confirmation posts an ADJUSTMENT, never income/expense. Added a privacy-aware Glance widget balance, Home/Entry mic routes, SMS permission rationale, and fake-ledger plus Room inbox confirmation tests.
- P9 adds the shared Plan tabs, calculator-backed budget periods and status cards, budget scope/rollover/alerts with archive Undo, planned-payment recurrence and reminder actions, and confirm-before-post Mark paid with the resulting transaction linked atomically to its occurrence. Added budget calculation golden coverage, Room-backed planning round-trip/reminder tests, and a Compose capture test. Emulator capture transfer failed; the phone capture step is in `docs/PHONE_CHECKLIST.md`.
- P8 wires Outlook's scheduled-payment timeline and forecast waterfall plus Reports' cash-flow table, expandable category book, savings/invest rate history, debt-to-income benchmark and conditional credit utilization card. Golden-data instrumentation covers forecast income gating, elapsed-day averages, report metrics, category drill-down and card image capture; screenshots are in `docs/ui/shots/p8/`.
- P7 adds the shared Stats shell and live Cash flow, Spending, and Balance pages backed by the stats calculators. Golden-data instrumentation covers displayed totals, account/period recalculation, and bitmap capture. API 37 screenshots are in `docs/ui/shots/p7/`; the 50k/500 ms gate remains a phone check in `docs/PHONE_CHECKLIST.md`.
- P6 adds live account and credit-card detail, multi-currency New/Edit account forms, opening-balance buckets, Fix balance via ADJUSTMENT, soft archive with Undo, and a prefilled Pay card transfer. Account and card screens have Room-backed instrumented coverage and real API 37 captures in `docs/UI/shots/p6/`.
- P5 pins the visible Cairo date header above the Records list, keeps 64dp rows with stable paging keys, and parses split allocations before row composition. Day and Week period selections enable Apply for valid anchor dates, with a unit test for both kinds.
- Captured one provisional emulator Records fling: 359/366 frames were janky (p50 97 ms). Physical-phone verification remains open; see `docs/ui/BASELINE.md` and `docs/BLOCKERS.md`.
- P5 Records now pages one transaction per row (split income appears once, transfers expose both legs), with SQL-backed filters/counts, Cairo-day grouping, live search, period selection, detail navigation, swipe edit/delete, and empty/loading/error states. Room filter integration tests pass; the 5,000-row emulator scroll still misses 60 Hz and remains an open performance gate.
- P5 renders Cairo-day headers through Paging separators, removing per-page grouping work from Compose. The current emulator trace is inconclusive because the Home control is similarly janky; the 60 Hz gate remains open.
- P5 retested at lower emulator resolution; the trace stayed near 85 ms p50, so the emulator run remains inconclusive rather than a performance pass.
- Fixed the release baseline profile's invalid class-rule flags so AGP can expand the profile during release assembly; a minified release scroll trace still misses the 60 Hz target.
- Fixed the release baseline profile's invalid class-rule flags so AGP can expand the profile during release assembly.
- Re-captured and visually verified the P1 donut, composition bar, budget ring, and Empty/Loading/Error gallery states on the API 37 emulator in dark, light, and OLED modes.
- Made chart-card grid and axis labels opt-in; only the line, area, and bar gallery charts enable them. Refreshed the 40.00/60.00 composition samples and P1 theme captures after visual review.
- P1 visual pass: the spending donut now fits the card inner width minus 24dp (capped at 200dp), keeps a 56% inner diameter and full-strength slice colors, and formats legend amounts without floating point. Re-captured dark, light, OLED, and state-gallery screens on the API 37 emulator.
- Refined P1 chart primitives: spending donuts use full-strength account colors and a compact legend; composition bars show separated segments and legends; grid/axis decoration is limited to line, area, and bar charts; progress rings now have a legible two-line center.
- Reworked the design-gallery States section into separate Empty, Loading skeleton, and Error cards, fixed empty-state title contrast, and added currency-optional list amounts with a grouped net-worth hero amount.
- Refined the debug design gallery: static Manrope weights, fixed-size rounded controls, fitted Money amounts,
  titled/gridlined chart cards, and a square, centered spending donut; removed the gallery FAB overlay so chart labels stay unobstructed; added fresh dark/light/OLED emulator captures.
- Added instrumented V2 expense-entry coverage for the three-action flow, persisted negative/base
  amount, allowed-overdraft warning, duplicate warning, and edit-through-Trash round trip.
- Added the V2 record-entry flow for expense, income, and transfer with the calculator, account/currency/category controls, date and More details, templates, saved income splits, transfer exchange/fee handling, duplicate confirmation, and Save & add another.
- Added V2 category selection, receipt thumbnails, Inbox draft review, record detail and reconciled edit confirmation. Editing retains booking rates and replaces the old transaction through the soft-delete/Trash path.
- Added real API 37 emulator captures for the V2 Expense, Income, and Transfer entry states under `docs/UI/shots/p4/`.
- Fixed V2 Entry Scaffold insets so the Income, Expense, and Transfer tabs remain visible below the top bar, and use the existing full onboarding flow on clean installs.
- Voice review can now save proposed records into the pending Inbox for explicit V2 Entry review; it does not post them automatically.
- Added the V2 Home screen: live ledger-backed net worth, account carousel, cash-flow card, budget status, upcoming plan/debt items, recent records, conditional Inbox/gold banners, amount masking, and worker-backed pull-to-refresh.
- Added the opt-in V2 shell runtime flag, DataStore-backed global period/account/currency state, typed route registry for every designed and backend screen, first-run gate, and V2 shortcut/deep-link routing. The legacy interface remains the default.
- Started the V2 Obsidian & Champagne component layer with bundled Manrope and Material Symbols Rounded fonts, tokenized dark/light/OLED themes, and verified AmountText formatting and contrast.
- Added the V2 controls, navigation, canvas chart set, and debug-only Design Gallery without replacing the existing interface.
- Repaired the Inbox reference-index migration so existing version-9/10 databases upgrade without Room schema validation failure.
- Moved Stats aggregation off composition, added account-bucket/current-FX balance totals and historical booking-value trends, interactive chart tooltips, and a 50,000-record aggregation regression test.
- Added an exact-time daily expense reminder alarm, a constrained WorkManager fallback, and boot rescheduling.
- Added tactile calculator feedback, accessible chart/empty-state descriptions, and size motion for empty-state transitions.
- Added a debug-only 50,000-record dataset action for Stats performance profiling.
- Added quiet hours plus toggleable daily expense, debt-due, and credit-card statement/due notifications. Notifications use Cairo dates and are claimed once per alert identity.
- Added encrypted receipt-file payloads to backups and a device test that checks every persisted table and receipt byte across backup, wipe, and restore.
- Added live budget forecasts, configurable biometric lock timeout, CSV record metadata, PNG statistics sharing, label-spending charts, and Settings About/privacy/rate attribution.
- Added Keystore-wrapped backup passphrase storage and daily WorkManager creation of rotating encrypted local backups after the user creates their first backup.
- Added configurable planning inputs for budget scope/period/rollover, recurring planned payments, and debts with due dates; added one-time 80%/100% budget alerts, reminder actions, and notification preferences.
- Added M4 period-selectable Balance, Cash-flow, Spending, and Reports tabs with custom Compose Canvas trend and donut charts and shared comparison calculations.
- Added encrypted backup preview, SHA-256 verification, local 7-daily/4-weekly retention, Android share, restore-and-restart, biometric lock hardening, hide-amounts, FLAG_SECURE, CSV, and Trash settings screens.
- Added M2 income sources, split templates and fixed/percentage allocation rules, one-tap record presets, the first-run setup flow, and the full Section 13 category set.
- Added exact split tests, including the 12,580.00 EGP 10/40/50 golden case and randomized conservation checks.
- Added M1 ledger foundations: version-2 Room schema and migration, account buckets, currencies, temporary reference data, validated EXPENSE/INCOME/TRANSFER postings, FX snapshots, and daily refresh work.
- Added M1 product screens for account setup and detail, Entry with a decimal calculator, paged Records, settings reference-data management, currencies, and the debug 5,000-record seed action.
- Added golden tests for ledger invariants, bucket balances, USD/EUR/KWD/JPY conversion rounding, transfer implied rates, and calculator precedence.
- Pinned Android Gradle Plugin 9.3.0 so the project syncs with the Android Studio installation that supports AGP through 9.3.0.
- Restricted `docs/SPEC.md` to product sections 1–13 and removed the source copy that also contained agent instructions and milestone prompts.
- Added repository ignore rules, build/install/Dev-menu instructions, gold-feed terms and outage handling, and M0 layout/deferred-work notes.
- Moved the Room database into the section 3.1 `data/db` package and enabled release resource shrinking.

## 0.0.1 — 2026-10-16

- Added the M0 Android scaffold with pure `:domain`, Compose, Hilt, Room, CI, signing-from-environment, and Spotless.
- Added the ink-and-gold visual tokens and WCAG AA text contrast unit test.
- Added isolated Dev probes for gold, EGX, on-device speech, and model benchmarking methodology.

## P12 — Onboarding and security

- Added the Welcome screen and verified-backup entry path; startup waits for a loaded completion preference instead of treating an empty loading Flow as first run.
- Added editable setup account cards, enabled-currency buckets, restorable drafts, and an atomic, retry-safe writer for accounts, split templates, and category selection.
- Added editable default income percentages, the standard preset, and all-income-to-one-account selection.
- Added searchable category parent cards with branch counts, Select all/Clear, and stable-id selection over the seeds.
- Added Secure it with an optional device-lock toggle and a confirmed, Keystore-wrapped backup passphrase; Skip keeps the selected setup and leaves security optional.
- Added an opaque lock gate with AndroidX BiometricPrompt and device PIN, a persisted lock toggle, exact timeout handling, process-local authentication and protected startup/Recents behavior.
- Added setup persistence, draft/category-selection and lock-boundary tests, Compose screen/action checks, emulator captures and P12 phone acceptance steps.

## P13 — Settings area

- Added the settings hub, persisted appearance and week-start preferences, immediate theme changes across both shells, and live weekly Records/Stats bounds.

## P13 — Settings data and workers

- Connected persisted notification, backup, gold-price and widget preferences to their real workers; added optional weekly summaries, quiet-hour boundary handling and Hijri anniversary scheduling.
- Added validated category/template writers, FX pins with stable timestamps and bank spread, atomic Wallet import with currency-separated preview and repeat-file protection, and undoable delayed Trash purging.
- Included typed settings in encrypted backups without device-bound Keystore blobs; added private sanitized crash logs and isolated backup/export integration coverage.

### P13 — Currencies and rates

- Locked EGP base, tracked currencies, editable pins and spread, quote ages and attribution.

### P13 — Categories and labels

- Expense, Income and Labels tabs with stable-id editing, subcategories, ordering, archive/Undo and locked debt-service meaning.

### P13 — Templates

- CRUD for income splits, income sources and record presets, using existing repositories and split validation.

### P13 — Notifications

- Six notification toggles, delivery permission status, editable daily time and quiet hours, and phone battery/access guides.

### P13 — Security

- Native controls for device authentication, lock timeout, hidden amounts and protected Recents.

### P13 — Backup

- Encrypted local backup creation, daily scheduling, sharing, verified restore preview and local restore list; Drive setup is explicitly unavailable until configured.

### P13 — More

- More groups for Zakat, import, export, Trash, data sources and About, with a privacy footer.

### P13 — Data sources

- Gold auto/manual selection, provider attribution and price history metadata; stocks and funds remain manual per the spike verdict.

### P13 — Quick entry

- Widget pinning and enable state, explicit online speech opt-in, lazy SMS permission and notification access guidance.

### P13 — About and logs

- Real app version, attributions, runtime interface flag and user-initiated private log export.

### P13 — Zakat

- Live editable cash, holdings and liabilities, per-holding exclusions, domain nisab/due calculation, Hijri reminder and labeled expense entry.

### P13 — Wallet import

- File picking, column mapping, currency-separated dry run, validation and explicit idempotent commit.

### P13 — Export

- CSV, XLSX and PDF export through real writers and the Android share sheet.

### P13 — Trash

- Thirty-day Trash, original-entry restore and confirmed permanent deletion with a ten-second Undo window.

### P13 — Route integration and acceptance

- Wired all Settings and More destinations into the existing runtime interface flag, including account creation from an empty Templates screen and Zakat-labeled expense entry.
- Added lazy Android notification permission at Zakat reminder setup and waited for real backup loading before screenshot capture.
- Passed the required full CI command with 75 domain and 54 app unit tests, plus 16 focused emulator integration/screen tests after selector corrections; added native screenshots and acceptance/manual checks in docs/UI/shots/p13/README.md.
- Google Drive upload/cloud restore remains blocked by missing OAuth configuration and uploader setup; phone-only checks are in docs/PHONE_CHECKLIST.md. No P13 performance measurement was taken.

- Category Undo also restores ancestor visibility after restoring an archived subcategory.

- Weekly summaries tolerate delayed WorkManager execution and Cairo clock changes instead of discarding a scheduled run by weekday/hour.

- FX history projection runs on Dispatchers.Default, backup passphrase fields use the password keyboard, and Zakat loading placeholders have a visible full width.

### Inflation-adjusted investment return (backend)

- Added a CAPMAS Urban Egypt headline CPI provider, persistent DataStore history cache, startup and daily WorkManager refresh, and strict series/freshness validation.
- Added pure-domain CPI-relative compounding, inflation-restated investment contributions and distributions, cumulative real gain/return, and separate annualized real XIRR. No UI was added.
- CPI history is available from September 2019 and uses CAPMAS monthly rates rounded to one decimal percentage point; calculations reject missing CPI months and cash flows earlier than available history.
