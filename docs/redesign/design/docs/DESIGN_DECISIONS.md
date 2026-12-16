# Design decisions (redesign vs the first Stitch mockups)

The redesign keeps the Obsidian & Champagne style and fixes the UX. Where it differs from the Stitch mockups in `docs/source/SCREEN_MAP.md`, follow the redesign. Everything in `RULES.md` and `CHANGES_SINCE_MOCKUPS.md` still applies.

## App-wide
- Text is designed at normal size. Test every screen at 1.3x: rows may wrap, nothing may be clipped, and the action bar stays visible.
- Dark is the default, with light and true black as options.
- The bottom nav is Home · Records · Stats · Plan · Wealth, with an add button floating above it on tab screens.
- Every form has a fixed bottom action bar. Delete is never next to Save without being styled as danger.
- Amounts are always `AmountText`; Hide amounts masks all of them.

## Home
The order is:
1. Net worth hero (cash balance 30-day line, dashed line for last month, rate age).
2. "Needs attention" (Inbox drafts, uncategorized records).
3. Accounts row (per-currency tags).
4. This month beam.
5. Upcoming (planned payments, debts and card due dates, sorted by date).
6. Recent.

## Entry (add/edit record)
- **Kinds:** a segmented control with 4 kinds (Expense, Income, Transfer, Investment); the selected kind is coloured.
- **Amount:** the big amount sits on top, with the "Amount or calculation" field and a currency button under it.
- **Order:** Account chips (they scroll), then Paid with (Cash / Debit / Credit), then the Category picker (a full-height sheet).
- **Chips:** date, "Note, payee, labels" (opens a sheet) and Receipt are compact chips.
- **Keypad:** it sits under the fields, above the fixed bar (Save / Save and add another). Templates is in the top bar.
- **Income:** "Into" account, Source, and a split preview that opens the split sheet. An invalid split shows an error and can't be used.
- **Transfer:** From and To pickers with a swap button, "Amount received" (with a market suggestion), a fee, and the rate with its age.
- **Investment:** from-account, Paid with, holding, quantity and fee, with a note that it is recorded as Invested.
- **Locked cases:** debt records lock kind, debt and currency, with a note. Records linked to a lot disable Edit and Duplicate and show "Linked to lot · Unlink".
- **Discard changes:** a dialog when you leave an edited form.

## Records
- Search sits on top, then a period stepper with a calendar button, then filter chips (Filters count, Inbox count, account, kind, status).
- Day headers show the day's net.
- The filters and period pickers are sheets.
- Record detail: the header, a list of tappable fields, receipts, and a fixed bar with Delete (danger) and Edit, plus Duplicate above.

## Stats
- Tabs: Cash flow · Spending · Balance · **Cash & bank** (new tracker) · Outlook · Reports.
- Every card asks its question ("Am I spending less than I earn?") and has a share-as-image button.
- Cash & bank shows Cash, Bank, Card owed and Unallocated, the accounts in the tracker, and Move cash ↔ bank and Pay card.
- Outlook assumes no income; "Count debts owed to me" is a labelled assumption switch.

## Plan
- One segmented control: Budgets · Planned · Goals · Debts.
- **Budgets:** a total card with a pace marker. Each budget shows a status line (over, pace warning, on track) and "What it was spent on".
- **Planned:** Overdue, Next 7 days and Later; each item has Snooze, Skip and Mark paid, and a note that nothing posts by itself.
- **Goals:** progress, ETA, and an "Incomplete" warning when a source has no rate or price. Goal detail shows the needed monthly amount.
- **Debts:** owed and owe totals. Each debt has progress, its due date (overdue in coral), Remind and Add repayment. Delete asks: keep the records or delete them.

## Wealth
- **Hero:** net worth (cash and holdings) with price age.
- **Gain or loss:** holdings gain or loss for all holdings, with a link to After inflation.
- **Allocation:** a donut chart.
- **Holdings:** filtered by type, with "Update prices".
- **Other currencies:** each balance in EGP, or a "No rate" pill.
- **Holding detail:** value per coin, price age, Update price and Sell, and lots with "Link records".

## More and Settings
- More holds: Tools (Zakat, Inbox), Your data (Import, Export, Backup, Trash), and App (Settings, About).
- Settings holds: Money, Entry, Privacy and safety, and Look.
- Zakat says "Nothing due" when you're below nisab, and shows what 2.5% would be.
- Import is all-or-nothing, with rejected rows and their reasons, and the Import button disabled.

## Simplifications made
- The date, note, payee, labels and receipt rows on Entry became compact chips.
- Plan uses one tab control instead of two levels.
- The Home "Needs attention" list collects drafts and uncategorized records in one place instead of separate banners.
