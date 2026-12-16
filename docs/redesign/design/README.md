# design/: Mizan redesign handoff

```
design/
├── README.md              this file
├── SCREENS.md             screen map by section: id · screen · where taps go
├── screens.json           the same, machine-readable
├── screens/dark/<Id>.png  every screen, dark (default), 2x, full scroll height
├── screens/light/<Id>.png the same screens in light
├── html/<Id>.dc.html      exact source of each dark screen (<Id>Light.dc.html = light)
├── tokens/tokens.json     colours (dark, light, true black), account palette, radius, spacing
├── tokens/DESIGN.md       the original Obsidian & Champagne token sheet
├── compose/               MizanColors.kt, MizanType.kt, MizanDimens.kt, MizanTheme.kt (copy into app/…/ui/v2/theme)
├── fonts/                 Manrope 400/500/600/700 .ttf (Latin) → app/src/main/res/font/
└── docs/
    ├── DESIGN_DECISIONS.md what the redesign changes, and why
    ├── COMPONENTS.md       shared composables with exact specs
    ├── BUILD_PLAN.md       build order and definition of done
    └── source/             RULES.md, SCREEN_MAP.md, GAPS.md, CHANGES_SINCE_MOCKUPS.md (from the app repo)
```

## Opening the HTML
The screen files load a small runtime, `support.js`. To open them:

```
cd design/html && python3 -m http.server 8000
# open http://localhost:8000/Home.dc.html
```

Links between screens work, so you can click through the flows. Manrope loads from Google Fonts when you're online.

## Reading a screen
- Each screen is a 390-wide frame (`<div class="mz dark" data-screen="Home" …>`). `class="mz light"` is the light version.
- Colours are CSS variables named like the Kotlin tokens:

  | CSS | Kotlin |
  | --- | --- |
  | `--bg` | `bg` |
  | `--card` | `card` |
  | `--raised` | `raised` |
  | `--hi` | `hi` |
  | `--line` | `line` |
  | `--line2` | `line2` |
  | `--text` | `text` |
  | `--dim` | `dim` |
  | `--pri` | `primary` |
  | `--onpri` | `onPrimary` |
  | `--acc` | `accentText` |
  | `--inc` | `income` |
  | `--exp` | `expense` |
  | `--trf` | `transfer` |
  | `--inv` | `investment` |
  | `--warn` | `warning` |
  | `--sk` | `skeleton` |

  `color-mix(… 16%, transparent)` is `color.copy(alpha = 0.16f)`.
- Sizes are px = dp, and font px = sp.
- All numbers, names and dates are samples.
