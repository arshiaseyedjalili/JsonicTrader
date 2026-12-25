# Changelog — Jsonic Trader

All notable releases of **Jsonic Trader** are documented here.

## [3.10.0] — 2026-12-25
### Quant Engine & Stability Guarantees
- **Closed-Bar Non-Repainting Structural Lock (`EfpQuantEngine.kt`)**: Extracts Elliott Wave pivots strictly on closed 4H candles when the trailing bar is still open, eliminating mid-candle pivot flicker.
- **Immutable `SignalLockEntity` Ledger (`Room v6`)**: Persists active triggered 4H structural levels (`Entry`, `SL1`, `Hard Inv`, `TP1–TP3`, `direction`) per symbol so confirmed setups remain stable across rescans until invalidated or `TP2` is reached. Displays a `LOCKED` badge on Scanner & Inspector cards.
- **Dynamic Price-Adaptive `effectivePipSize` & Bounded `SL1`**: Prevents repriced altcoins (e.g., `OP/USDT` at `$0.0647`) from inflating `SL1` to 30%+. Enforces bounded structural risk (`0.8%–6.5%` / `1.25–3.20×ATR`) and minimum `R:R >= 1.35` for `CLASS A`.
- **Wave Proportionality & Completeness Laws**: Enforces `W2` (`20%–95%`), `W4` (`15%–82%`), and `W5 >= 38.2% of W4` (`>= 2` bars), plus a `-7 pt` discipline cap on `1D COUNTER` setups unless triple-confirmed.
- **Polyglot Institutional Architecture**: Added `native-core/` (C++17 zero-allocation quant kernel + CMake/CTest), `quant-research/` (Python 3.12 research mirror + pytest), `web-telemetry/` (TypeScript + HTML/CSS Nothing OS companion), and multi-job GitHub Actions CI.

## [3.02.56] — 2026-12-09
- Full **Nothing OS Point-and-Line** 5-tone redesign (`Jsonic Trader` · `DEV BY: ARSHIAAI`).
- Email + salted SHA-256 profiles + native AndroidX `BiometricPrompt` fingerprint quick-login.
- Canonical 6-pivot Elliott Wave solver with Contracting Triangle / Flat / ABC Zigzag rejection.
- Exclusive 4H scanning scope (removed 1H/15M scan UI and production Backtest UI).
