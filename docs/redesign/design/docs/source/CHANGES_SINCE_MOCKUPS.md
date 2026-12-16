# Mizan: app overview + what changed since the UI mockups (for the UI recreation)

## What Mizan is
Personal Android money app (Kotlin, Jetpack Compose, Material 3), used in Egypt by one person (me). Private, local-first, no accounts/ads/analytics. UI in English; user text (names, notes) may be Arabic (RTL). Reporting currency EGP, time zone Africa/Cairo. Priorities: calculation accuracy → data safety → performance → ease of use → looks.
Main areas: Home, Records, Stats, Plan (Budgets / Planned / Goals / Debts), Wealth, plus Entry (add/edit record), Inbox, Settings/More.

## Design baseline (the attached UI folder)
- ~42 Stitch mockups (screen.png + code.html), design system "Obsidian & Champagne" (DESIGN.md), font Manrope only, dark canvas #121316, light and true-black themes, Material Symbols Rounded.
- RULES.md and SCREEN_MAP.md map each mockup to a screen.
- Mockup numbers are placeholders; never copy them.
- Ignore mock artifacts: fake status bar, avatar icon, £ sign (always EGP or the account's currency), Breakdown/Analytics tabs, "Auto-debit active", any AI-insight text, "Allocating … next payday".

## Screens that exist in the app but have NO mockup
Welcome/first launch, backup passphrase, Data sources, Quick entry, About/logs, Zakat, Import from Wallet/Mizan, Export (CSV/XLSX/PDF), Trash, Inbox (SMS + voice drafts), Voice review, Add holding, Add repayment, Fix balance, Budget "what it was spent on", Goal detail, HyperOS battery guide, Security sub-screen (hide amounts, secure screen), SMS restricted-settings guide. NEW since the mockups (see below): Cash/Bank/Card tracker page, Link Investment record to lot, Other currencies (Wealth), After inflation (Wealth).

## What changed or was added AFTER the mockups (the new design must include these)

### App-wide patterns
- Fixed bottom action bar on Entry and every form: Save (+ "Save and add another" where used) and Cancel/Discard are always visible, never scrolled away, also at 1.3x font. Destructive actions (e.g. Delete debt) are a separate outlined red button, clearly apart from Save.
- Hide amounts covers everything: input fields are masked, chips, previews, chart readouts and lot chips show no amounts.
- Inline errors with Save disabled for invalid amounts (e.g. "1,5" is rejected; comma is only a thousands separator; extra decimals are rejected).
- Undo snackbars: after edit ("Record updated · Undo"), delete, unlink.
- Rate/price age + source + stale tag wherever FX rates or prices are shown; "No rate" badge for a foreign balance with no known rate (it's excluded from EGP totals).
- States on every screen: loading (skeleton), empty (one call to action), error with retry (a shared pattern is still missing in the app), populated, stale/offline.

### Entry (add/edit record)
- 4 kinds: Expense, Income, Transfer, Investment (the mockup shows only 3).
- "Paid with" (Cash / Debit / Credit) is separate from the account.
- Visible "Amount or calculation" text field (typing, pasting, = for calculator result) in addition to the keypad.
- Account and currency chips scroll horizontally; category sheet opens fully expanded.
- Transfer: optional fee + "Amount received" (market suggestion when blank).
- Split income: shows an error if the split is invalid (never silently posts to one account).
- Templates switch the currency when applied.
- Discard changes dialog when leaving an edited form.
- Locked cases: debt records keep their kind/debt/currency (locked fields + note "change it from the debt screen"); records linked to a gold/investment lot can't be edited here ("Unlink first").

### Home
- Cash balance trend; upcoming list (planned payments + debts) sorted by due date; account cards with per-currency buckets.

### Accounts
- Per-currency buckets; "Include in Cash/Bank reconciliation" toggle; credit card fields; Pay card = a real transfer from one Cash or Bank account to the card.

### Stats
- New Cash / Bank / Card owed tracker page with "Unallocated", "Move between cash and bank", "Pay card".
- Previous-period comparison aligned by day; chart point inspection (long-press/drag) that doesn't block page scrolling; rolls over at midnight.
- Reports page with share-as-image per card; Outlook (no assumed income; debts owed to me are excluded unless the labelled assumption toggle is on).

### Wealth
- "Holdings gain/loss · all holdings" card (the old net-worth change/trend figure was removed).
- "After inflation" view: real return using Egypt CPI (Investment-account cash + priced holdings only), with CPI source/age.
- "Other currencies" section per account: local balance, EGP value, avg/high/low, rate change %, rate history chart, rate date/source/stale.
- Gold coins valued per coin (not per gram).

### Assets (gold, stocks, funds)
- Buy/Sell has a "Paid with" selector (Cash/Bank/Card).
- Lots list; link Investment records to an existing lot (single or batch), Unlink with confirm + Undo.

### Debts
- "Remind" button on each active debt card next to "Add repayment".
- Delete asks: "Delete debt and records" or "Delete debt, keep records" (+ Undo); restoring from Trash brings back the debt and its records together.
- Status Active ↔ Closed; deleted debts never show under Upcoming.

### Plan
- Budgets: rollover (none/under/over/both), alerts at 80%/100% match the card's effective limit; weekly budgets follow the week-start setting.
- Planned payments: Mark paid / Skip / Snooze; note that they never post automatically; planned transfers must be in one currency (inline error otherwise); deleting the paid record makes it due again.
- Goals: allocation % per source, "incomplete" flag when a value has no rate.

### Records / Trash / Record detail
- Day headers scroll with their rows; filters; period selector.
- Trash hides edit history (the old version of an edited record).
- Record detail: Edit, Duplicate (blocked for debt/lot-linked records with a message), lot chip + Unlink for linked Investment records.

### Inbox
- SMS drafts (Banque Misr and HSBC only) and voice drafts; an SMS whose amount couldn't be read shows "Amount not read" with no Confirm (Edit opens Entry with a blank amount).

### Settings / More
- Trash, encrypted Backup (create/share/restore), Import (Wallet CSV / Mizan; all-or-nothing, with a list of rejected rows + reasons), Export, Zakat, Currencies & rates (pin/refresh), Categories & labels, Templates, Security (biometric lock, hide amounts, secure screen), Notifications/quiet hours, Data sources (gold price, CPI), Quick entry, About.

## Rules the new UI must keep
- Every amount through one AmountText: Western digits, the currency's real decimals, EGP prefix, tabular figures; expense coral with minus, income teal with plus, transfer blue-gray no sign, investment violet "Invested"; never color alone.
- English string resources; Arabic user text renders RTL.
- 48dp touch targets, TalkBack labels on icons and charts, survives 1.3x font.
- Native Compose only (no WebView), no fake data, no invented insights.
- Don't change money rules, ledger behaviour or the database; if a design needs something the app doesn't have, flag it instead of faking it.
