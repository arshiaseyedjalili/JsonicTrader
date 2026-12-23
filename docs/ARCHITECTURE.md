# Jsonic Trader — System Architecture & Engineering Specification

> **Package:** `com.aistudio.efpquant.xkmvzq` · **Min SDK:** 24 (Android 7.0) · **Target SDK:** 34 (Android 14)  
> **Stack:** Kotlin 2.0.21 · Jetpack Compose (Material 3) · Room 2.6.1 (KSP) · Coroutines + StateFlow · OkHttp 4 · WorkManager 2.9.1 · AndroidX Biometric 1.1.0

---

## 1. High-Level Architectural Blueprint

Jsonic Trader follows strict **Unidirectional Data Flow (UDF)** with a reactive **MVVM + Repository** architecture, isolated rendering leaves, and 100% local-first multi-user persistence:

```mermaid
flowchart TB
    subgraph UI["Presentation Layer (Jetpack Compose • Nothing OS Point-and-Line)"]
        Main["MainActivity (FragmentActivity + BiometricPrompt)"]
        Login["LoginScreen (Email + PIN + Fingerprint)"]
        Scanner["ScannerScreen (4H Exclusive Ranked Feed)"]
        Inspector["CoinInspectorScreen (8-Layer Interactive Canvas + RSI)"]
        Positions["PositionsScreen & ActiveLabScreen"]
        Config["SettingsScreen (Account, Biometrics & 4H Calibration)"]
        Countdown["IsolatedCandleCountdownBar (1s Leaf — Zero Root Recomposition)"]
    end

    subgraph VM["State Layer"]
        ViewModel["EfpMainViewModel (flatMapLatest User-Scoped StateFlow)"]
    end

    subgraph Domain["6-Stage Quantitative Engine (Pure Kotlin • Deterministic)"]
        Engine["EfpQuantEngine (4H Elliott + Dual-Scale Fib + Leg Power + Mid-Wave)"]
        Audit["PredictionAuditTracker"]
        Replay["CandleReplaySettler (Chronological 15m Replay + Auto-BE)"]
        Pip["PipCalculator"]
    end

    subgraph Data["Data & Background Layer"]
        Repo["EfpRepository (Semaphore(5) Parallel Scanner + 30m 1D Cache)"]
        Normalizer["ExchangeNormalizer (Binance → OKX → Bybit → Offline Sim)"]
        RoomDB["EfpDatabase v5 (jsonic_trader_local.db)"]
        AuthPrefs["AuthSessionStore (Salted SHA-256 + Session Hints)"]
        Worker["ClassAAlertWorker (WorkManager 15m Periodic 4H Sync)"]
        Webhook["ExportAndWebhookHelper (JSON / CSV / Telegram / Discord)"]
    end

    Main --> Login & Scanner & Inspector & Positions & Config
    Scanner & Inspector --> Countdown
    UI <--> ViewModel
    ViewModel <--> Repo
    Repo --> Engine & Audit & Replay & Pip
    Repo --> Normalizer & RoomDB & AuthPrefs & Webhook
    Worker --> Repo
```

---

## 2. Multi-User Relational Schema (`EfpDatabase` v5)

Defined in [`EfpEntities.kt`](../app/src/main/java/com/example/data/local/EfpEntities.kt), [`EfpDaos.kt`](../app/src/main/java/com/example/data/local/EfpDaos.kt), and [`EfpDatabase.kt`](../app/src/main/java/com/example/data/local/EfpDatabase.kt), every user's trades, active pins, and 4H engine calibration are strictly partitioned by normalized lowercase `email`:

```mermaid
erDiagram
    user_accounts {
        TEXT email PK
        TEXT passcodeSalt
        TEXT passcodeHash
        INTEGER biometricEnabled
        INTEGER createdAtMs
        INTEGER lastLoginAtMs
    }
    trade_positions {
        INTEGER id PK
        TEXT userEmail FK
        TEXT symbol
        TEXT timeframeCode
        TEXT directionName
        TEXT statusName
        REAL entryPrice
        REAL sl1Price
        REAL effectiveStopPrice
        REAL hardInvalidationPrice
        REAL tp1Price
        REAL tp2Price
        REAL tp3Price
        REAL realizedPips
        REAL realizedRR
        INTEGER tp1Reached
        INTEGER breakevenArmed
        INTEGER openedAtMs
        INTEGER closedAtMs
    }
    coin_activations {
        TEXT userEmail PK
        TEXT symbol PK
        INTEGER isActivated
        INTEGER activatedAtMs
    }
    efp_config {
        TEXT userEmail PK
        TEXT pivotModeName
        INTEGER pivotLeft
        INTEGER pivotRight
        REAL slopeScale4h
        REAL przTolPct
        REAL weightElliott
        REAL weightFibPrz
        REAL weightLegPower
        REAL weightMomentum
        INTEGER autoBreakevenOnTp1
        INTEGER backgroundClassAAlertsEnabled
        TEXT webhookUrl
        TEXT customWatchlistCsv
    }
    prediction_audits {
        TEXT auditKey PK
        TEXT symbol
        TEXT timeframeCode
        TEXT directionName
        INTEGER p5TimestampMs
        REAL triggerPrice
        REAL tp1Price
        REAL tp2Price
        TEXT outcomeName
        REAL maxFavorablePct
    }

    user_accounts ||--o{ trade_positions : owns
    user_accounts ||--o{ coin_activations : pins
    user_accounts ||--|| efp_config : calibrates
```

---

## 3. Live Market Data Pipeline & Multi-Exchange Failover

[`MarketDataClient.kt`](../app/src/main/java/com/example/data/remote/MarketDataClient.kt) and [`ExchangeNormalizer.kt`](../app/src/main/java/com/example/data/remote/ExchangeNormalizer.kt) guarantee uninterrupted 4H scanning without requiring any exchange API keys:

1. **Primary (`Binance Vision`)**: `data-api.binance.vision/api/v3/klines` (`4h`, `1d`, `15m`) + batch `/ticker/24hr`.
2. **Secondary (`OKX v5`)**: Automatic failover with chronological reversal (OKX returns newest-first candles).
3. **Tertiary (`Bybit v5`)**: Automatic failover with chronological reversal and interval mapping (`240` for `4H`).
4. **Offline Simulation Fallback**: Deterministic synthetic 4H/1D OHLCV generator (`FallbackMarketDataProvider`) cleanly labeled `OFFLINE SIM` when the device has no internet connection.
5. **Parallel Rate-Limited Batching**: `EfpRepository.scanAll4hWatchlist` fans out across all 20+ watchlist pairs using Kotlin Coroutines `async` bounded by `Semaphore(5)`, caching `1D` daily bars for 30 minutes per symbol.

---

## 4. Live Trade Execution & Chronological Replay Lifecycle

```mermaid
sequenceDiagram
    actor Trader
    participant Inspector as CoinInspectorScreen
    participant VM as EfpMainViewModel
    participant Repo as EfpRepository
    participant Settler as CandleReplaySettler
    participant Room as EfpDatabase (Room v5)

    Trader->>Inspector: Tap "CONFIRM LONG/SHORT POSITION"
    Inspector->>VM: confirmTradePosition(analysis)
    VM->>Repo: confirmPosition(userEmail, analysis, autoBE)
    Repo->>Room: INSERT trade_positions (status = OPEN)
    loop Every 15 seconds (Foreground)
        VM->>Repo: fetchLiveTickers()
        Repo->>Settler: evaluateLiveTick(pos, livePrice)
        alt TP1 Reached & Auto-BE ON
            Settler-->>Room: tp1Reached=true, breakevenArmed=true, effectiveStop=entryPrice
        else SL1 / BE / Hard Inv / TP3 Hit
            Settler-->>Room: Settle status, realizedPips, realizedRR, closedAtMs
        end
    end
    Note over Trader,Room: On App Resume or WorkManager 15m Wakeup
    VM->>Repo: replayOpenPositionsWith15mCandles(userEmail)
    Repo->>Settler: Chronological 15m OHLCV bar-by-bar replay
    Settler-->>Room: Accurate milestone & settlement updates (Zero Missed Wicks)
```

---

## 5. Performance & Compose Rendering Engineering

- **Zero-Allocation Canvas Drawing**: Every custom Compose primitive (`PixelAtmosphereBackground`, `PixelPanel`, `PixelButton`, `PixelChip`, `EfpInteractiveChart`, `PipEquityCurveChart`) caches `PathEffect`, `Stroke`, `TextPaint`, and geometry via `drawWithCache` / `remember` so 60–120fps scrolling and pinch-zoom remain completely jank-free.
- **Isolated 1-Second Countdown Leaf**: `EfpMainViewModel.countdownState` is collected exclusively inside `IsolatedCandleCountdownBar`, preventing 1Hz recomposition of `LazyColumn` cards or `EfpInteractiveChart`.
- **Adaptive Responsive Layout**: Automatically switches from bottom navigation bar (`NothingPointLineBottomBar`) on compact phones (`< 700.dp`) to a side `NavigationRail` on foldables and tablets (`>= 700.dp`).
- **48dp Accessible Touch Targets & Tabular Numerals**: Every interactive chip, star toggle, button, and nav destination enforces `defaultMinSize(minHeight = 48.dp)`, and all numeric typography uses `fontFeatureSettings = "tnum"` so live ticking prices never jitter horizontally.

---

## 6. Module & Directory Map

```text
app/src/main/java/com/example/
├── MainActivity.kt                        # FragmentActivity + AndroidX BiometricPrompt + Adaptive Root
├── quant/
│   ├── QuantModels.kt                     # 4H-locked config, ElliottQualityAudit, WaveStructureType, TradeLevels
│   ├── EfpQuantEngine.kt                  # 6-stage canonical Elliott Wave + Dual-Scale Fib + Leg Power engine
│   ├── PipCalculator.kt                   # Pip, %, R-Multiple & pair-decimal formatting
│   ├── PredictionAuditTracker.kt          # Live prediction outcome verification (TP1/TP2/TP3 vs SL/INV)
│   └── CandleReplaySettler.kt             # Chronological 15m settlement replay + TP1 Auto-Breakeven
├── data/
│   ├── local/
│   │   ├── AuthSessionStore.kt            # Salted SHA-256 hashing, email validation & biometric session hints
│   │   ├── EfpEntities.kt                 # Room v5 multi-user entities
│   │   ├── EfpDaos.kt                     # User-scoped reactive Room DAOs
│   │   └── EfpDatabase.kt                 # Singleton Room database (jsonic_trader_local.db)
│   ├── remote/
│   │   ├── ExchangeNormalizer.kt          # Binance / OKX / Bybit normalization & deduplication
│   │   ├── MarketDataClient.kt            # OkHttp failover client
│   │   ├── FallbackMarketDataProvider.kt  # Deterministic offline 4H/1D simulator
│   │   └── ExportAndWebhookHelper.kt      # JSON / CSV export + Discord / Telegram webhook dispatch
│   └── repository/
│       └── EfpRepository.kt               # Auth, parallel 4H scanning, replay & persistence orchestration
├── worker/
│   └── ClassAAlertWorker.kt               # Periodic WorkManager 4H alerts & trade settlement notifications
└── ui/
    ├── EfpMainViewModel.kt                # Unidirectional state holder with flatMapLatest user switching
    ├── theme/ (Color.kt, Type.kt, Theme.kt)
    ├── components/
    │   ├── PixelNeonComponents.kt         # NeuralBotConstellationAvatar, PixelPanel, LegPowerDualBar, etc.
    │   ├── EfpInteractiveChart.kt         # Pinch/pan OHLC node chart + Wave constellation + PRZ mesh + RSI
    │   └── PipEquityCurveChart.kt         # Green/red split-fill realized pip curve
    └── screens/
        ├── LoginScreen.kt                 # Screen 1: Welcome, Email + PIN & Biometric Quick-Login
        ├── ScannerScreen.kt               # Screen 2: 4H Market Scanner, KPI node-cards & confidence feed
        ├── CoinInspectorScreen.kt         # Screen 3: Interactive Wave Chart, Elliott Audit & Confirm CTA
        ├── PositionsAndLabScreens.kt      # Screen 4 & 5: Performance Hub, Live Positions & Active Lab
        └── SettingsScreen.kt              # Screen 6: Account/Biometrics & 4H Calibration
```
