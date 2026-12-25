"""Canonical 4H Elliott Wave, Dual-Scale Fibonacci PRZ & Leg Power (X = D * S) Research Engine.

Exact mathematical mirror of Kotlin `EfpQuantEngine.kt` and C++17 `jsonic_elliott.cpp`
for rapid quantitative verification, parameter sweeps, and non-repainting stability audits.
"""

from __future__ import annotations

import math
from dataclasses import dataclass
from enum import Enum
from typing import List, Sequence, Tuple


class WaveStructureType(str, Enum):
    CLEAN_IMPULSE = "5-WAVE IMPULSE"
    ENDING_DIAGONAL = "ENDING DIAGONAL"
    TRUNCATED_FIFTH = "TRUNCATED W5"
    CORRECTIVE_ZIGZAG = "ABC ZIGZAG (5-3-5)"
    CORRECTIVE_FLAT = "ABC FLAT (3-3-5)"
    CONTRACTING_TRIANGLE = "TRIANGLE (A-B-C-D-E)"
    DEVELOPING = "DEVELOPING SWING"


@dataclass(frozen=True)
class Candle:
    open_time_ms: int
    close_time_ms: int
    open: float
    high: float
    low: float
    close: float
    volume: float


@dataclass(frozen=True)
class Pivot:
    bar_index: int
    timestamp_ms: int
    price: float
    is_high: bool
    rsi_at_pivot: float = 50.0


@dataclass(frozen=True)
class ElliottAudit:
    structure: WaveStructureType
    rule1_w2_respects_p0: bool
    rule2_w3_not_shortest: bool
    rule2b_w3_breaks_w1: bool
    rule3_non_overlap: bool
    w2_w4_proportional: bool
    w5_complete: bool
    guideline_alternation: bool
    guideline_w3_extended: bool
    is_valid_motive: bool


@dataclass(frozen=True)
class LegPower:
    wave_number: int
    bars_d: float
    pct_move: float
    slope_deg_s: float
    x_power: float
    is_bearish: bool


def fib_linear(lo: float, hi: float, ratio: float) -> float:
    return lo + ratio * (hi - lo)


def fib_log(lo: float, hi: float, ratio: float) -> float:
    if lo <= 0.0 or hi <= 0.0:
        return fib_linear(lo, hi, ratio)
    return lo * ((hi / lo) ** ratio)


def effective_pip_size(base_pip: float, live_price: float) -> float:
    if live_price <= 0.0:
        return base_pip
    rel = base_pip / live_price
    if 0.0001 <= rel <= 0.0035:
        return base_pip
    target = live_price * 0.001
    for step in (1.0, 0.1, 0.05, 0.01, 0.005, 0.001, 0.0005):
        if target >= step:
            return step
    return 0.0001


def compute_atr(candles: Sequence[Candle], period: int = 14) -> List[float]:
    n = len(candles)
    if n == 0:
        return []
    tr = [candles[0].high - candles[0].low]
    for i in range(1, n):
        c, prev = candles[i], candles[i - 1]
        tr.append(max(c.high - c.low, abs(c.high - prev.close), abs(c.low - prev.close)))
    alpha = 1.0 / max(1, period)
    atr = [tr[0]]
    for i in range(1, n):
        atr.append((1.0 - alpha) * atr[-1] + alpha * tr[i])
    return atr


def compute_leg_power(
    wave_number: int,
    idx_a: int,
    price_a: float,
    idx_b: int,
    price_b: float,
    slope_scale: float = 2.20,
) -> LegPower:
    d = float(max(1, abs(idx_b - idx_a)))
    pct = (abs(price_b - price_a) / price_a) * 100.0 if price_a > 0.0 else 0.0
    slope = math.degrees(math.atan(pct / (d * max(0.1, slope_scale))))
    return LegPower(
        wave_number=wave_number,
        bars_d=d,
        pct_move=pct,
        slope_deg_s=slope,
        x_power=d * slope,
        is_bearish=price_b < price_a,
    )


def evaluate_elliott_audit(six: Sequence[Pivot]) -> ElliottAudit:
    if len(six) != 6:
        raise ValueError("evaluate_elliott_audit requires exactly 6 alternating pivots")
    p0, p1, p2, p3, p4, p5 = six
    is_bearish = p0.is_high

    w1 = max(1e-9, abs(p1.price - p0.price))
    w2 = abs(p2.price - p1.price)
    w3 = max(1e-9, abs(p3.price - p2.price))
    w4 = abs(p4.price - p3.price)
    w5 = abs(p5.price - p4.price)

    r21, r31, r43 = w2 / w1, w3 / w1, w4 / w3
    r54 = (w5 / w4) if w4 > 0.0 else 0.0

    d2 = max(1, p2.bar_index - p1.bar_index)
    d4 = max(1, p4.bar_index - p3.bar_index)
    w5_bars = max(1, p5.bar_index - p4.bar_index)

    rule1 = (p2.price < p0.price) if is_bearish else (p2.price > p0.price)
    rule2 = not (w3 < w1 and w3 < w5)
    rule2b = (p3.price < p1.price) if is_bearish else (p3.price > p1.price)
    rule3 = (p4.price <= p1.price) if is_bearish else (p4.price >= p1.price)
    w4_respects_w2 = (p4.price < p2.price) if is_bearish else (p4.price > p2.price)
    is_truncated = (p5.price > p3.price) if is_bearish else (p5.price < p3.price)

    w2_prop = 0.20 <= r21 <= 0.95
    w4_prop = 0.15 <= r43 <= 0.82
    w5_complete = r54 >= 0.382 and w5_bars >= 2

    is_triangle = (
        (p0.price > p2.price > p4.price and p1.price < p3.price < p5.price)
        if is_bearish
        else (p0.price < p2.price < p4.price and p1.price > p3.price > p5.price)
    )
    is_flat = r21 >= 0.88 and r31 <= 1.25 and not rule3 and not w4_respects_w2
    is_ending_diag = (
        rule1 and rule2 and rule2b and not rule3 and w4_respects_w2
        and w2_prop and w4_prop and w5_complete and (w5 <= w3 * 1.15)
    )

    if is_triangle:
        st = WaveStructureType.CONTRACTING_TRIANGLE
    elif is_flat:
        st = WaveStructureType.CORRECTIVE_FLAT
    elif rule1 and rule2 and rule2b and rule3 and w2_prop and w4_prop and is_truncated and r54 >= 0.45 and w5_bars >= 2:
        st = WaveStructureType.TRUNCATED_FIFTH
    elif rule1 and rule2 and rule2b and rule3 and w2_prop and w4_prop and w5_complete and not is_truncated and r31 >= 0.95:
        st = WaveStructureType.CLEAN_IMPULSE
    elif is_ending_diag:
        st = WaveStructureType.ENDING_DIAGONAL
    elif rule1 and rule2b and 0.35 <= r21 <= 0.786:
        st = WaveStructureType.CORRECTIVE_ZIGZAG
    else:
        st = WaveStructureType.DEVELOPING

    depth_alt = (r21 >= 0.50 and r43 <= 0.42) or (r21 <= 0.42 and r43 >= 0.50)
    time_alt = (d4 >= d2 * 1.35) or (d2 >= d4 * 1.35)
    valid_motive = st in (
        WaveStructureType.CLEAN_IMPULSE,
        WaveStructureType.ENDING_DIAGONAL,
        WaveStructureType.TRUNCATED_FIFTH,
    )
    return ElliottAudit(
        structure=st,
        rule1_w2_respects_p0=rule1,
        rule2_w3_not_shortest=rule2,
        rule2b_w3_breaks_w1=rule2b,
        rule3_non_overlap=rule3,
        w2_w4_proportional=w2_prop and w4_prop,
        w5_complete=w5_complete,
        guideline_alternation=depth_alt or time_alt,
        guideline_w3_extended=r31 >= 1.272,
        is_valid_motive=valid_motive,
    )


def select_closed_structural_candles(candles: Sequence[Candle], now_ms: int) -> Tuple[List[Candle], bool]:
    """Drops an unclosed trailing 4H candle so Elliott pivots never repaint mid-bar."""
    ordered = sorted(candles, key=lambda c: c.open_time_ms)
    if len(ordered) > 14 and ordered[-1].close_time_ms > now_ms:
        return ordered[:-1], True
    return ordered, False
