# Design/backend gaps

Each open row names a reason and a target: **Phase 2** (the next build phase) or **Later** (not scheduled). Closed rows stay for one release in "Closed in Step 5".

## Open

| Design element | Backend state | Reason | Target |
| --- | --- | --- | --- |
| Investment asset buy from Wallet import | The preview classifies it; the write flow is absent | Needs a real Wallet sample with asset rows before the format can be trusted | Later |
| Offline/error/skeleton variants | Loading, empty and stale-price states exist; several Room observers have no retry UI | Needs one shared error/retry pattern, not per-screen patches | Phase 2 |
| V2 Stats error/offline variants | Flows supply loading and values; the reports do not show Room flow errors | Same shared pattern as the row above | Phase 2 |
| Records scroll performance | API 37 Pixel_7_Pro AVD, 5,000 records, repeated flings: p50 38 ms, p95 77 ms, 40.11% janky frames | Emulator numbers are not a device result; not accepted at 60 Hz | Phase 2, on a phone (`PHONE_CHECKLIST.md`) |
| Stats 50k / 500 ms screen budget | A domain benchmark covers 50k aggregation; UI tests cover values only | Render latency can only be judged on a phone | Phase 2, on a phone |
| Wealth cold first open | Emulator only (Pixel_7_Pro AVD, 20,000 records, two runs each, cold = first open in a fresh process). Before: content in 1,025 and 980 ms, 28 and 40 main-thread gaps over 100 ms, longest 215 and 229 ms. After: 702 and 747 ms, 14 and 18 gaps, longest 179 and 212 ms. Warm opens are unchanged within noise (570-770 ms, 1-11 gaps) | The calculation is now off the main thread, indexed and cancellable; the remaining stalls are probably Compose rendering of the screen, not investigated. Emulator numbers are not a phone result | Phase 2, on a phone |
| One view model per screen (SPEC 3.1) | Only Wealth has one; other screens calculate in composables | A large refactor that should not ride along with fixes | Phase 2 |
| Hand-formatted amounts | Fixed 2 decimals and no Hide amounts: `V2StatsScreen.kt:1163` (`amount`), `V2SplitSetupScreen.kt:71`, `V2TemplatesSettings.kt:165`, chart readouts (`MzCharts.kt` `compactMoney`, `chartExactMoney`); the widget keeps its own mask | Template fixed amounts and chart readouts predate `AmountText`; a Hide amounts leak is a privacy gap | Phase 2 |
| Currency decimals from fixed lists | `SmsParser.kt`, `VoiceParser.kt`, `VoiceDraftPoster.kt`, `MizanImport.kt`, `WalletCsvImporter.kt` use KWD 3, JPY 0, else 2, not the currencies table | Correct for the seeded currencies; wrong only for a currency added later | Phase 2 |
| Loose number reading | Import quantity and unit price (`MizanImport.kt`) and onboarding percentages (`OnboardingSetup.kt`) use `toBigDecimal` | They are quantities and percentages, not money; a strict reader needs its own rules | Phase 2 |
| Wallet float artifacts | A value such as `1047.6099999999999` is rejected and blocks the whole import | Owner decision pending: round, or ask the user | Phase 2 |
| Amount typing hint | "1," and "1,00" show a grouping error while the number is still being typed | Cosmetic | Later |
| Reports guide thresholds | No investing target or DTI ceiling is stored | Shows the documented 15% and 35% markers until preferences exist | Later |
| P9 Plan, account and Stats visuals | Calculations and screens are tested | Visual check, alert delivery, TalkBack and phone install need a physical phone | Phase 2, on a phone |
| Google Drive backup | Setup information only; no uploader or OAuth client | Needs your Google Cloud project (`docs/BLOCKERS.md`) | Later |
| Stocks and funds prices | Manual only | Research 2026-12-17 (search snippets, not verified against terms): no official free EGX API, no public Thndr API; options are a licensed vendor key (Oanor EGX API, free tier reported as 100 calls a month, paid from about 24 EUR a month), unofficial Yahoo `.CA` daily bars or TradingView scanner data (can break, terms unclear). The owner picks one before any network code. | Later |
| Known test issue: `lock_gate_hides_real_home_and_a_new_process_starts_locked` | `P15JourneysInstrumentedTest` closes its private `P15RoomFixture` database when the test ends while the real Home screen is still collecting from it. Seen once in a full run as "connection pool has been closed"; it passes alone. Under memory pressure a few other waits time out the same way (`wealth_lists_each_account_currency_bucket`, `remaining_routes_open_on_the_real_repository_without_mutation`), each seen once and not reproduced | Test teardown race, not an app defect; fix by leaving composition before closing the fixture | Later |
| Baseline profile | Curated, not generated or measured on a device | Needs a macrobenchmark on a phone | Phase 2 |
| Screenshot capture in headless emulator runs | Tests that save a screenshot with `captureToImage` (6 files under `androidTest/.../ui/v2`) were reported to fail with a PixelCopy error when the emulator runs without a window | Emulator limit, not an app bug. The Step 5 full run used a windowed emulator and did not reproduce it, so the failing tests were not identified, and no skip rule was added | Phase 2 |
| Bank notification capture | `BankNotificationListener` is switched off and its Settings toggle removed | Needs the banking apps' package names so it does not read every app's notifications | Later |
| Import asset-buy total | `MizanImport` takes an ASSET_BUY `amount` as given even when it differs from quantity × unit price + fee | Needs a decision on how strict an import should be | Phase 2 |
| XLSX import details | Error line numbers can drift after blank rows; date cells stored as Excel serial numbers are rejected as unreadable | Cosmetic and a format decision | Later |
| Zakat and excluded accounts | Cash from accounts excluded from totals still counts toward Zakat | SPEC says all buckets; owner decision confirmed | Later |

## Closed in Step 5

- Entry messages, import row errors and the other hard-coded English text are string resources; raw exception messages no longer reach the screen.
- Delete debt is a separate destructive-style button, apart from Save and Cancel.
- Record detail edit/duplicate, templates, More hub, period selector, account detail, New/Edit account, budget breakdown, goal detail, Stats Outlook and Reports, Zakat aggregation: implemented, with only the phone checks above.
- Hidden on purpose (the designs were mock-only or forbidden by RULES): credit auto-debit, AI insight copy, avatar, status bars, pound glyph, chart Breakdown/Analytics tabs, the next-payday allocation card.

## Closed in Phase 2, Area 1

| Design element | Resolution |
| --- | --- |
| Record edits left a restorable copy in Trash | The original of an edit is hidden edit history; Undo right after the edit brings it back |
| A currency with no rate counted 1:1 | Excluded from EGP totals and shown with "No rate" |
| Planned transfers across currencies | Refused in the form and the repository; existing ones are left unchanged and listed in the Area 1 report |

## Release decisions (P15)

- The old UI, interface preference and route browser are gone; a stale saved path offers Return Home. Domain and ledger semantics are unchanged.
- No live backend or financial value is simulated. The P15 layout matrix covers dark phone, light landscape and true-black tablet at 1.3x text as a rendering and crash gate, not a phone acceptance.
