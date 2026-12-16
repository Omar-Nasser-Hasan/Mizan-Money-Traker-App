# Mizan new interface: instructions for Claude Code

Mizan is a private, local-first Android money app (Kotlin, Jetpack Compose, Material 3). The approved redesign is in `design/`. Build the new interface to match it, on top of the existing data layer.

## Read these first, in this order
1. `design/README.md`: what's in the folder and how to read a screen.
2. `design/docs/source/RULES.md` and `design/docs/source/CHANGES_SINCE_MOCKUPS.md`: the app's own rules and what changed after the first mockups. They still apply.
3. `design/docs/DESIGN_DECISIONS.md`: what the redesign changes and why. Where it differs from the old Stitch mockups, **the redesign wins**.
4. `design/SCREENS.md` (or `screens.json`): every screen, its section and where each tap goes.
5. `design/docs/COMPONENTS.md`: shared composables to build first, with exact sizes.
6. `design/docs/BUILD_PLAN.md`: order of work and the definition of done.

## Source of truth, per question
| Question | Look at |
| --- | --- |
| What it looks like | `design/screens/dark/<Id>.png` (default) and `design/screens/light/<Id>.png`. 2x: 780 px wide = 390 dp. |
| Exact size, spacing, colour, copy, icon name | `design/html/<Id>.dc.html`. Inline styles use the tokens: `var(--card)` → `Mizan.colors.card`, `font-size:15px` → 15.sp, `padding:16px` → 16.dp. Icons are inline SVG of Material Symbols Rounded; the icon name is the one in `COMPONENTS.md` / the path's file name. |
| Token values | `design/compose/*.kt` (ready to copy) and `design/tokens/tokens.json`. |
| Behaviour, money rules, data | The existing code, `RULES.md`, `CHANGES_SINCE_MOCKUPS.md`, `GAPS.md`. |

## Hard rules
- **Never change money rules, ledger behaviour or the database schema** for the UI. If a screen needs data that doesn't exist, hide the element and add it to `docs/ui/GAPS.md`.
- **No fake data.** Every figure in the designs is a sample. Bind to real ViewModels and repositories.
- **Theme only.** No hard-coded colours, sizes or fonts in composables: use `MizanTheme`, `Mizan.colors`, `MizanType`, `MizanSpace`, `MizanShape`.
- **One `AmountText`** for every amount: Western digits, the currency's real decimals, the currency code before the amount in smaller type, tabular figures, LTR. Expense in coral with "−", income in teal with "+", transfer in blue-gray with no sign, investment in violet with an "Invested" tag. Never use colour alone. It respects **Hide amounts** ("EGP ••••") everywhere: fields, chips, charts and lot chips included.
- **Fixed bottom action bar** on Entry and every form: the primary action, plus "Save and add another" or Cancel, always visible, even at 1.3x text. Destructive actions are a separate outlined red button.
- **Every screen has these states:** loading (a skeleton shaped like the page), empty (one call to action), error with retry, populated, and stale or offline wherever rates or prices appear. A rate or price always shows its age and source.
- **Dark is the default theme.** Light and True black must work too (True black only changes the surfaces).
- **48 dp touch targets.** TalkBack labels on icons and charts. Arabic user text renders right-to-left. Layouts must survive 1.3x font scale.
- **Native Compose only:** no WebView, and never paste the HTML.
- **Don't redesign.** If something looks wrong or a state is missing, ask, or leave a `// DESIGN-QUESTION:` note.

## Working style
- Build the theme and shared composables before any screen.
- For each screen:
  1. Open the dark PNG, the light PNG and the HTML.
  2. Build it.
  3. Run it on a phone or emulator in dark and light.
  4. Compare it side by side with the PNGs.
  5. Save screenshots to `docs/ui/shots/`.
- Make small commits, one per screen, with CI green.
