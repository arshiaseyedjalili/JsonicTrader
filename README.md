<div align="center">

![Jsonic Trader — 4H Canonical Elliott Wave Neural Engine](docs/assets/banner-hero.png)

# Jsonic Trader

**4H Canonical Elliott Wave · Non-Repainting `SignalLock` · Dual-Scale Fibonacci PRZ · Zoom-Independent Leg Power ($X = D \times S$)**  
*Institutional Polyglot Quant Platform: **Kotlin/Jetpack Compose** Android App · **C++17** Native Engine · **Python 3.12** Research Suite · **TypeScript** Telemetry Companion*

[![Version](https://img.shields.io/badge/BUILD-V3.10.0-00FF66?style=for-the-badge&labelColor=0D0D0D)](CHANGELOG.md)
[![Stack](https://img.shields.io/badge/POLYGLOT-KOTLIN%20%7C%20C%2B%2B17%20%7C%20PYTHON%20%7C%20TS-FFFFFF?style=for-the-badge&labelColor=0D0D0D)](docs/ARCHITECTURE.md)
[![Timeframe](https://img.shields.io/badge/SCANNER-4H%20EXCLUSIVE-00FF66?style=for-the-badge&labelColor=0D0D0D)](docs/STRATEGY_WHITEPAPER.md)
[![Feed](https://img.shields.io/badge/MARKET%20DATA-BINANCE%20LIVE-FF2A2A?style=for-the-badge&labelColor=0D0D0D)](app/src/main/java/com/example/data/remote/MarketDataClient.kt)
[![Tests](https://img.shields.io/badge/TESTS-18%20KOTLIN%20%2B%204%20PY%20PASS-00FF66?style=for-the-badge&labelColor=0D0D0D)](app/src/test/java/com/example/EfpQuantEngineTest.kt)
[![License](https://img.shields.io/badge/LICENSE-MIT-CCCCCC?style=for-the-badge&labelColor=0D0D0D)](LICENSE)

**`DEV BY: ARSHIAAI`** · [Download Signed APK (`v3.10.0`)](https://github.com/arshiaseyedjalili/JsonicTrader/releases/latest) · [Persian Documentation (مستندات فارسی)](docs/README.fa.md) · [Quantitative Whitepaper](docs/STRATEGY_WHITEPAPER.md) · [Changelog](CHANGELOG.md) · [Security Policy](SECURITY.md)

</div>

---

<div align="center">

![Live Chart Intelligence Only — Analytical Engine Notice](docs/assets/banner-disclaimer-yellow.png)

</div>

> [!WARNING]
> **Live Analytical & Smart-Charting Engine Only — Not Financial Advice:**  
> **Jsonic Trader** strictly runs this multi-stage quantitative analytical chain **live across 4H charts** and surfaces the structurally cleanest candidates for research and smart chart intelligence. It is **not** a trade recommendation service, signal provider, or automated execution bot. Before entering any real-money trade, **you must independently double-check the live chart, market liquidity, macro news, and your own risk management.**

---

## Live Demo & Intro Video

<div align="center">

![Jsonic Trader Live Android 14 Walkthrough](docs/media/jsonic-trader-demo.gif)

**[Download / Watch Full 1080p Intro Video (`jsonic-trader-intro.mp4`)](docs/media/jsonic-trader-intro.mp4)**

</div>

---

## Real Android 14 Emulator Captures (`V3.10.0` Verified)

All screenshots below were captured live directly from the signed release build (`JsonicTrader-v3.10.0-release.apk`) running on **Android 14 (`API 34 · 1080×2400`)** connected to live **Binance Vision 4H** market feeds — verifying **zero signal repainting across consecutive live RESCANs**, **green `LOCKED` structural snapshot badges**, and **bounded structural `SL1` (`-6.08%`) & `R:R 1:2.20` on `NEAR/USDT`**:

<div align="center">

![Jsonic Trader 3-Phone Real Android 14 Showcase](docs/assets/showcase-3-phones.png)

</div>

### Full Screen-by-Screen Gallery

| 01. Email + Biometric Login | 02. 4H Live Market Scanner | 03. Wave Constellation Chart | 04. Elliott Audit & Leg Power |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/01-login-screen.png" width="195" alt="Login Screen" /> | <img src="docs/screenshots/02-scanner-4h.png" width="195" alt="4H Scanner" /> | <img src="docs/screenshots/03-wave-chart-inspector.png" width="195" alt="Wave Chart" /> | <img src="docs/screenshots/04-inspector-audit-bento.png" width="195" alt="Elliott Audit" /> |

| 05. Performance Hub & Live Pips | 06. Active Lab (4H Priority Roster) | 07. Profile, Biometrics & 4H Config |
| :---: | :---: | :---: |
| <img src="docs/screenshots/05-positions-hub.png" width="195" alt="Positions Hub" /> | <img src="docs/screenshots/06-active-lab.png" width="195" alt="Active Lab" /> | <img src="docs/screenshots/07-config-biometrics.png" width="195" alt="Config & Biometrics" /> |

---

## Why Jsonic Trader?

Most retail crypto scanners suffer from **noise-induced wave mislabeling**, **sideways corrective chop firing false impulse alerts**, **angle distortion when zooming charts**, and **single-scale linear Fibonacci blindness**. Jsonic Trader solves every one of these mathematically inside a deterministic **4H-Exclusive 6-Stage Quant Engine**:

| Feature | Implementation in Jsonic Trader `V3.10.0` |
| :--- | :--- |
| **Non-Repainting `SignalLock` (Room v6)** | Extracts structural pivots strictly from **closed 4H candles** (unclosed live wicks never shift `P0..P5`) and persists triggered `Entry / SL1 / INV / TP1–TP3` snapshots in Room SQLite v6 (`signal_locks`) until Hard Invalidation, `TP2` hit, or 72h expiry. |
| **Bounded Risk & Adaptive Pip Sizing** | `CryptoPair.effectivePipSize(livePrice)` eliminates repriced-altcoin stop distortions; structural `SL1` is tightly bounded inside `[max(1.25×ATR, 0.8%), min(3.2×ATR, 6.5%)]` with mandatory `RR1 >= 1.35` and `1D COUNTER` discipline gating (`-7 pt` unless triple-confirmed). |
| **Exclusive 4H Engine** | Zero 1H/15M scanner clutter and zero backtest bloat in production. Scans Top 20+ high-liquidity USDT pairs strictly on `4H` with automatic `1D` macro EMA20/50 alignment and internal `15m` chronological trade replay. |
| **Canonical Elliott Wave Solver** | ATR-prominence filtering ($\ge 1.05 \times \text{ATR}_{14}$) + 36-hypothesis degree-merged 6-pivot search enforcing **Law 1 (`W2` respects `P0`)**, **Law 2a (`W3` never shortest)**, **Law 2b (`W3` strictly breaks `P1`)**, and **Law 3 (Clean Non-Overlap Impulse vs Converging Ending Diagonal)**. |
| **Corrective Chop Rejection** | Mathematically identifies and blocks **Contracting Triangles (`A-B-C-D-E`)**, **Flats (`3-3-5`)**, and **ABC Zigzags (`5-3-5`)** from generating false impulse trade alerts. |
| **Dual-Scale Fib PRZ Cluster** | Combines **Linear** and **Logarithmic** Fibonacci grids (`0.236–0.886`) with `W5 = 0.618 × (P0→P3)` and `W5 = W1` equality into a tight Potential Reversal Zone centered around `P5`. |
| **Zoom-Independent Leg Power** | Calibrated 4H physics $X = D \times S$ where $S = \arctan(\Delta P_{\mathrm{pct}} / (D \cdot 2.20))$ avoids $>75^\circ$ saturation and exposes true Wave 3 vs Wave 5 exhaustion. |
| **Mid-Wave Self-Verification** | Recognizes when a coin is currently **mid-wave** (`APPROACHING_PRZ`, `AT_REVERSAL_PIVOT`, `MID_WAVE_TRIGGERED`, `EXTENDED >62%`, `INVALIDATED`), audits triggered predictions against real candles, and sorts **highest verified confidence pairs to the top**. |
| **Email Profiles + Fingerprint Auth** | Multi-user Room SQLite v5 vault (`jsonic_trader_local.db`) with 128-bit salted SHA-256 passcodes and native AndroidX `BiometricPrompt` 1-tap fingerprint unlock. |
| **Zero-API-Key Multi-Exchange Feed** | Public OHLCV failover pipeline: **Binance Vision → OKX v5 → Bybit v5 → Offline Simulator** via `ExchangeNormalizer`. |

---

## Strategy Knowledge Graph — Sources, Deductions & Importance

Every rule inside `EfpQuantEngine.kt` traces directly back to canonical market-structure literature, mathematical sensitivity proofs, and empirical 4H Binance validation. The thematic graph below shows **where each deduction comes from** and **its exact importance tier and weight** inside the engine:

![Strategy Knowledge Graph — Sources, Deductions & Importance](docs/assets/strategy-knowledge-graph.png)

| Pillar | Primary Sources | Core Engine Deduction | Importance Tier & Weight |
| :--- | :--- | :--- | :--- |
| **A. Elliott Wave Canon** | [Investopedia: Elliott Wave Theory](https://www.investopedia.com/terms/e/elliottwavetheory.asp) · Frost & Prechter · *Scribd 10.1: Corrective Rules & Characteristics* | 36-hypothesis 6-pivot solver + ATR prominence (`>= 1.05 × ATR`) enforcing Laws 1, 2a/2b, 3, Ending Diagonals, and rejecting Contracting Triangles / Flats / ABC Zigzags. | **Tier 1 — Hard Gate + 25% EFP** *(blocks 100% of illegal corrective chop)* |
| **B. Dual-Scale Fib & Log Math** | *Scribd: Elliott Wave & Fibo All-in-One* · Jensen's Inequality on geometric scaling | Projects Linear & Logarithmic `0.236–0.886` + `W5 = 0.618 × (P0→P3)` + `W5 = W1` into a tight PRZ cluster (`±2.5%`) around `P5`. | **Tier 1 — High Impact (25% EFP + PRZ/TP2)** |
| **C. Wave Force Physics** | Trigonometric velocity sensitivity ($\mathrm{d}S/\mathrm{d}v$) · 4H crypto velocity distribution | Zoom-invariant Leg Power $X = D \times S$ calibrated at $k_{4H} = 2.20$ to prevent $>75^\circ$ saturation and expose W3 vs W5 exhaustion. | **Tier 1 — Highest Score Weight (30% EFP)** |
| **D. Momentum & HTF Structure** | J. Welles Wilder (`RSI-14`, `ATR-14`) · Internal `W4→W5` trendline · 1D `EMA20/EMA50` | W3→W5 RSI divergence, internal breakout confirmation, structural `SL1` beyond `P5` (`>= 1.65 × ATR`), 1D alignment tag, and TP1 Auto-Breakeven Shield. | **Tier 2 — Confirmation & Risk Guard (20% EFP)** |
| **E. Empirical Self-Auditing** | 2,600 live 4H Binance candles · Chronological 15m replay · Mid-wave entry dynamics | 5-phase Mid-Wave Position Tracker + `PredictionAuditTracker` feeding `MULTI_KEY_COMPARATOR` confidence ranking. | **Tier 1 — Primary Ranking Authority (`#01..#20`)** |

---

## 6-Stage Quantitative Strategy & Scientific Proofs

![6-Stage Canonical Elliott Quant Engine](docs/assets/artwork-strategy-pipeline.png)

> For full derivations, edge cases, and Kotlin references, read the complete **[Quantitative Strategy Whitepaper](docs/STRATEGY_WHITEPAPER.md)**.

### Proof 01 — Preventing 4H Angular Saturation in Leg Power ($X = D \times S$)

Visual trendline angles change whenever a chart is zoomed. Jsonic Trader computes zoom-invariant leg force over bar duration $D_k = t_k - t_{k-1}$ and percentage displacement $\Delta P_{\mathrm{pct},k}$:

$$
S_k = \frac{180}{\pi} \cdot \arctan\left(\frac{\Delta P_{\mathrm{pct},k}}{D_k \cdot k_{4H}}\right), \qquad X_k = D_k \cdot S_k, \qquad \frac{\mathrm{d}S}{\mathrm{d}v} = \frac{180}{\pi} \cdot \frac{k}{k^2 + v^2}
$$

Using a naive lower-timeframe scale ($k = 0.55$) saturates $S$ at **$82.5^\circ$** on typical 4H impulse moves ($v \approx 4.17\text{ pct/bar}$), collapsing resolution. Calibrating **$k_{4H} = 2.20$** preserves **$62.2^\circ$** inside the optimal sensitivity band, delivering **2.7× to 3.5× greater angular discrimination** to catch Wave 5 exhaustion cleanly.

![Proof 01 — 4H Leg Power Slope Calibration](docs/assets/proof-slope-saturation.png)

---

### Proof 02 — Dual-Scale Fibonacci Divergence (Linear vs Logarithmic PRZ)

Across high-beta crypto swings where $P_{\text{hi}} / P_{\text{lo}} \ge 2.0$, arithmetic and geometric Fibonacci retracements diverge significantly:

$$
P_{\text{lin}}(r) = P_{\text{lo}} + r(P_{\text{hi}} - P_{\text{lo}}) \qquad \text{vs.} \qquad P_{\text{log}}(r) = P_{\text{lo}} \cdot \left(\frac{P_{\text{hi}}}{P_{\text{lo}}}\right)^r
$$

At a $2\times$ swing, Linear `0.618` lies **+5.4%** above Log `0.618`; at a $3\times$ swing, the liquidity gap widens to **+13.4%**. Jsonic Trader clusters both scales together with `W5 = 0.618 × (P0→P3)` and `W5 = W1` around `P5` (`±2.5%` tolerance) and places structural `SL1` strictly beyond `P5` (`≥ 1.65 × ATR`) so routine Wave-2 retests do not trigger premature stop-outs.

![Proof 02 — Dual-Scale Fibonacci PRZ Confluence](docs/assets/proof-dual-scale-fib.png)

---

### Proof 03 — Canonical Elliott Motive vs Corrective Discrimination

Every candidate 6-pivot count is explicitly audited into `ElliottQualityAudit` before scoring. Only true 5-wave motive structures (`CLEAN_IMPULSE`, `ENDING_DIAGONAL`, `TRUNCATED_FIFTH`) are permitted to pass `validElliott = true`; converging `Contracting Triangles`, `Flats`, and `ABC Zigzags` are mathematically rejected:

![Proof 03 — Canonical Elliott Structure Discrimination Matrix](docs/assets/proof-elliott-geometry.png)

---

### Proof 04 — Empirical Live Binance 4H Verification (2,600 Real 4H Candles)

Verified zero-lookahead via [`HistoricalCoinBacktestTest.kt`](app/src/test/java/com/example/HistoricalCoinBacktestTest.kt) across **650 live 4H candles per coin** (`2026-08-23 → 2026-12-09 UTC`) on Binance Vision:

| Pair | Live 4H Bars | Legacy Permissive Triggers | V3.02.56 Strict Motive Triggers | False Corrective Noise Cut | Highlight Verified Moves |
| :--- | :---: | :---: | :---: | :---: | :--- |
| **`BTC/USDT`** | 650 | 20 | **12** | **-40%** | `SHORT [Trunc W5] +0.88R (+3.27%)` |
| **`ETH/USDT`** | 650 | 22 | **14** | **-36%** | `SHORT [End Diag] +2.10R (+3.18%)` |
| **`SOL/USDT`** | 650 | 22 | **16** | **-27%** | `SHORT [End Diag] +2.10R (+8.43%)` |
| **`BCH/USDT`** | 650 | 14 | **8** | **-43%** | `SHORT [Trunc W5] +3.19R (+13.00%)` · `+1.32R (+6.96%)` |
| **Combined** | **2,600** | **78** | **50** | **-36% Avg** | **100% of illegal ABC & Triangle triggers eliminated** |

![Proof 04 — Live Binance 4H Empirical Verification](docs/assets/proof-4h-empirical-benchmark.png)

---

## Nothing OS Point-and-Line Design System

Zero chunky pixel art, zero off-palette clutter — engineered strictly around **5 high-contrast OLED tones** (`#000000/#0D0D0D`, `#FFFFFF`, `#CCCCCC/#888888`, `#00FF66/#10B981`, `#FF2A2A/#C81E1E`) with zero-allocation `drawWithCache` Compose Canvas primitives, `48.dp` accessible touch targets, and an isolated 1-second 4H countdown leaf (`IsolatedCandleCountdownBar`).

![Nothing OS Point-and-Line Design System](docs/assets/artwork-design-system.png)

---

## Biometric Fingerprint & Zero-Cloud Multi-User Security

Every user authenticates via Email + Passcode (128-bit `SecureRandom` salt + domain-separated `SHA-256`) and can unlock instantaneously via Android's native **`BiometricPrompt`** fingerprint sensor. All open positions, realized pip logs, Active Lab pins, and 4H calibration settings remain isolated per email inside `jsonic_trader_local.db` (Room v5).

![Biometric Fingerprint & Local Vault Architecture](docs/assets/artwork-security-biometric.png)

---

## Polyglot Monorepo Architecture

Jsonic Trader is engineered as an institutional multi-language quantitative workspace with 4 parallel GitHub Actions CI jobs ([`.github/workflows/android-ci.yml`](.github/workflows/android-ci.yml)):

| Module | Language / Stack | Role & Verification |
| :--- | :--- | :--- |
| [`app/`](app/) | **Kotlin · Jetpack Compose · Room v6** | Production Android 14 application, 6-stage `EfpQuantEngine`, `SignalLockEntity` non-repainting ledger, Nothing OS Canvas UI (`18/18` unit + live 4H tests passing). |
| [`native-core/`](native-core/) | **C++17 · CMake · CTest** | Zero-dependency high-performance reference implementation of Wilder ATR/RSI, ATR-Prominence pivot filtering, Canonical Elliott Wave laws, Dual-Scale Fib, and `X = D × S` Leg Power. |
| [`quant-research/`](quant-research/) | **Python 3.12 · NumPy · Pytest** | Reproducible offline quantitative research & verification package (`jsonic_quant`) mirroring the production 4H engine (`4/4` pytest suite passing). |
| [`web-telemetry/`](web-telemetry/) | **TypeScript · HTML5 · CSS3** | Browser-side Nothing OS telemetry inspector & JSON export risk-sanity auditor (`auditTradeRiskSanity`) for `JsonicExportPayload` dumps. |
| [`scripts/`](scripts/) | **Shell (Bash)** | Reproducible release APK signature & metadata verification script (`verify_release_apk.sh`). |

---

## System Architecture

```mermaid
flowchart LR
    Exchanges["Binance Vision / OKX / Bybit"] --> Norm["ExchangeNormalizer"]
    Norm --> Repo["EfpRepository (4H Parallel + 1D Cache)"]
    Repo --> Engine["EfpQuantEngine (Closed-Bar 6-Stage Quant)"]
    Engine --> Lock["SignalLock (Room v6 Non-Repainting)"]
    Engine --> Audit["PredictionAuditTracker"]
    Repo <--> Room["Room SQLite v6 (Per-Email Vault)"]
    Repo <--> Settler["CandleReplaySettler (15m Auto-BE)"]
    Repo <--> VM["EfpMainViewModel (StateFlow)"]
    VM --> UI["Jetpack Compose UI (Nothing OS 5-Tone)"]
    Worker["WorkManager 4H Alerts"] --> Repo
```

See **[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)** for ER diagrams, sequence diagrams, and full package structure.

---

## Build, Test & Install

### Prerequisites
- **JDK 17** (Eclipse Temurin / OpenJDK 17)
- **Android SDK 34** (`compileSdk = 34`, `minSdk = 24`)
- **Gradle 8.11.1** (included via `./gradlew`)

### Commands
```bash
# Clone the repository
git clone https://github.com/arshiaseyedjalili/JsonicTrader.git
cd JsonicTrader

# Run all 18 Kotlin unit, Robolectric, non-repainting & live 4H verification tests
./gradlew :app:testDebugUnitTest --console=plain

# Run Python 3.12 Quant Research Suite
cd quant-research && pytest -v

# Build & test C++17 Native Quant Core
cmake -S native-core -B native-core/build && cmake --build native-core/build && ctest --test-dir native-core/build --output-on-failure

# Build Debug APK
./gradlew :app:assembleDebug

# Build Signed Release APK (supply your own keystore via env vars)
KEYSTORE_PATH=/path/to/release.keystore \
STORE_PASSWORD=*** \
KEY_ALIAS=*** \
KEY_PASSWORD=*** \
./gradlew :app:assembleRelease
```

---

## Documentation Index

- **[Quantitative Strategy Whitepaper](docs/STRATEGY_WHITEPAPER.md)** — Full mathematical proofs, Elliott laws/guidelines, Dual-Scale Fib formulas, Leg Power physics, Mid-Wave phases, and empirical 4H data.
- **[System Architecture](docs/ARCHITECTURE.md)** — MVVM + StateFlow blueprint, Room v5 multi-user ER schema, exchange failover, WorkManager, and Compose performance design.
- **[Nothing OS UI Design System](docs/UI_DESIGN_SYSTEM.md)** — Strict 5-tone color tokens, typography scale, custom Canvas primitives, and accessibility rules.
- **[Security & Biometrics](docs/SECURITY_AND_BIOMETRICS.md)** — Salted SHA-256 auth, `BiometricPrompt` integration, multi-user SQLite scoping, and webhook privacy.
- **[مستندات کامل فارسی (Persian Guide)](docs/README.fa.md)** — راهنمای کامل پروژه، استراتژی معاملاتی و معماری به زبان فارسی.
- **[Contributing Guidelines](CONTRIBUTING.md)** · **[MIT License](LICENSE)**

---

## Disclaimer & Credits

> **Financial Risk Notice:** Jsonic Trader is a quantitative charting, structural pattern detection, and paper/pip-tracking tool for educational and research purposes only. It does not execute exchange orders and does not constitute financial advice.

<div align="center">

**Built with precision by `ARSHIAAI` · Jsonic Protocol `V3.10.0` · MIT License**

</div>
