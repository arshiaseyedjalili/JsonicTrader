# Jsonic Trader — Nothing OS Point-and-Line Design System

> **Source Modules:** [`Color.kt`](../app/src/main/java/com/example/ui/theme/Color.kt) · [`Type.kt`](../app/src/main/java/com/example/ui/theme/Type.kt) · [`Theme.kt`](../app/src/main/java/com/example/ui/theme/Theme.kt) · [`PixelNeonComponents.kt`](../app/src/main/java/com/example/ui/components/PixelNeonComponents.kt) · [`EfpInteractiveChart.kt`](../app/src/main/java/com/example/ui/components/EfpInteractiveChart.kt)

![Nothing OS Point-and-Line Design System](assets/artwork-design-system.png)

---

## 1. Visual Philosophy

Jsonic Trader replaces conventional cluttered crypto UIs and retro pixel art with a surgical **Nothing OS Point-and-Line / Node-and-Edge** aesthetic engineered for OLED clarity, rapid signal triage, and high-frequency numerical readability:

- **Zero chunky pixel fonts or off-palette rainbow accents** — every surface, chart, and badge adheres strictly to 5 deliberate chromatic tone groups.
- **Generative Constellation Geometry** — interconnected circular vertex nodes, 1px dotted squircle rims, tiny corner crosshair (`+`) markers, micro-dot matrices, and triangulated neural PRZ meshes.
- **Zero-Allocation Compose Rendering** — all strokes, dashed `PathEffect`s, coordinate arrays, and text paints are pre-allocated inside `drawWithCache` / `remember` blocks.

---

## 2. Strict 5-Tone Color Architecture

| Tone Group | Token(s) | Hex | Semantic Role |
| :--- | :--- | :--- | :--- |
| **1. Base Dark** | `NothingBlack`, `NothingCharcoal`, `NothingSurface`, `NothingElevated` | `#000000`, `#0D0D0D`, `#141414`, `#1B1B1B` | Pure OLED void canvas, dark frosted squircle containers, recessed chart & telemetry beds |
| **2. Pure White** | `NothingWhite` | `#FFFFFF` | Primary pair titles, prices, active filter solid capsule (`ALL`), entry line (`ENT`), constellation nodes |
| **3. Silver-Grey** | `NothingSilver`, `NothingGrey`, `NothingMuted`, `NothingBorder` | `#CCCCCC`, `#888888`, `#5A5A5A`, `#2B2B2B` | Secondary telemetry, dotted coordinate grids, inactive navigation items, PRZ secondary ratios |
| **4. Signal Green** | `NothingGreen`, `NothingGreenBright`, `NothingGreenMid`, `NothingGreenDeep` | `#00FF66`, `#2EE575`, `#10B981`, `#0E4424` | `LONG` badges, bullish OHLC nodes, Buy volume dot matrix, `TP1/TP2` targets, biometric active rings, active bottom tab |
| **5. Signal Red** | `NothingRed`, `NothingRedMid`, `NothingRedDark`, `NothingRedDeep` | `#FF2A2A`, `#E53E3E`, `#C81E1E`, `#5A1414` | `SHORT` badges, bearish OHLC nodes, Sell volume dot matrix, `SL1`/`INV` floors, live `BINANCE LIVE` pill |

---

## 3. Core Custom Compose Primitives

| Component | File | Visual & Performance Specification |
| :--- | :--- | :--- |
| `NeuralBotConstellationAvatar` | `PixelNeonComponents.kt` | 33 normalized constellation vertices + 56 geometric edges + 4-dot glowing pulsing eyes driven by `BotMood` (`SCAN`, `BULL`, `BEAR`). |
| `PixelPanel` | `PixelNeonComponents.kt` | Frosted `#0D0D0D` squircle (`14.dp` radius), `1dp` dashed border, 4 corner `+` crosshairs, optional glowing active border & directional signal rail. |
| `PixelButton` | `PixelNeonComponents.kt` | Pill capsule (`>= 48dp` height) with dashed rim and glowing left/right constellation node accents. |
| `PixelChip` | `PixelNeonComponents.kt` | `48dp` accessible capsule filter chip supporting `solidWhenSelected = true` (solid `#FFFFFF` with `#000000` text for `ALL`). |
| `PixelScoreBar` & `LegPowerDualBar` | `PixelNeonComponents.kt` | Pure micro-dot matrix bars encoding `0–100` EFP scores and opposing `BUY` (green) vs `SELL` (red) Leg Power telemetry. |
| `IsolatedCandleCountdownBar` | `PixelNeonComponents.kt` | Self-contained 1-second 4H candle-close dotted progress bar (`4H CLOSE ••••••• 02:02:56`) isolating 1Hz recomposition from parent lists & charts. |
| `EfpInteractiveChart` | `EfpInteractiveChart.kt` | 8-layer pinch-zoom/pan candlestick + OHLC node dot chart with `[0]..[5*]` wave constellation, triangulated PRZ neural mesh, collision-avoided right-axis `TP3/TP2/TP1/ENT/SL1/INV` pills, and synchronized dot-and-line `RSI(14)`. |
| `NothingPointLineBottomBar` | `MainActivity.kt` | Pure `#000000` bar with 1px dotted top rule and glowing `#00FF66` constellation indicator dot above the active tab (`SCANNER`, `POSITIONS`, `ACTIVE LAB`, `CONFIG`). |

---

## 4. Typography & Accessibility Standards

- **Display & Headings**: `Space Grotesk` (`displayLarge` 32sp bold, `headlineSmall` 18sp bold) for crisp Nothing OS geometric presence.
- **Telemetry, Prices, Ratios & Badges**: `JetBrains Mono` with `fontFeatureSettings = "tnum"` (tabular numerals) eliminating horizontal jitter on live 15-second price ticks and 1-second candle countdowns.
- **Touch Accessibility**: All interactive controls enforce `defaultMinSize(minHeight = 48.dp)` and semantic `contentDescription` / `testTag` attributes.
