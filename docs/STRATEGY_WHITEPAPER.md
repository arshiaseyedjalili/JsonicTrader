# Jsonic Trader — Quantitative Strategy Whitepaper (EFP 4H Canonical Engine)

> **Version:** `V3.02.56`  
> **Author / Architect:** `ARSHIAAI`  
> **Engine Implementation:** [`EfpQuantEngine.kt`](../app/src/main/java/com/example/quant/EfpQuantEngine.kt) · [`QuantModels.kt`](../app/src/main/java/com/example/quant/QuantModels.kt) · [`PredictionAuditTracker.kt`](../app/src/main/java/com/example/quant/PredictionAuditTracker.kt) · [`CandleReplaySettler.kt`](../app/src/main/java/com/example/quant/CandleReplaySettler.kt)

---

## Abstract

Retail technical scanners suffer from four systemic structural failure modes in high-volatility cryptocurrency markets:

1. **Micro-noise pivot aliasing** — naive fixed-window swing detectors attach Elliott Wave labels (`[0]..[5]`) to sub-ATR intraday consolidations rather than the true dominant wave degree.
2. **Corrective pattern mislabeling** — sideways `ABC Flats (3-3-5)`, `Contracting Triangles (A-B-C-D-E)`, and incomplete `Zigzags (5-3-5)` are frequently misclassified as completed 5-wave impulses, generating systematic stop-outs.
3. **Angular slope saturation & single-scale Fibonacci bias** — linear-only Fibonacci grids miss institutional logarithmic zones across multi-hundred-percent crypto swings, while uncalibrated slope angles saturate above $75^\circ$ on 4H moves.
4. **Static reversal assumptions** — conventional indicators only fire at the exact pivot extreme, failing to evaluate whether a coin currently **mid-wave** has already triggered, is progressing cleanly toward `TP1/TP2`, is overextended (`>62%`), or has been invalidated.

**Jsonic Trader V3.02.56** resolves all four failure modes via an exclusive **4-Hour (`4H`) 6-Stage Deterministic Quantitative Pipeline** augmented with **1-Day (`1D`) Macro Alignment** and **15-Minute (`15m`) Chronological Settlement Replay**.

![6-Stage Canonical Elliott Quant Engine](assets/artwork-strategy-pipeline.png)

---

## 0. Source Provenance Knowledge Graph & Importance Matrix

![Strategy Knowledge Graph — Sources, Deductions & Importance](assets/strategy-knowledge-graph.png)

> [!WARNING]
> **Analytical Research Engine Notice:** Jsonic Trader executes this analytical chain live across 4H charts strictly for smart chart visualization and structural ranking — not as financial advice or trade signals. Users must independently double-check all setups and risk parameters before real trading.

---

## 1. Stage 1 — ATR-Prominence Pivot Filtering & Low-Lag Forming Wave 5

### 1.1 Alternating Swing Extraction & Noise Suppression
Given ascending normalized OHLCV candles $\{C_0, C_1, \dots, C_{N-1}\}$ from Binance Vision (with automatic failover to OKX and Bybit via `ExchangeNormalizer`), the engine first computes Wilder's 14-period Average True Range ($\text{ATR}_{14}$) and $\text{RSI}_{14}$ with an $\text{SMA}_{14}$ signal line.

In `PROMINENCE SWING` mode (`PivotMode.SWING_BARS`), candidate alternating swing highs and lows are extracted with configurable left/right lookback $(L=5, R=5)$ and passed through `filterPivotsByAtrProminence(...)`:

$$
\left|P_i - P_{i-1}\right| \;\ge\; \max\!\Big(1.05 \cdot \text{ATR}_{14}(t_i),\; 0.008 \cdot P_{i-1}\Big)
$$

Any counter-swing smaller than $1.05 \times \text{ATR}_{14}$ (or `0.8%` of price) is collapsed into its parent leg while strictly preserving High/Low alternation. Alternatively, traders may enable `ATR_ZIGZAG` mode ($\text{reversal} = k_{\text{zz}} \cdot \text{ATR}_{14}$, default $k_{\text{zz}} = 2.0$).

### 1.2 Low-Lag Forming Wave 5 & Mid-Wave Approaching Detection
Waiting for $R = 5$ full 4H candles ($20\text{ hours}$) after a Wave 5 terminal pivot causes severe entry lag. `attachFormingOrMidWaveW5(...)` therefore inspects the trailing window after the last confirmed `P4`:
- **Early Forming W5 (`isFormingW5 = true`)**: Locks onto a new swing extreme once at least `formingW5MinRight = 2` subsequent 4H bars confirm non-violation and amplitude $\ge 0.75 \times \text{ATR}_{14}$.
- **Mid-W5 Approaching PRZ (`isMidWaveApproaching = true`)**: If price is still driving at the extreme (`barsSinceExtreme <= 1`), the engine projects the live wave into the PRZ **without prematurely firing a reversal trigger**.

---

## 2. Stage 2 — Multi-Hypothesis Canonical 6-Pivot Elliott Wave Solver

Rather than blindly slicing the last 6 pivots (`takeLast(6)`), `selectOptimalElliottSixPivots(...)` evaluates up to **36 candidate 6-pivot hypotheses** ending at `P5`, including both:
1. Contiguous `[n-6 .. n-1]`, and
2. Degree-merged macro subsequences `[i0, i1, i2, i3, i4, P5]` collapsing 1–2 internal corrective sub-wave pairs where `isValidMacroSubsequence(...)` guarantees no skipped pivot violated the bounding extremes of any merged leg.

### 2.1 Indestructible Elliott Wave Laws
For a 6-pivot sequence $(P_0, P_1, P_2, P_3, P_4, P_5)$ with leg amplitudes $W_k = |P_k - P_{k-1}|$ and bearish-impulse indicator $\sigma = +1$ (when $P_0$ is a Swing High, projecting a **LONG** bottom reversal) or $\sigma = -1$ (when $P_0$ is a Swing Low, projecting a **SHORT** top reversal):

| Canonical Law | Mathematical Condition | Enforcement in `EfpQuantEngine.kt` |
| :--- | :--- | :--- |
| **Law 1 — W2 Never Exceeds P0** | $\sigma \cdot (P_0 - P_2) > 0$ | `rule1W2RespectsP0` (Mandatory) |
| **Law 2a — W3 Never Shortest** | $\neg\,(W_3 < W_1 \;\land\; W_3 < W_5)$ | `rule2W3NotShortest` (Mandatory) |
| **Law 2b — W3 Must Break W1** | $\sigma \cdot (P_1 - P_3) > 0$ | `rule2bW3BreaksW1` (Mandatory) |
| **Law 3a — Non-Overlap Impulse** | $\sigma \cdot (P_1 - P_4) \ge 0$ | `CLEAN_IMPULSE` / `TRUNCATED_FIFTH` |
| **Law 3b — Ending Diagonal Bounds** | $\sigma(P_4 - P_1) > 0 \;\land\; \sigma(P_2 - P_4) > 0 \;\land\; W_5 \le 1.15\,W_3$ | `ENDING_DIAGONAL` (Permitted overlap strictly inside $P_2$) |

### 2.2 Corrective Structure Discrimination (False-Signal Elimination)
Canonical Elliott theory (Frost & Prechter; Investopedia; Scribd *10.1 Corrective Rules & Characteristics*) mandates that corrective chop must never be traded as a 5-wave motive terminal:

- **Contracting Triangle (`A-B-C-D-E`)**: Detected and rejected whenever consecutive highs strictly descend while lows strictly ascend (or vice versa):
  $$(P_0 > P_2 > P_4) \;\land\; (P_1 < P_3 < P_5)$$
- **Corrective Flat (`3-3-5`)**: Rejected when Wave B/2 retraces `>= 88%` of Wave A/1 (`r21 >= 0.88`), `r31 <= 1.25`, and `P4` violates `P2`.
- **Strict Motive Gate**: `validElliott` evaluates `true` **if and only if** `structureType` is `CLEAN_IMPULSE`, `ENDING_DIAGONAL`, or `TRUNCATED_FIFTH`. All `ABC ZIGZAG`, `FLAT`, `CONTRACTING_TRIANGLE`, and `DEVELOPING` counts are blocked from attaining `CLASS A` or `CLASS B` trade status.

![Canonical Elliott Structure Discrimination Matrix](assets/proof-elliott-geometry.png)

### 2.3 Canonical Guidelines (Quality Multipliers)
Valid 5-wave motive structures earn additional structural points (up to `25/25` raw Elliott score) when canonical guidelines hold:
1. **Guideline of Alternation (`W2` vs `W4`)**:
   - *Depth Alternation*: $(r_{21} \ge 0.50 \land r_{43} \le 0.42) \lor (r_{21} \le 0.42 \land r_{43} \ge 0.50)$
   - *Duration Alternation*: $D_4 \ge 1.35\,D_2 \lor D_2 \ge 1.35\,D_4$
2. **Wave 3 Extension**: $W_3 / W_1 \ge 1.272$ (ideal institutional impulse band $1.618\text{--}2.618$).
3. **Wave 5 Canonical Harmony**: $W_5 / |P_3 - P_0| \approx 0.618$ or $0.382$, or $W_5 / W_1 \approx 1.00$ or $0.618$.
4. **Elliott Base Channeling**: Projection of the $P_1 \to P_3$ slope to bar index $t_5$ lies within $\max(1.6 \cdot \text{ATR}_{14},\; 0.028 \cdot P_5)$ of $P_5$.

---

## 3. Stage 3 — Dual-Scale Fibonacci PRZ Cluster (Linear vs Logarithmic)

Cryptocurrency assets routinely traverse `50%–300%` macro swings where arithmetic (Linear) and geometric (Logarithmic) Fibonacci grids diverge substantially:

$$
P_{\text{lin}}(r) \;=\; P_{\text{lo}} + r \cdot (P_{\text{hi}} - P_{\text{lo}})
$$

$$
P_{\text{log}}(r) \;=\; P_{\text{lo}} \cdot \left(\frac{P_{\text{hi}}}{P_{\text{lo}}}\right)^r \;=\; \exp\!\Big(\ln P_{\text{lo}} + r \cdot (\ln P_{\text{hi}} - \ln P_{\text{lo}})\Big)
$$

By Jensen's inequality on the strictly convex exponential function, for every $r \in (0, 1)$ and $P_{\text{hi}} > P_{\text{lo}}$:

$$
P_{\text{log}}(r) \;<\; P_{\text{lin}}(r)
$$

At a $2\times$ swing ($P_{\text{hi}}/P_{\text{lo}} = 2$), the $0.618$ Linear level sits **+5.4% higher** than the Logarithmic $0.618$ level; at a $3\times$ swing, the gap widens to **+13.4%**. Retail limit orders cluster around Linear levels while systematic funds scale into Logarithmic levels.

`computeTightPrzCluster(...)` aggregates all **Linear + Log** macro levels ($0.236, 0.382, 0.500, 0.618, 0.786, 0.886$), internal `W5/W4` projections ($1.00, 1.272, 1.618$), Wave 5 equality (`W5 = W1`), and the canonical golden projection (`W5 = 0.618 × (P0 → P3)`), then isolates the tightest cluster within `przTolPct = 2.5%` centered around `P5` — preventing the PRZ overlay from bleeding across the entire chart.

![Dual-Scale Fibonacci PRZ Proof](assets/proof-dual-scale-fib.png)

---

## 4. Stage 4 — Zoom-Independent Leg Power ($X = D \times S$) & 4H Calibration

Charting angles drawn visually on screen distort whenever a user zooms or pans. Jsonic Trader computes **zoom-invariant leg momentum physics** for every wave $k \in \{1..5\}$:

$$
D_k \;=\; \max\!\big(1,\; t_k - t_{k-1}\big), \qquad \Delta P_{\mathrm{pct},k} \;=\; \frac{|P_k - P_{k-1}|}{P_{k-1}} \times 100
$$

$$
S_k \;=\; \frac{180}{\pi} \cdot \arctan\!\left(\frac{\Delta P_{\mathrm{pct},k}}{D_k \cdot k_{4H}}\right), \qquad X_k \;=\; D_k \cdot S_k
$$

### 4.1 Mathematical Proof of $k_{4H} = 2.20$ Calibration
Let $v = \Delta P_{\mathrm{pct}} / D$ denote the average percentage velocity per 4H candle. The angular discrimination sensitivity with respect to velocity is:

$$
\frac{\mathrm{d}S}{\mathrm{d}v} \;=\; \frac{180}{\pi} \cdot \frac{k}{k^2 + v^2}
$$

On 4H cryptocurrency trends, impulse Wave 3 velocities typically range between $v \in [1.5, 5.5]\text{ pct/bar}$.
- With a naive lower-timeframe scale $k = 0.55$ at $v = 4.17\text{ pct/bar}$ (a `25%` move in `6` bars), $S = 82.5^\circ$ (deep inside the flat tail of $\arctan$ where $\mathrm{d}S/\mathrm{d}v \approx 1.8^\circ/\text{pct-per-bar}$).
- With Jsonic Trader's calibrated **$k_{4H} = 2.20$**, $S = 62.2^\circ$ with **2.7× to 3.5× higher angular sensitivity**, enabling crystal-clear separation between Wave 3 climax force and Wave 5 terminal exhaustion.

![4H Slope Scale Saturation Proof](assets/proof-slope-saturation.png)

### 4.2 Directional Power Flip Alerts
- **Bullish Power Flip (Bottom Reversal)**: Counter-trend buying power strengthens (`X(W4) > X(W2)`) **while** bearish impulse power exhausts (`X(W5) < X(W3)`).
- **Bearish Power Flip (Top Reversal)**: Counter-trend selling power strengthens (`X(W4) > X(W2)`) **while** bullish impulse power fades (`X(W5) < X(W3)`).

---

## 5. Stage 5 — RSI(14) Divergence, Wave (4)→(5) Breakout & 1D Macro Filter

1. **W3-to-W5 Momentum Divergence**: Bullish divergence triggers when `RSI(P5) > RSI(P3)` while `P5 <= P3` (or Truncated W5); Bearish divergence triggers when `RSI(P5) < RSI(P3)` while `P5 >= P3`.
2. **Internal Trendline Breakout (`computeWave45BreakoutTrendline`)**: Projects the steep internal descending (or ascending) resistance from `P4` across the steepest intermediate candle shoulder between `P4` and `P5`; a close beyond this line confirms directional structure shift.
3. **1D Macro Bias Filter (`computeMacroHtfAlignment`)**: Computes `EMA20` vs `EMA50` and price location on real 1D candles (`65` daily bars cached 30 min) to tag each 4H setup as `1D ALIGNED` or `1D COUNTER`.
4. **Structural Risk-Reward Geometry**:
   - `SL1` is anchored structurally **beyond `P5`** (`P5 ∓ 0.45 × ATR`) with a volatility floor of `1.65 × ATR` so routine Wave-2 retests of `P5` do not prematurely stop out valid setups.
   - `Hard Invalidation` sits beyond `SL1` (`P5 ∓ 0.95 × ATR`).
   - `TP1` guarantees `R:R >= 1:1.25` and arms the **Auto-Breakeven Shield** (shifting effective stop to `Entry`); `TP2` targets the `0.618` Linear/Log golden mean; `TP3` targets `P2` / `0.786–0.886`.

---

## 6. Stage 6 — Mid-Wave Position Phases & Confidence-First Ranking

Real markets rarely sit on the exact bar of `P5` when a trader opens the scanner. `computeLiveWaveContext(...)` classifies every coin's live position along the active wave:

| Phase | Triggered? | Meaning & Scanner Treatment |
| :--- | :---: | :--- |
| **`APPROACHING_PRZ`** | No | Price is still mid-W5 heading toward PRZ — displays target zone, suppresses premature entry. |
| **`AT_REVERSAL_PIVOT`** | Pending | `P5` formed within `2.2%` of price — armed and awaiting `W4→W5` breakout trigger. |
| **`MID_WAVE_TRIGGERED`** | **Yes ✓** | Trigger crossed and price is advancing favorably (`0%–62%` toward `TP2`) — **highest timing priority**. |
| **`MID_WAVE_EXTENDED`** | Yes ✓ | Prediction already verified in-flight (`>62%` toward `TP2`) — warns of reduced fresh `R:R`. |
| **`INVALIDATED`** | No ✗ | Price breached `Hard Invalidation` after `P5` — automatically downgraded to `NO_TRADE` and ranked last. |

### 6.1 Empirical Self-Verification & Sorting (`MULTI_KEY_COMPARATOR`)
Every triggered setup is persisted into `prediction_audits` (Room SQLite) and audited against subsequent `15m` candles (`PredictionAuditTracker`), combined with a rolling zero-lookahead self-audit over the coin's recent 4H history (`auditRecentPredictions`). The composite **Prediction Confidence Score** (`0–100%`) blends:
- EFP Quad-Weight Score (Elliott `25%`, Dual-Scale Fib PRZ `25%`, Leg Power `30%`, RSI & Breakout `20%`),
- Empirical Hit Rate (`verifiedHits / totalAudits`),
- Mid-Wave Timing Quality (`MID_WAVE_TRIGGERED` > `AT_REVERSAL_PIVOT` > `APPROACHING_PRZ` > `EXTENDED` > `INVALIDATED`),
- Canonical Elliott quality bonus (`CLEAN_IMPULSE`, Alternation, 1D Macro Alignment).

Coins on the scanner are sorted strictly **highest verified confidence first**, guaranteeing the cleanest, empirically validated opportunities always surface at `#01–#04`.

---

## 7. Empirical Verification on Live 4H Binance Market Data

The upgraded canonical engine was verified end-to-end via [`HistoricalCoinBacktestTest.kt`](../app/src/test/java/com/example/HistoricalCoinBacktestTest.kt) (strictly test-only — zero backtest code exists in `app/src/main`) over **2,600 real live 4H candles** fetched from Binance Vision (`650 bars × 4 major pairs`, `2026-08-23 → 2026-12-09 UTC`):

| Pair | Bars (4H) | Permissive Setups (Legacy) | Strict Motive Setups (V3.02.56) | False-Signal Reduction | Notable Verified Canonical Moves |
| :--- | :---: | :---: | :---: | :---: | :--- |
| **`BTC/USDT`** | 650 | 20 | **12** | **-40%** | `SHORT [Trunc W5] +0.88R (+3.27%)` |
| **`ETH/USDT`** | 650 | 22 | **14** | **-36%** | `SHORT [End Diag] +2.10R (+3.18%)` |
| **`SOL/USDT`** | 650 | 22 | **16** | **-27%** | `SHORT [End Diag] +2.10R (+8.43%)` |
| **`BCH/USDT`** | 650 | 14 | **8** | **-43%** | `SHORT [Trunc W5] +3.19R (+13.00%)`, `+1.32R (+6.96%)` |
| **Total / Avg** | **2,600** | **78** | **50** | **-36% Noise** | **100% illegal ABC/Triangle triggers blocked** |

![Live Binance 4H Empirical Verification](assets/proof-4h-empirical-benchmark.png)

> **Disclaimer:** Jsonic Trader is a quantitative technical analysis and decision-support platform. Cryptocurrency trading involves substantial risk of loss; historical verification metrics do not guarantee future performance.
