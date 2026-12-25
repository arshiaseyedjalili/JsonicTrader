#include "jsonic_elliott.hpp"

#include <algorithm>
#include <cmath>
#include <stdexcept>

namespace jsonic {

namespace {
constexpr double kPi = 3.14159265358979323846;
}

double ElliottCoreEngine::fib_linear(double lo, double hi, double ratio) {
    return lo + ratio * (hi - lo);
}

double ElliottCoreEngine::fib_log(double lo, double hi, double ratio) {
    if (lo <= 0.0 || hi <= 0.0) {
        return fib_linear(lo, hi, ratio);
    }
    return lo * std::pow(hi / lo, ratio);
}

std::vector<double> ElliottCoreEngine::compute_atr(const std::vector<Candle>& candles, int period) {
    const std::size_t n = candles.size();
    std::vector<double> atr(n, 0.0);
    if (n == 0) return atr;

    std::vector<double> tr(n, 0.0);
    tr[0] = candles[0].high - candles[0].low;
    for (std::size_t i = 1; i < n; ++i) {
        const double hl = candles[i].high - candles[i].low;
        const double hc = std::abs(candles[i].high - candles[i - 1].close);
        const double lc = std::abs(candles[i].low - candles[i - 1].close);
        tr[i] = std::max({hl, hc, lc});
    }

    const double alpha = 1.0 / static_cast<double>(std::max(1, period));
    atr[0] = tr[0];
    for (std::size_t i = 1; i < n; ++i) {
        atr[i] = (1.0 - alpha) * atr[i - 1] + alpha * tr[i];
    }
    return atr;
}

std::vector<double> ElliottCoreEngine::compute_rsi(const std::vector<Candle>& candles, int period) {
    const std::size_t n = candles.size();
    std::vector<double> rsi(n, 50.0);
    if (n < 2) return rsi;

    const double p = static_cast<double>(std::max(1, period));
    double avg_gain = 0.0;
    double avg_loss = 0.0;

    for (std::size_t i = 1; i < n; ++i) {
        const double delta = candles[i].close - candles[i - 1].close;
        const double gain = delta > 0.0 ? delta : 0.0;
        const double loss = delta < 0.0 ? -delta : 0.0;
        if (i == 1) {
            avg_gain = gain;
            avg_loss = loss;
        } else {
            avg_gain = ((avg_gain * (p - 1.0)) + gain) / p;
            avg_loss = ((avg_loss * (p - 1.0)) + loss) / p;
        }
        if (avg_loss <= 1e-12) {
            rsi[i] = avg_gain > 0.0 ? 100.0 : 50.0;
        } else {
            const double rs = avg_gain / avg_loss;
            rsi[i] = 100.0 - (100.0 / (1.0 + rs));
        }
    }
    return rsi;
}

LegPower ElliottCoreEngine::compute_leg_power(
    int wave_number,
    int idx_a,
    double price_a,
    int idx_b,
    double price_b,
    double slope_scale
) {
    const double d = static_cast<double>(std::max(1, std::abs(idx_b - idx_a)));
    const double pct = price_a > 0.0 ? (std::abs(price_b - price_a) / price_a) * 100.0 : 0.0;
    const double scale = std::max(0.1, slope_scale);
    const double slope_deg = std::atan(pct / (d * scale)) * (180.0 / kPi);
    return LegPower{
        wave_number,
        d,
        pct,
        slope_deg,
        d * slope_deg,
        price_b < price_a
    };
}

std::vector<Pivot> ElliottCoreEngine::filter_pivots_by_atr_prominence(
    const std::vector<Pivot>& raw_pivots,
    const std::vector<double>& atr_series,
    double min_atr_multiple
) {
    if (raw_pivots.size() <= 6) return raw_pivots;

    std::vector<Pivot> out;
    out.reserve(raw_pivots.size());
    for (const auto& p : raw_pivots) {
        if (out.empty()) {
            out.push_back(p);
            continue;
        }
        const auto& last = out.back();
        if (last.is_high == p.is_high) {
            if ((p.is_high && p.price > last.price) || (!p.is_high && p.price < last.price)) {
                out.back() = p;
            }
            continue;
        }
        const double local_atr = (p.bar_index >= 0 && static_cast<std::size_t>(p.bar_index) < atr_series.size())
            ? atr_series[static_cast<std::size_t>(p.bar_index)]
            : std::abs(p.price - last.price);
        const double min_leg = std::max(local_atr * min_atr_multiple, last.price * 0.008);
        if (std::abs(p.price - last.price) >= min_leg) {
            out.push_back(p);
        } else if (out.size() >= 2) {
            const auto& prev_same = out[out.size() - 2];
            if ((p.is_high && p.price > prev_same.price) || (!p.is_high && p.price < prev_same.price)) {
                out.pop_back();
                out.back() = p;
            }
        }
    }
    return out.size() >= 6 ? out : raw_pivots;
}

ElliottAudit ElliottCoreEngine::evaluate_elliott_audit(const std::vector<Pivot>& six) {
    if (six.size() != 6) {
        throw std::invalid_argument("evaluate_elliott_audit requires exactly 6 alternating pivots");
    }
    const auto& p0 = six[0];
    const auto& p1 = six[1];
    const auto& p2 = six[2];
    const auto& p3 = six[3];
    const auto& p4 = six[4];
    const auto& p5 = six[5];

    const bool is_bearish = p0.is_high;
    const double w1 = std::max(1e-9, std::abs(p1.price - p0.price));
    const double w2 = std::abs(p2.price - p1.price);
    const double w3 = std::max(1e-9, std::abs(p3.price - p2.price));
    const double w4 = std::abs(p4.price - p3.price);
    const double w5 = std::abs(p5.price - p4.price);

    const double r21 = w2 / w1;
    const double r31 = w3 / w1;
    const double r43 = w4 / w3;
    const double r54 = w4 > 0.0 ? w5 / w4 : 0.0;

    const int d2 = std::max(1, p2.bar_index - p1.bar_index);
    const int d4 = std::max(1, p4.bar_index - p3.bar_index);
    const int w5_bars = std::max(1, p5.bar_index - p4.bar_index);

    const bool rule1 = is_bearish ? (p2.price < p0.price) : (p2.price > p0.price);
    const bool rule2 = !(w3 < w1 && w3 < w5);
    const bool rule2b = is_bearish ? (p3.price < p1.price) : (p3.price > p1.price);
    const bool rule3 = is_bearish ? (p4.price <= p1.price) : (p4.price >= p1.price);
    const bool w4_respects_w2 = is_bearish ? (p4.price < p2.price) : (p4.price > p2.price);
    const bool is_truncated = is_bearish ? (p5.price > p3.price) : (p5.price < p3.price);

    const bool w2_prop = (r21 >= 0.20 && r21 <= 0.95);
    const bool w4_prop = (r43 >= 0.15 && r43 <= 0.82);
    const bool w5_complete = (r54 >= 0.382 && w5_bars >= 2);

    const bool is_triangle = is_bearish
        ? ((p0.price > p2.price && p2.price > p4.price) && (p1.price < p3.price && p3.price < p5.price))
        : ((p0.price < p2.price && p2.price < p4.price) && (p1.price > p3.price && p3.price > p5.price));
    const bool is_flat = (r21 >= 0.88 && r31 <= 1.25 && !rule3 && !w4_respects_w2);
    const bool is_ending_diag = rule1 && rule2 && rule2b && !rule3 && w4_respects_w2
        && w2_prop && w4_prop && w5_complete && (w5 <= w3 * 1.15);

    WaveStructureType st = WaveStructureType::DEVELOPING;
    if (is_triangle) {
        st = WaveStructureType::CONTRACTING_TRIANGLE;
    } else if (is_flat) {
        st = WaveStructureType::CORRECTIVE_FLAT;
    } else if (rule1 && rule2 && rule2b && rule3 && w2_prop && w4_prop && is_truncated && r54 >= 0.45 && w5_bars >= 2) {
        st = WaveStructureType::TRUNCATED_FIFTH;
    } else if (rule1 && rule2 && rule2b && rule3 && w2_prop && w4_prop && w5_complete && !is_truncated && r31 >= 0.95) {
        st = WaveStructureType::CLEAN_IMPULSE;
    } else if (is_ending_diag) {
        st = WaveStructureType::ENDING_DIAGONAL;
    } else if (rule1 && rule2b && r21 >= 0.35 && r21 <= 0.786) {
        st = WaveStructureType::CORRECTIVE_ZIGZAG;
    }

    const bool depth_alt = (r21 >= 0.50 && r43 <= 0.42) || (r21 <= 0.42 && r43 >= 0.50);
    const bool time_alt = (d4 >= d2 * 1.35) || (d2 >= d4 * 1.35);
    const bool valid_motive = (st == WaveStructureType::CLEAN_IMPULSE ||
                               st == WaveStructureType::ENDING_DIAGONAL ||
                               st == WaveStructureType::TRUNCATED_FIFTH);

    return ElliottAudit{
        st,
        rule1,
        rule2,
        rule2b,
        rule3,
        w2_prop && w4_prop,
        w5_complete,
        depth_alt || time_alt,
        r31 >= 1.272,
        valid_motive
    };
}

DualScaleFib ElliottCoreEngine::compute_dual_scale_fib(const std::vector<Pivot>& six) {
    if (six.size() != 6) {
        throw std::invalid_argument("compute_dual_scale_fib requires 6 pivots");
    }
    const bool is_long = six[0].is_high;
    const double lo = is_long ? std::min(six[3].price, six[5].price) : six[0].price;
    const double hi = is_long ? six[0].price : std::max(six[3].price, six[5].price);
    const double net_13 = std::max(1e-9, std::abs(six[3].price - six[0].price));
    const double w5 = std::abs(six[5].price - six[4].price);

    return DualScaleFib{
        fib_linear(lo, hi, 0.382),
        fib_linear(lo, hi, 0.500),
        fib_linear(lo, hi, 0.618),
        fib_linear(lo, hi, 0.786),
        fib_log(lo, hi, 0.382),
        fib_log(lo, hi, 0.500),
        fib_log(lo, hi, 0.618),
        fib_log(lo, hi, 0.786),
        w5 / net_13
    };
}

double ElliottCoreEngine::effective_pip_size(double base_pip, double live_price) {
    if (live_price <= 0.0) return base_pip;
    const double rel = base_pip / live_price;
    if (rel >= 0.0001 && rel <= 0.0035) return base_pip;
    const double target = live_price * 0.001;
    if (target >= 1.0) return 1.0;
    if (target >= 0.1) return 0.1;
    if (target >= 0.05) return 0.05;
    if (target >= 0.01) return 0.01;
    if (target >= 0.005) return 0.005;
    if (target >= 0.001) return 0.001;
    if (target >= 0.0005) return 0.0005;
    return 0.0001;
}

} // namespace jsonic
