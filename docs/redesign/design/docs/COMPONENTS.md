# Shared composables: build these first

Values are dp/sp and the tokens from `compose/`. Each one must work in dark, light and true black, and with Hide amounts on.

| Composable | Spec | Seen on |
| --- | --- | --- |
| **AmountText** | Currency code (62% size, 600 weight, 75% opacity) + sign + whole part + decimals at 62% opacity. Tabular, LTR, no wrap. The kind sets the colour and sign: expense `−` coral, income `+` teal, transfer no sign, blue-gray, investment violet plus an `InvestedTag`. Hidden: "EGP ••••" in `dim`. Sizes: 40 (entry), 36 (hero), 28–32 (detail), 17, 15 (rows), 13, 12.5. | everywhere |
| **ScreenTopBar** | 64 tall, title in `screenTitle` at the left (20 inset), 44 icon buttons on the right (Hide amounts, Settings). | tab roots |
| **BackBar / CloseBar** | 60 tall: 44 back or close button + `barTitle` + optional trailing action. | sub-screens, forms |
| **MizanBottomNav** | 76 tall, `bg`, 1 px `line` top. 5 items: Home `account_balance_wallet`, Records `receipt_long`, Stats `monitoring`, Plan `pie_chart`, Wealth `savings`. The active item has a filled icon in a 56×30 pill (primary at 18%), with the label in `accentText` at weight 700. | tab roots |
| **AddFab** | 60×60, radius 20, `primary`, add icon 30, 20 from the right edge, 16 above the nav. | tab roots |
| **FormActionBar** | Fixed bottom bar: `bg`, 1 px `line` top, padding 12/20/20. A row with a secondary button (ghost) and a primary button (flex). It can stack an extra line above, such as "Duplicate record". | every form, Entry, details |
| **Buttons** | Pill, min 52 tall, horizontal padding 20, `button` style. Kinds: primary (`primary` fill), secondary (`raised` with `line2` border), ghost (transparent with `line2` border), danger (transparent with `expense` border and text), text. Disabled: `raised` fill with `dim` text. | |
| **MizanCard** | `card` fill, 1 px `line` border, radius 20, padding 16 (hero 20), gap 12. | everywhere |
| **ListCard + ListRow** | A card with no padding. Row: min 56, padding 10×16, leading `IconTile`, title `rowTitle`, sub `sub` (one line, ellipsis), trailing amount, value, switch or chevron; 1 px `line` divider except on the last row. | lists |
| **IconTile** | 36 square (32 in pickers, 48–64 in heroes), radius 10, colour at 16% background, icon 20 in that colour. | rows |
| **ChipRow / FilterChip** | Pill, min 36 (touch 48), padding 0×14, 1 px `line2` border, `chip` text, optional leading icon 18 or an 8 dp colour dot. Selected: `primary` fill and `onPrimary` text. One row scrolls sideways past the right edge (accounts, currencies). | Entry, filters |
| **Segmented** | Pill track (`card` with `line` border, padding 4). The selected segment is `hi` with `text`; the rest are `dim`. Height 36–40. The Entry kind control colours the selected label by kind. | |
| **Tabs** | Text tabs, 44 tall, 2 dp `primary` underline on the active one, scrollable (Stats has 6). | Stats |
| **SectionHeader** | `section` title + trailing `TextLink` ("See all", "Add account"). | Home, Wealth |
| **CapsLabel** | `labelCaps`, uppercase, `dim`. | form groups |
| **Field** | Label (12.5, 600, `dim`) above a box: min 52, radius 14, 1 px `line2` border, `card` fill, leading icon 20. Hint below. Error: `expense` border and an error line with an icon. Save stays disabled while there's an error. | forms |
| **AmountInput** | The big `AmountText` (kind colour) above an "Amount or calculation" field (typing, pasting, `=`), with a currency button inside the field. | Entry |
| **Keypad** | 4×4 grid, gap 8: digits on `raised`, operators on `hi` in `accentText`, keys min 50, radius 14, `keypad` text, backspace icon. | Entry |
| **PickerRow** | Min 52, radius 14, `card` with `line`: tile 32, a small label, the value (600), a dropdown chevron. | Category, Source, From/To |
| **Toggle** | 46×28 track (`primary` on, `hi` off), 20 thumb. Use M3 Switch restyled. | settings |
| **ProgressBar** | Track `raised`, height 6–8, pill; optional 2 dp pace marker in `text` at 70%. Over budget = `expense`, warning = `warning`, on track = `income`. | budgets, goals, debts |
| **Charts** | Line with a soft area fill (primary 10%) and a dashed `dim` comparison line; grouped income/expense bars; donut (stroke 16–22, gap 3 between segments, total in the centre). Long-press or drag to inspect without blocking page scroll. Every chart has a TalkBack description. | Home, Stats, Wealth |
| **Legend row** | 10 dp swatch, name, percentage in `dim`, amount. | Spending, Wealth |
| **NoteBox** | `raised`, radius 14, padding 12×14, icon 18 + 13 sp text. Variants: info (`dim` icon), warning (`warning` icon), lock (locked fields). | |
| **StaleBadge** | Schedule icon + "26 h old · source" in `warning` (stale) or `dim` (fresh). **NoRatePill** is a `warning` pill reading "No rate". | rates, prices |
| **StatusPill / Tag** | Pill at 16% of its colour (Cleared, Amount not read), or a small uppercase tag on `raised` (EGP, INVESTED). | |
| **BottomSheet** | `card`, top radius 28, 36×4 handle, title `sheetTitle` + optional sub + close button; content padding 20; `scrim` behind. Category opens fully expanded. | |
| **ConfirmDialog** | `raised`, radius 28, padding 24, title 20, body `dim`, stacked full-width actions (destructive = danger). | Discard, Delete debt |
| **UndoSnackbar** | Inverted (`text` background, `bg` text), radius 14, 96 above the bottom, Undo underlined. | edits, deletes, unlink |
| **EmptyState** | Tile 64 (`accentText`), title 18, one line `dim`, one action. | |
| **Skeleton** | Blocks in `skeleton` colour shaped like the real layout (hero, rows, account cards). | loading |
| **AccountCard** | 160×136, radius 20: tile + currency tags, name, type, `AmountText` 14. Scrolls sideways; there's an "Add account" link in the header. | Home |
| **MonthBeam** | Expense and income amounts, an 8 dp beam (expense coral at left, income teal at right), then Net. | Home |

Icon names used (Material Symbols Rounded, weight 300): account_balance, account_balance_wallet, add, arrow_back, star_shine (Fun), backspace, cloud_upload, balance, battery_alert, bedtime, bolt, bookmarks, calendar_month, calendar_view_week, category, check, check_circle, chevron_left, chevron_right, close, cloud_off, content_copy, credit_card, currency_exchange, dark_mode, database, delete, moped, description, diamond, directions_bus, directions_car, download, drag_indicator, edit, edit_note, error, event, event_upcoming, keyboard_arrow_up/down, favorite, fingerprint, flight, gavel, handshake, help, home, info, inventory_2, ios_share, link, local_cafe, local_gas_station, grocery, local_taxi, lock, mark_email_unread, mic, monitoring, more_vert, notes, notifications, notifications_active, open_in_new, payments, person, photo_camera, pie_chart, keep, query_stats, receipt, receipt_long, restaurant, savings, schedule, school, search, search_off, settings, share, shopping_bag, show_chart, mobile_2, sms, sports_esports, storefront, subscriptions, swap_vert, sync, sync_alt, timer, toll, trending_up, tune, upload, view_in_ar, visibility, visibility_off, warning, wifi, work.
