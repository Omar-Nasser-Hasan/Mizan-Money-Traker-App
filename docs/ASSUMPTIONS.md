# Assumptions

## Records list

- The pinned day header on Records is removed rather than fixed. It repeated the first visible day and, with paging, showed the wrong day while a page loaded. Each day header now scrolls with its records.
- Records first load 80 rows, then 40 per page, and keep 400 rows; this is a measured-by-feel setting for fast flings, not a tested budget.

## Wealth view model

- `V2WealthViewModel` is a plain `ViewModel` created with a factory, scoped to the activity, and its state flow stops collecting 5 seconds after the Wealth screen leaves. SPEC 3.1 asks for one ViewModel per screen; this is the first, and other screens keep their current structure until they need the same change.
- The view model keeps the last trend and inflation result while a new one is calculated, so the card does not flash a skeleton on every ledger change.

## Chart comparison and inspection

- A shorter previous period keeps its last cumulative value for the remaining days. Holding the value is the only choice that keeps day k aligned without inventing data; the legend still names the period.
- A vertical drag that starts on a chart scrolls the page; selecting a point needs a tap, a long press, or a drag that starts sideways. A page that cannot be scrolled away from a chart would be worse than one extra gesture.
- Charts read date labels lazily: only the three axis ticks and the selected point are ever formatted.

## Currency decimals and rate age

- `LocalCurrencyDecimals` is provided once above the app from the currencies table. Screens hosted without it (isolated tests) fall back to KWD 3, JPY 0, everything else 2.
- An exchange rate is stale 48 hours after it was fetched (SPEC 8.1); the date shown is the rate's own date, the age comes from its fetch time.

## Form actions, chip rows and the category sheet

- Save, Save and add another, Delete and Discard sit in a fixed bottom bar (`MzActionBar`) outside the scrolling form. A form whose actions scrolled away could not be saved with one hand at 1.3x font; the bar costs about 120 dp of the screen. Messages that explain Save (Entry warnings, the planned-payment note) sit in the bar too.
- Chip rows (`MzChipRow`) scroll sideways instead of wrapping, so a long account list keeps one line and each chip keeps its 48 dp target. TalkBack reaches every chip because scrolling brings it into view.
- The category sheet skips the half-expanded state (`MzSheet(expanded = true)`). The 520 dp list cap is gone; the list is as tall as the sheet.
- Entry lays its whole form out as one lazy item so every control exists at once and tests and TalkBack can find it, while the list still scrolls. The form is short enough that nothing is gained by lazily composing its parts.
- Instrumented tests that looked for Save inside the scrolling list now look for it on screen. One test scrolls to the warning below the account chips because `performScrollTo` moves only the closest scroll container, which is the sideways chip row.
## Owned holdings and offline voice follow-up

- Adding a lot to an existing holding records its quantity, purchase date, historical unit price, actual total paid and current market quote without changing cash or expense statistics. When paid cost is greater than quantity times unit price, the difference is retained as a fee/premium; the entered total paid remains the cost basis.
- Stop recognition asks Android's on-device recognizer to finish the current utterance and then opens the draft review. Online recognition remains disabled; if the device has no on-device model for the selected language, the app asks the user to install that speech pack.
- Account selection and payment method are independent, per the user's clarification. Essential, Fun, Investment, and other account names represent allocations of money; any active account can fund an expense paid by Cash, Debit card, or Credit card. The expense reduces the selected account once, while the payment method updates the independent cash, bank, or card-owed figure. Voice review uses the same rule and matches account names instead of assigning accounts from payment-method aliases. Existing account types remain available as specified in §4.1; entry does not require a matching type.

## Mizan historical workbook import

- The import workbook keeps every original Wallet row in the review tabs. Its `Mizan Import` sheet posts only mapped rows; `REVIEW` rows remain visible in the app preview and do not create ledger records.
- `Investment` maps to an INVESTMENT account, while `Essential` and `Fun` map to BANK accounts. The source does not include opening balances, so imported accounts start at zero. The user confirmed the EGP 6,500 source row is already in a bank balance; it is excluded from income and requires separate account and opening-balance reconciliation.
- Gold and fund purchases described by the user use the `Investment` account. The 8g 21K gold pound is represented as one coin unit so market pricing uses the gold-pound quote. The 24K bar keeps its EGP 33,910 all-in cost, with EGP 424.30 stored as a fee above the quoted EGP 6,697.14/g.
- Fund cost uses the user's stated invested amount. Unit price is derived as total cost divided by units. The three NM purchases share one holding and keep separate lots. The EGP 957.41 first NM fund buy leaves the unused EGP 42.59 in cash.
- The four salary-funded Financial investments outflows without an identified holding, the EGP 11,700 Savings outflow, the EGP 100 Seif debt-direction conflict, and both EGP 5,000 Moustfa records remain unposted for review. The EGP 33,900 Savings expense is preserved unchanged and is not linked to the 5g bar.
- The historical Essam debt opens at EGP 270 without a cash posting because the source contains only the debt balance and repayments; EGP 180 + EGP 70 repayments leave EGP 20 owed.

## P8 Reports guide markers

- Reports uses a 15% investing-rate target marker and 35% debt-to-income reference ceiling because neither value has a user preference or calculator constant yet. They are comparison guides only and do not change account, forecast, or report calculations.

## P4 V2 record entry

- The three-action expense acceptance definition counts one calculator interaction as the amount action,
  followed by one category choice and Save. Individual digits are not separately counted.
- Editing a record posts its replacement with the original copied booking rates, then moves the original
  transaction to Trash. This keeps its historical row recoverable during the normal Undo window.
- Inbox and voice drafts remain pending until the user explicitly presses Save in V2 Entry; opening or
  editing a draft does not post it.

## P3 Home

- Home uses the current cached asset prices and FX rates for the net-worth headline. Its 30-day line retains current holdings and current debt outstanding while applying the ledger's daily cash history; full historical market-price replay remains in the dedicated Balance/Assets statistics screens.
- A gold-price banner is actionable after 24 hours, matching the existing Daleelak cache-staleness policy. A short downward pull on Home enqueues both the network-constrained FX and dealer-price workers.

## M12 import, export, and performance

- `docs/wallet-sample.csv` is absent from this checkout. The Wallet importer maps common export headers and provides a no-write preview, but the required per-account total reconciliation remains unverified until the supplied redacted sample is added.
- XLSX export is a self-contained OOXML workbook and PDF export is a paginated records report. Both preserve exact minor-unit values; neither converts values through floating point.

## M10 SMS and notification Inbox

- Only the Banque Misr and HSBC templates are enabled because they are the only sender formats represented by redacted samples. CIB, NBE, QNB, InstaPay, and Vodafone Cash templates are retained as disabled, unverified sender definitions; they will not create drafts until samples are supplied.
- An ATM withdrawal is offered as a transfer to the Cash account and a payment to Thndr Securities Brokerage as a transfer to the Investment account. Inbox drafts remain pending until the user confirms them.
- A reversal references its original draft when the bank supplies a reference; otherwise the match requires amount, merchant, card ending, and a three-day window. If the original is still pending, both drafts are dismissed. A reversal of a confirmed draft remains a pending refund draft for explicit review.

## M9 quick entry

- SPIKE-V1 remains inconclusive, so Mizan attempts only Android's on-device recognizer for `ar-EG` and `en-US`; online speech recognition is not enabled.
- The 4×2 widget is optional under section 10 and is not shipped in this build. The compact 2×1 widget deliberately displays no amounts, so it remains safe when hide-amounts is enabled.
- A voice draft is edited by changing its transcript and reviewing the regenerated drafts. Records are posted only after the separate confirmation dialog's **Save all** action.

## M8 goals and outlook

- A goal can start with a single account or asset source and its detail card can add or change further account/asset allocations. A shared source cannot be allocated above 100% across goals; entering 0% detaches its effective contribution.
- Typical income is off by default and is explicitly labelled an assumption. Forecasts count only planned `INCOME` occurrences unless the toggle is enabled.
- The current debt form creates EGP debts. Net-worth debt history therefore subtracts each recorded repayment's EGP booking value from the EGP principal; non-EGP debt entry requires the future per-debt FX booking UI.

## M7 investments

- An asset trade's `totalMinor` is cash paid including fees for a buy and net cash received after fees for a sell. Moving average cost therefore includes buy fees and realized P/L already reflects sell fees.
- The SPIKE-G1 Daleelak dealer aggregation is best-effort and indicative. It is refreshed at most every six hours, with an app-open refresh after two hours; an outage leaves the last known value intact and it becomes stale after 24 hours.
- SPIKE-S1 remains failed: EGX stocks and funds are manual-price by default. No unauthorised keyless EGX endpoint is used.
- The spot-derived gold formula is retained as the second fallback, but no key-backed spot vendor is configured in this local build; the live fallback therefore proceeds from the Daleelak cache to manual 21K pricing.

- M0 uses stable build/tooling releases checked on 16 October 2026. The project compiles against Android API 37 because it is installed in the local SDK.
- The source specification was supplied as `Personal Finance App — Spec v1.0 (Mizan).md`; it is copied verbatim to the canonical `docs/SPEC.md` path required by section 3.1.
- The 20 speech sentences and the physical test phone have not yet been provided. SPIKE-V1 and SPIKE-L1 record real measurements only after that input is available.
- Inter is not bundled in M0 because no font asset was supplied; Android's sans-serif fallback is used for this foundation-only screen. The font asset will be added before typography is product-facing.
- AGP 9.4 requires Gradle 9.6. The Android app uses AGP 9's built-in Kotlin and KSP for Hilt and Room; the pure JVM domain module remains on Kotlin 2.4.21.
- Room requires at least one entity. M0 therefore includes an unpopulated `schema_marker` table solely to establish a versioned schema; it stores no product data.
- `docs/SPEC.md` is intentionally limited to sections 1–13; the repository root `AGENTS.md` is the separately maintained source of the hard rules.
- The M0 Dev menu and providers are isolated in the debug source set, but its `MizanApp` variant lives under `app.mizan.ui` rather than the illustrative `app.mizan.dev` path in section 3.1. Moving the shared shell without duplicating variant navigation is deferred until the Dev menu is retained or removed after M0.
- The M0 Room harness exports schema version 1 and compiles an instrumented test; it cannot execute a genuine upgrade until the first product schema change creates version 2. That change must include a real migration and migration test.
- The section 3.1 `wallet-sample.csv` remains absent. M10's tracked `docs/sms-samples/` directory is still empty, so sender regex templates are covered by representative fixtures only until user-provided redacted samples are added.
- Debug-only probe text is English but currently hard-coded. If any probe is retained beyond M0, move its text to debug string resources before expanding it.
- M1 seeds only the agreed twelve temporary flat categories: Uncategorized, Groceries, Restaurants & fast food, Cafés & drinks, Taxi & ride-hailing, Fuel, Rent, Electricity/water/gas, Subscriptions, Salary & wages, Freelance & side income, and Other income. M2 expands the taxonomy without changing historical IDs.
- Labels and payees have an `archived` field in the M1 database although section 4.1 does not list it, so their delete action can comply with the soft-delete rule.
- The implied transfer rate is destination major units per source major unit. It is derived from the two immutable transfer amounts rather than duplicated as a third persisted value.
- The three-tap expense claim counts amount entry, category selection, and Save as workflow steps; individual calculator digits are not separate steps.
- The debug 5,000-record scroll check is provisional on the Android Studio emulator. A physical-device `gfxinfo` run remains required before declaring a production 60 FPS result.
- M2 preserves the IDs of the twelve temporary M1 categories; clean installs receive the full Section 13 tree. Existing temporary categories are left untouched rather than overwriting a user's edits.
- A split line stores percent as integer basis points and fixed allocations as Long minor units. Percent totals above 100% are rejected; fixed lines are paid in order and clamped at the available income.
- M2 split income is an EGP/same-currency first implementation: the Entry screen offers only destination accounts whose default currency matches the income account. Cross-currency income allocation remains deferred until a per-line booking-rate UX is specified.
- The M2 onboarding lock step is intentionally a placeholder. Biometric/device-credential setup belongs to the later security milestone.
- Budget alerts are persisted by budget ID, Cairo period start, and threshold so 80% and 100% fire at most once per period. A budget’s current scope IDs are comma-delimited UUIDs.
- Planned-payment Snooze schedules a one-hour one-time WorkManager reminder. Mark paid posts the corresponding ledger transaction and then marks its occurrence paid in the same database transaction.
- Backup `.mzbak` version 2 retains support for reading the earlier version-1 header, records its PBKDF2 iteration count, and uses a verified Room `VACUUM INTO` snapshot. Receipt bytes are bundled as encrypted attachment entries; restore rewrites their local URI only when activating the restored files.
- Restore closes Room, verifies database and attachment checksums, preserves the old database beside the replacement, swaps the verified snapshot, then restarts the app process. The instrumented backup test compares hashes for every persisted table and receipt bytes after a wipe and restore; it still requires an emulator/device run in CI to execute.
- Creating an encrypted backup stores its passphrase encrypted by a non-exportable Android Keystore key solely so the daily local-backup worker can run. Replacing the passphrase affects only future backups; older backups retain their original passphrase.
- Budget forecast includes only planned EGP expenses until planned-payment FX booking rates are modeled; non-EGP scheduled costs are deliberately excluded instead of being converted with an invented rate.
- Stats Balance uses the opening-date FX snapshot for opening balances and each entry's stored booking value for history; its current account totals use the latest cached FX. Net-worth assets remain outside M4's scope.
- The 50,000-record check measures the pure aggregation path under 500 ms in the JVM test environment. On 17 October 2026, the API 37 Pixel_7_Pro debug-emulator Stats capture reported p90/p95 of 53/69 ms, so it is not a 60 Hz pass. This remains an open performance-tuning/physical-device validation item rather than a claimed acceptance result.
- The Room migration and encrypted backup wipe/restore instrumentation suite passed on the local API 37 Pixel_7_Pro emulator on 17 October 2026 (6 tests). The app also launched there after installation.
- Daily expense reminders use an exact Cairo-time alarm where Android permits it. On Android 12+ where exact alarms are unavailable, Mizan uses a best-effort one-time WorkManager fallback; boot reschedules the next reminder.

- P12: Existing installs with active accounts are treated as having finished setup when the new persisted completion flag is absent. Onboarding and privacy gates are shared by both shells so clean installs receive the P12 flow; the shell feature flag remains unchanged.
- P12: App lock starts off unless selected during setup; leaving both passphrase fields blank defers backup protection. Passphrases are never saved in UI restoration state.
- P12 uses AndroidX Biometric 1.1.0, verified as the stable release on 2026-10-19 at https://developer.android.com/jetpack/androidx/releases/biometric, replacing the existing framework-only prompt to follow SPEC security. MainActivity uses FragmentActivity to host it; the Compose shell is unchanged.

- P13 keeps EGP locked as the report currency, uses the selected ISO day number as the start of weekly Records/Stats periods, and preserves the default Saturday until changed.
- P13 bank spread is a per-currency cost-side premium over the mid-market quote; an explicit manual pin is exact and bypasses the spread. Historical record booking rates are never rewritten.
- P13 displays the existing debt-service category (the seeded Loan interest & installments id) as locked Debt payments; its id, parent and isDebtService meaning stay intact. Categories reorder with accessible up/down controls.

- P13: Wallet dates use ISO YYYY-MM-DD. Explicit column mapping overrides header aliases. Same-currency transfers accept a destination column or paired opposite legs; unmatched legs block commit. Rows are classified by the sign of the amount and by transfer columns, never by category name, so a row in a category named Investments is plain income or expense; the CSV has no quantities or asset lots to make it an investment. Dry-run totals are currency-separated changes, not fabricated opening balances; repeat imports use file-and-mapping identities.
- P13: Manual FX pins bypass bank spread and keep their original update timestamp; spread is a cost-side premium over the reference rate. Existing booked ledger rates are immutable.
- P13: Delete forever is explicit and delayed ten seconds in WorkManager for Undo; the worker only purges records still in Trash. Restore makes a pending purge harmless.
- P13: Encrypted backups now include typed preferences, excluding device-bound Keystore blobs; restore rewraps the supplied passphrase on the restoring device. Older archives without preferences remain readable.
- P13: Debts without a due date are treated as due within a year for the editable Zakat estimate. Hijri day 30 uses day 29 in a 29-day month. Financial treatment remains a user-reviewed calculator, not a ruling.
- P13: Sharing records the last share request, not confirmed off-device delivery. The warning explicitly distinguishes those states.

## Inflation-adjusted investment return

- Manual `INVESTMENT` transactions are a user-selected classification for a single negative entry in an Investment account. They represent moving cash into an investment that may be tracked separately; they do not create an AssetTxn/holding, affect expense totals, or count as an external portfolio contribution/distribution. Existing records are never auto-converted.
- When the user links a manual Investment record, link it to an existing BUY lot (not merely the aggregate asset) and retain its amount and the lot's quantity/cost basis unchanged. Multiple Investment transactions may reference the same lot. Treat a linked record as linked for the unvalued-record guard; its account cash outflow is internal to portfolio value and is not an external contribution/distribution.
- Unlinking an Investment record sets only its lot link to empty. It never touches the lot, the record amount or the cash tracker, so Undo is a plain re-link to the same lot. A linked record cannot be edited in Entry; Unlink is the way to change one.
- CAPMAS CPI history is checked at most once per 30 days after a successful request. A successful request with identical month/value observations updates only the refresh-check timestamp, leaving the observed CPI history unchanged so dependent calculations do not rerun. A new or revised observation updates the cached series and recalculates dependent results.

- Use CAPMAS's all-items Urban Egypt headline CPI because it is Egypt's official urban household price measure and is the series targeted by the CBE. Do not substitute core CPI or Total Egypt CPI.
- CAPMAS's public urban month-over-month rate history is the runtime source. The API sometimes returns more decimal places than the published one-decimal rates; values are retained as served, except for the verified June 2020 API error that returns the 5.6% annual rate instead of the 0.1% monthly rate. Calculations remain monthly and do not claim daily inflation accuracy.
- CPI is monthly. Assign each cash flow to its calendar month, use the latest available CPI month for valuation, and report that month as the calculation's through-period. Cash flows later than the latest published CPI month use the latest CPI relative until CAPMAS publishes a newer month; no forecast is invented.
- Inflation-adjusted gain includes the portfolio value restated from its valuation month to the latest CPI month, plus external distributions, less inflation-restated contributions. Internal buys, sells, and distributions retained in the portfolio are excluded from cash flows to prevent double counting. Amounts supplied to the calculator must already be EGP minor units.
- The cumulative real-return percentage divides real gain by gross inflation-adjusted contributions. Annualized real XIRR is separate and may be unavailable when cash flows do not have a valid root or cover less than the existing XIRR minimum horizon.

- Voice recognition tries an available on-device recognizer first and automatically falls back to Android’s speech service when there is no offline recognizer or language pack. The Quick entry setting can force the online service; this choice is stored locally and recognition still only creates drafts for review.
- Stats cash and bank are user-assigned EGP figures for the Cash/Bank/Card tracker; the balances of reconciled accounts minus Cash + Bank − Card owed are shown as Unallocated. Card owed is a liability. Confirmed records update the tracker and the ledger atomically, while editing the figures never changes account balances. Historical balances are unallocated until the user assigns a source.

- P13: Split template fixed values retain the existing domain minor-unit semantics and are displayed using the destination default currency; review allocations in Entry when applying a preset to income in a different currency. Percentage presets are currency-independent.

## P15

- The finalized P1–P14 Stitch ordering and Obsidian/Champagne tokens replace the older navigation, Inter typography and ink/gold values in SPEC section 6; section 6 is updated to match the shipped interface.
- No release signing configuration existed locally. P15 creates a persistent local signing key and ignored keystore.properties, while environment-provided CI signing still takes precedence. The key must be backed up and reused for updates; no key/password is committed. Version 0.0.1 is retained because no replacement version was requested.
- The single provisional measurement covers the worst Home/Stats ready latency with 50k rows on the emulator. Cold start, cached Home, Records frame pacing and phone Stats acceptance use the phone checklist; emulator timings are not a device performance pass.

## Wealth inflation view and holdings (build repair)

- Since a manual `INVESTMENT` entry has no asset link or market valuation, do not report an inflation-adjusted portfolio return while any such entry exists. Show the unlinked amount so an apparent loss is not presented as measured performance. The return can be reported again after the transaction is represented by a valued holding in the ledger.
- Wealth keeps the latest trend and inflation result in its view model while a new one is calculated, and recalculates on any change of investment inputs, price or FX history, CPI observations or the Cairo valuation date. There is no process-wide cache; leaving Wealth and returning recalculates.
- The Wealth view treats positive opening balances and dated income/transfers into included Investment accounts as contributions; transfers and expenses out of those accounts are distributions. Asset buys/sells paid from outside an Investment account are external contributions/distributions, and external ASSET_INCOME is a distribution. Transfers between included Investment accounts and trades retained inside the portfolio are excluded. This follows the ledger kind and account IDs, not category labels.
- The real-gain chart shows up to 13 month-end portfolio valuations from the last 12 months, restated to the latest CPI month. It combines included Investment-account cash with priced holdings. The card is withheld when an asset adjustment or an incomplete current holding valuation makes the money-weighted return ambiguous.
- The after-inflation investment return covers included Investment-account cash and priced holdings. Ordinary Cash/Bank account balances, income, and expenses are outside this portfolio calculation; only transfers crossing the Investment-account boundary and external asset trades are contributions or distributions. Debts are excluded from investment performance. Monthly CPI and stored transaction/FX history set the available precision and history length.
- The Wealth summary gain/loss aggregates current market value minus cost basis across all current holdings. Its percentage divides that combined gain/loss by the combined cost basis; cash balances and income are not included.
- Other-currency Wealth rows include nonzero currency buckets from active accounts opted into `includeInTotals`; explicitly excluded or archived accounts remain excluded from Wealth. Each row uses all locally saved FX observations for its average, high, low, rate change, and history chart.

## Amount entry parsing

- "," and "٬" are thousands separators only: a first group of 1 to 3 digits that does not start with 0, then groups of exactly 3, in the integer part. Anything else is an error; a decimal comma is never guessed.
- "." and "٫" are the only decimal points and need digits on both sides. A typed number with more decimals than the currency's minor units, trailing zeros included, is rejected rather than rounded.
- A calculation uses + − × ÷ (or ASCII - * /) with normal precedence and an optional final "=". It has no spaces, brackets or negative operands. Division keeps 34 significant digits; only the final result is rounded HALF_UP to the currency's minor units. Dividing by zero is an error.
- Typing and pasting use the same parser. Only outer whitespace, no-break spaces included, is trimmed; letters, currency codes or symbols and any other character are errors.
- Zero, negative results and values beyond a Long are errors. A record's sign comes from its kind, never from the amount. An empty amount keeps Save disabled without an error.
- Arabic-Indic (٠-٩) and Eastern Arabic-Indic (۰-۹) digits, also mixed with Latin digits, are normalised. Other digit scripts are rejected.
- The "=" key replaces the text with the rounded result, without trailing zeros, and does nothing while the input is invalid.
- A blank Transfer fee means no fee; a blank amount received keeps the market suggestion. Without a suggestion above zero, Save is disabled and the field asks for an amount.
- An invalid amount disables Save. On a Transfer, an invalid fee or amount received also disables Save and is never replaced by no fee or the market suggestion.
- While Hide amounts is on, the Entry amount, Transfer fee and amount received fields show dots and the preview is masked; the saved value is unchanged. Error messages name only the fault, currency and decimal count, never what was typed.
- Entry reads nothing and cannot save until the decimals of its currency (and of a transfer's target currency) are loaded. Applying a template switches to the template's currency; typed text is re-checked against it, never rounded.
- Voice splits records on "،", on a comma followed by whitespace, and on the existing word separators. A number that cannot be read is kept as a draft without an amount; only a clause with no number at all is dropped or merged. A "k" suffix moves the decimal point three places.
- A bank message with an unreadable amount is stored in the Inbox with no amount (null = not read). It cannot be confirmed, is not checked for duplicates and, if it is a reversal, cancels nothing. The test for it is a real redacted sample with only its amount changed.
- Imports stay all-or-nothing: any rejected row blocks the commit, so the dry run still reconciles per account. Rows are reported by number and fault without the file's value.
- Fields that take one number (record filters, payment-source balances, opening balances) accept no calculation. Cash, bank and opening balances may be negative; card owed and filter bounds may be zero but not negative. Goals, budgets, planned payments, debts and voice review accept the same calculations as Entry.
- A blank record filter clears that bound; a rejected one shows its fault and is not applied.

## Cash/Bank/Card tracker effects

- Each record stores what it actually changed in the tracker (Cash, Bank, Card owed). Delete, Undo, Trash restore and edit use only that stored effect; an old record's effect is never recalculated from later rules or account types.
- A record with no stored effect is untracked: everything recorded before Room v17, imports, balance adjustments and already-owned asset lots. Deleting, restoring or editing it moves nothing.
- An edit that leaves kind, payment method, accounts, currencies and amounts unchanged keeps the stored effect. Any other edit takes the old effect back and applies the new one.
- Card owed never goes below zero. The stored effect is the part that actually happened, so deleting an overpayment restores the earlier figure exactly.
- A transfer moves the tracker by the two accounts' types: Cash counts as Cash; Bank, eWallet and Savings as Bank; Credit Card as Card owed; Investment and Other as nothing. Money moved from Cash or Bank into a card account is marked as a card payment. A transfer is never income or expense.
- Every other record moves the tracker by its payment method. Split income follows its receipt method for the full amount.
- Investment records and asset purchases take money out of Cash or Bank (a card purchase raises Card owed) and sales put it back. They are never expenses. Changing an expense to Investment does not return money to the tracker.
- Buy and Sell have a Cash/Bank/Card selector (no Card on a sale), preselected from the account type: Cash accounts as Cash, card accounts as Card, everything else as Bank.
- Accounts created after the upgrade join Cash/Bank/Card reconciliation automatically when included in totals and of a type the 13→14 migration opted in (Cash, Bank, eWallet, Savings, Credit Card). Saving an account again keeps the stored flag.

## Debt delete and restore

- Deleting a debt offers two choices: delete the debt and its records, or keep the records without the debt. Both offer Undo.
- Records deleted with a debt share one deletion time. Restoring any of a deleted debt's records from Trash restores the debt, that record and every record with the latest deletion time; records deleted on their own earlier stay in Trash.
- Keeping the records unlinks all of the debt's records, including ones already in Trash.
- A debt is closed when repayments reach the principal and open otherwise; deleting or restoring a repayment recalculates this.
- A debt that has no lending or borrowing record (imported, or its record was deleted) gets none when saved again.
- The booked rate and time of a debt stay unless its currency or date changes.
- An account's default currency applies when the user picks the account. It never replaces the currency of a record being edited or a planned payment being opened.

## Debt records in Entry

- A record that belongs to a debt (the loan, the borrowing or a repayment) keeps its kind, its debt and its currency when it is edited in Entry; those fields are locked and a note says to change them from the debt screen. Amount, date, note, account and payment method can still be edited.
- Editing the loan or borrowing moves the debt's principal, opening date, settlement account and payment method with it, and is refused if the new amount is below what has been repaid. Editing a repayment is refused if the repayments would exceed the principal. The debt is closed or reopened to match.
- The repository enforces the same rules, so no other caller can turn a debt record into something else.
- Records linked to a holding lot (a buy or sale posted from a holding) are not editable in Entry. The Edit actions on the record detail show a message, Entry shows the same message with a Back button, and the repository refuses to replace such a record, so no caller can bypass it. Duplicating them is blocked separately.
- Duplicating a record linked to a debt or to a holding lot is blocked with a message, in the record detail and in the repository. A copy would carry the link, so the debt or the lot would count it twice. Plain records duplicate as before.

## Backup row counts

- The row counts in a backup cover every table of the database. A test compares the list with the schema, so adding a table without counting it fails. Older backups lack the counts of tables added later; restoring one checks only the tables it lists.

## Card payment and reconciliation

- A card payment has one source account of type Cash, Bank, eWallet or Savings. Paying more than is owed is allowed; Card owed stops at zero.
- Moving between Cash and Bank changes only the tracker and creates no record.
- Unallocated counts every non-archived account flagged for reconciliation, whether or not it is included in totals.

## Step 5 cleanup

- Gold (and any priced holding) valuation rounds once, at the end, HALF_UP: quantity × dealer buy price × (100 − resale deduction %) ÷ 100, then to minor units. Intermediate gross and deduction values are not rounded separately.
- The crash handler writes the local crash log on the crashing thread before the process dies. This is the one accepted exception to "no disk on the main thread" (hard rule 3): the process is ending and nothing else would save the trace. The log holds only the time, exception class names and stack frames (no messages, amounts, names or notes), is capped at 64 KiB by dropping the oldest whole entries, stays under the app's private files, is not in backups or exports, and leaves the device only through the About "Export log" button.
- Exceptions keep developer-English messages for tests and the crash log. The UI never shows `Throwable.message`: each failing action shows its own string resource, import problems are structured (`ImportIssue` with a fault code, row and column or id) and rendered from resources, and voice save problems use `VoiceSaveFault`. The detail of a row failure that is not a known fault (for example a date that does not parse) is reduced to "This row could not be read" with its row number.
- Export and import file column headers, the Mizan Import manifest names, XLSX sheet names, the PDF export title and the stats image watermark are file-format identifiers and brand text, not UI, and stay English. Default account names (Essential, Fun, Investment) and stored notes ("Existing holding purchase", "Initial deposit", "Transfer fee") are data, not UI strings.
- Display labels that are also logic keys (bottom navigation, Stats pages, Plan and Wealth tabs, filter chips) keep their English constant for the logic and show a separate string resource.
- A notification for a budget alert shows amounts through the same formatter as the app, in EGP major units. Before, it printed minor units with the words "EGP minor".

## Area 1 fixes

- **Budget start date.** A rollover carries only from a full period that began on or after the budget's `createdAt`, so a budget created mid-month has no carry until the month after the next full one. The v18 migration sets an existing budget's `createdAt` to the start of the period of its earliest matching expense (today when none; a one-time budget uses its start date). The week start is a DataStore setting a migration cannot read, so weekly budgets use Saturday for that backfill.
- **Months are calendar months** for budgets and for the previous-period comparison (a month-to-date is compared with the same number of days from the 1st of the month before, clamped to its length).
- **A currency with no rate ever** has no EGP value: it is excluded from totals and shown with "No rate". The opening rate falls back to the earliest known rate, else the bucket is excluded from opening-balance series.
- **Replaced originals.** v18 marks a trashed record as replaced when an active record of the same kind was created within 5 seconds of its deletion (what an edit used to leave behind). This only hides it from Trash.
- **Edit history.** An edit soft-deletes the original and marks it `replacedById`; it is never shown in Trash and never restored on its own, and the usual 30-day purge removes it. Undo right after the edit is the only way back. The undo snackbar belongs to the session: leaving the app drops it.
- **A planned transfer is in one currency**: its destination account's default currency must equal the payment's currency. Planned transfers saved before this rule are left unchanged; they are refused when they come due (the notification action does nothing) until they are edited.
- **Paying a planned occurrence twice** (a record restored from Trash after the occurrence was paid again) leaves the occurrence linked to the newer payment; both records stay in the ledger.
- **Editing a paid planned record** keeps its occurrence paid; deleting it reopens the occurrence as due.
- **Outlook and receivables.** A due date on money owed to you is not income you can count on, so Outlook and its forecast add it only when "Include typical income (assumption)" is on (it is labelled as an assumption on screen). Money you owe on its due date is always an outflow.
- **Split remainder.** The remainder of a split goes to the template's remainder account, or the first line's account when none is set; a remainder account that has no line receives its own allocation. Rounding leftovers of the percentage lines go to the largest percentage line.

## Area 2 fixes (a)

- **Lot rules.** A sale may not exceed the quantity held on its date. On one day, buys count before sales, then by id, so a same-day buy and sale in any entry order is valid. Deleting or editing a lot, or restoring a deleted sale, is refused when a later sale would then exceed the holding; the message says so and nothing is written.
- **A bad history is skipped, not repaired.** Records created before this rule may already be inconsistent. Such an asset is left out of Wealth, Home, Stats and Goals totals and named on Wealth until the history is fixed.
- **One price rule.** The newest price snapshot wins, whether it is a dealer price, one derived from the 21K price, or a manual one.
- **Prices are stale after 24 hours** (SPEC 8.2); the 2-hour figure is only the refresh interval.
- **CPI refresh** waits 24 hours after a failed attempt; a cached series is still used and a cache older than 30 days is refreshed when due.
- **Zakat keeps counting every bucket** (SPEC); a bucket or holding with no rate is not counted and the total is marked incomplete.
- **XIRR precision.** 20 significant digits, stopped when the rate interval is under 1e-11; the result is the same as before to within 1 basis point.

## Area 2 fixes (b)

- **SMS time zone.** Bank SMS times and dates are Africa/Cairo. A date-only message is stored at Cairo midnight, and a draft stored at exactly Cairo midnight is treated as date-only (a timed message at 00:00 sharp would be matched by day, which is looser but harmless).
- **Duplicate warning.** Same amount, currency and payee name (case-insensitive) on the same Cairo day for a date-only draft, within two minutes otherwise; any account. It only warns; the user decides.
- **Notification capture is off.** `BankNotificationListener` stays in the code but does nothing, because without a list of banking-app packages it would read every app's notifications. Switch it on only with that list.
- **Raw SMS text is not kept** once a draft is handled (Confirm, Dismiss, Reject, reversal dismissal), and existing handled drafts are blanked at startup. Pending drafts keep it, since Inbox may still need it. Backups therefore carry no handled message text.
- **Widget.** Shows today's spend on the Cairo day: expense records only (transfers, investing and asset purchases are not spend), in EGP, masked by Hide amounts. It refreshes after any ledger write and at most every 30 minutes otherwise, so after midnight it can show yesterday's figure for up to 30 minutes.

## Area 2 fixes (c)

- **Wallet row identity.** Two rows with the same date, account, kind, category, amount, currency, note and destination are told apart only by their order among identical rows in the file. If a later export lists fewer of such identical rows, the surplus is simply not imported again; if more, the extra ones are new.
- **Exports are temporary.** They are unencrypted copies of the ledger, so any file in the exports folder older than one hour is deleted at app start and before each export (the share sheet has long finished by then). Nothing in that folder is meant to be kept.
- **Exports ignore Hide amounts** (an export is a data copy, not a screen); the user confirms first when Hide amounts is on.
- **CSV keeps raw minor units** and its column set; only text cells are guarded against formulas, so a note such as "-5 coffee" is exported as "'-5 coffee".
- **Restore failure.** A failure before the switch changes nothing. A failure after Room was closed puts the previous files back and restarts the app, because Room cannot be reopened inside the running process.
- **Backups from older schemas** still restore (Room migrates them on the next open); newer ones are refused.

## Owner fixes: split income by its full amount

- Income, including split income, moves Cash/Bank by its full amount by the receipt method; other record kinds keep the included-accounts rule.
- A split line in an account that is not included in reconciliation (Investment and Other by default) therefore appears as that share in Unallocated until the account is included. Settings are never changed automatically.
- A one-time correction (flag `income_full_effect_done`, no schema change) completes live income records saved with only the included share (0.0.3): the stored effect must be a non-negative part of the full effect in the same currencies. Complete records, and old EGP effects of foreign-currency records, are left alone. An older backup restored later does not run it again once the flag is set.

- **Known income in excluded accounts.** Unallocated adds the income shares that went into accounts outside reconciliation to the included ledger, but only for live income records whose stored tracker effect (Cash + Bank in that currency) covers the record's whole amount, because only those records moved the tracker by the full income. Records from before the tracker, deleted records and partially stored effects are left out. Once the account is included, its balance is in the ledger and nothing is added. Spending from an excluded account does not move the tracker, so later spending of that share is not subtracted.

## Owner fixes: per-currency tracker

- **Per currency.** Cash and Bank are kept per currency in each currency's minor units. An exchange (EGP to USD) moves each currency by its own amount. Existing tracker balances and stored effects are EGP.
- **Card owed is EGP only.** A card purchase, or a card payment, in another currency changes Card owed by the EGP value stored on the record (`baseMinor`), never by today's rate. Paying a foreign card later at a different stored rate leaves a small EGP difference in Card owed, as that is what the two records stored.
- **Unallocated** is one EGP figure: for each currency, (included ledger − Cash − Bank) is converted once at today's rate, HALF_UP, and Card owed is added. A currency holding money with no rate is left out of every EGP figure and shows "No rate".
- **A card in a foreign currency** is valued in Unallocated at the EGP stored on its own records (its opening balance at the rate of its opening date), never at today's rate, so a rate change alone does not move Unallocated (fixed 2026-12-17).
- **Pay card** uses one currency: the source's currency, and the card must hold a bucket in it.
- **Edit sheet** edits one currency at a time (chips), saving that currency's Cash and Bank and the EGP Card owed.

## Owner fixes: tracker jump

- **What Unallocated means.** The money in your included accounts (accounts with the reconciliation switch on, not archived) minus (Cash + Bank − Card owed). It is the gap between what the ledger holds and what you have placed in Cash, Bank and Card owed; it is not a balance.
- **Included part only.** A record changes the tracker by what lands in included accounts, decided when it is saved. Switching an account's inclusion later changes Unallocated by that account's balance but does not rewrite stored effects; an unchanged edit puts back exactly what was taken.
- **Included Investment or Other accounts have no Cash/Bank bucket.** Money that reaches them stays in Unallocated until you move it with a record that has a payment method, or switch the account out.
- **Payment method OTHER** still moves nothing in the tracker while its account is included, so such a record appears in Unallocated.

## Owner fixes: app lock

- **Auto prompt.** While the app is resumed, locked and not yet dismissed, the prompt is requested from the lock state (not from onResume), because the lock settings arrive after the first resume.
- **Cancel or error** (user cancel, negative button, lockout) marks the prompt dismissed: the lock screen stays with its buttons. Dismissal is cleared only by a real background-then-foreground, a success, or a tap on Unlock. An error code `ERROR_CANCELED` (the system withdrew the prompt because the app left the screen) is not a dismissal.

## Redesign phase 0

- **Theme setting mapping.** `MizanThemeMode` keeps the names FOLLOW_SYSTEM, LIGHT, DARK and TRUE_BLACK because the stored Appearance value is read with `valueOf`. Default stays DARK.
- **Token migration.** canvas and lowestSurface became `bg`; surface `card`; raisedSurface `raised`; textDim `dim`; champagne and onChampagne `primary` and `onPrimary`; faint outlines `line`, other outlines `line2`. Typography: headline is `screenTitle`, title is `section`, hero is `amountHero` for amounts and `onboardingTitle` elsewhere. Spacing: sideMargin `screen`, gutter `inCard`, touchTarget `touch`. Shapes: exterior `card`, inner `field`, utility `tile`. Values changed with the handoff (dark card #1C1D20, raised #292A2D, dim #B3AEA4).
- **SPEC section 9** still lists the old palette and says true black changes the canvas and lowest surface only. The handoff wins for visuals; SPEC is not edited.
- **Light theme contrast.** `hi` (selected segment, operator keys) is checked for text, dim and accent text only: income, expense and warning on light `hi` are 4.14, 4.44 and 4.38 to 1. DESIGN-QUESTION left in `MzThemeContrastTest`.
- **MzCard became ListCard** (no padding) to avoid double padding; `MizanCard` is the padded card for new screens. `ListRow` draws a divider by default; last rows pass `divider = false`.
- **48 dp targets beat the spec's 44 dp** for tabs and icon buttons. The keypad keeps an "=" row (DESIGN-QUESTION in code).
- **BottomSheet header is optional** so existing sheets keep their own headers until their phase.
- **Test isolation.** Before a full instrumented run the app and test package data are cleared with `adb shell pm clear`, then run with `am instrument`; Test Orchestrator would add a dependency.
- **Quick-entry widget** keeps its own six-dot mask (not changed in this phase).
