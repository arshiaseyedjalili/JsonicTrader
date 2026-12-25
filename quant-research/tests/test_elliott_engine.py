from jsonic_quant.elliott_engine import (
    Candle,
    Pivot,
    WaveStructureType,
    compute_leg_power,
    effective_pip_size,
    evaluate_elliott_audit,
    fib_linear,
    fib_log,
    select_closed_structural_candles,
)


def test_dual_scale_fibonacci_and_jensen_inequality():
    assert abs(fib_linear(100.0, 400.0, 0.5) - 250.0) < 1e-6
    assert abs(fib_log(100.0, 400.0, 0.5) - 200.0) < 1e-6
    assert fib_log(100.0, 400.0, 0.618) < fib_linear(100.0, 400.0, 0.618)


def test_4h_slope_calibration_avoids_saturation():
    leg = compute_leg_power(3, 10, 100.0, 16, 125.0, slope_scale=2.20)
    assert 55.0 < leg.slope_deg_s < 70.0


def test_clean_impulse_and_contracting_triangle_discrimination():
    impulse = [
        Pivot(10, 1000, 300.0, True),
        Pivot(22, 2000, 260.0, False),
        Pivot(30, 3000, 286.0, True),
        Pivot(50, 4000, 214.0, False),
        Pivot(66, 5000, 238.0, True),
        Pivot(84, 6000, 185.0, False),
    ]
    a1 = evaluate_elliott_audit(impulse)
    assert a1.is_valid_motive
    assert a1.structure == WaveStructureType.CLEAN_IMPULSE
    assert a1.guideline_alternation
    assert a1.guideline_w3_extended

    triangle = [
        Pivot(10, 1000, 150.0, True),
        Pivot(22, 2000, 100.0, False),
        Pivot(34, 3000, 142.0, True),
        Pivot(46, 4000, 110.0, False),
        Pivot(58, 5000, 134.0, True),
        Pivot(70, 6000, 118.0, False),
    ]
    a2 = evaluate_elliott_audit(triangle)
    assert not a2.is_valid_motive
    assert a2.structure == WaveStructureType.CONTRACTING_TRIANGLE


def test_closed_bar_non_repainting_and_adaptive_pip():
    bars = [Candle(i * 1000, (i + 1) * 1000 - 1, 100, 102, 99, 101, 500) for i in range(20)]
    closed, trimmed = select_closed_structural_candles(bars, now_ms=19500)
    assert trimmed is True
    assert len(closed) == 19
    assert effective_pip_size(0.005, 0.0647) <= 0.0005
