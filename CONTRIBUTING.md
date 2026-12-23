# Contributing to Jsonic Trader

Thank you for your interest in contributing to **Jsonic Trader**!

## Core Engineering Guardrails
1. **4H Exclusive Scanning Scope**: Market scanning and rescanning UI remains strictly on the `4H` timeframe (`1D` macro context and `15m` chronological trade settlement operate internally only).
2. **Zero Backtest Code in Production**: Keep historical verification harnesses strictly inside `app/src/test/`.
3. **Strict Nothing OS 5-Tone Palette**: All UI updates must use tokens from `ui/theme/Color.kt` (`#000000/#0D0D0D`, `#FFFFFF`, `#CCCCCC/#888888`, `#00FF66/#10B981`, `#FF2A2A/#C81E1E`) with `>= 48.dp` touch targets and zero draw-loop Canvas allocations.
4. **Canonical Elliott Integrity**: Any changes to `EfpQuantEngine.kt` must preserve all unit tests in `EfpQuantEngineTest.kt` (Law 1, Law 2a/2b, Law 3 / Ending Diagonal bounds, Contracting Triangle rejection, Alternation, Dual-Scale Fib PRZ, and Mid-Wave ranking).

## Running Tests Locally
```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```
