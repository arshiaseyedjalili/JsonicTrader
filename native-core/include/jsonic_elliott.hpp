#pragma once

#include <cstdint>
#include <string>
#include <vector>

namespace jsonic {

struct Candle {
    int64_t open_time_ms{};
    int64_t close_time_ms{};
    double open{};
    double high{};
    double low{};
    double close{};
    double volume{};
};

struct Pivot {
    int bar_index{};
    int64_t timestamp_ms{};
    double price{};
    bool is_high{};
    double rsi_at_pivot{50.0};
};

enum class WaveStructureType {
    CLEAN_IMPULSE,
    ENDING_DIAGONAL,
    TRUNCATED_FIFTH,
    CORRECTIVE_ZIGZAG,
    CORRECTIVE_FLAT,
    CONTRACTING_TRIANGLE,
    DEVELOPING
};

struct ElliottAudit {
    WaveStructureType structure{WaveStructureType::DEVELOPING};
    bool rule1_w2_respects_p0{false};
    bool rule2_w3_not_shortest{false};
    bool rule2b_w3_breaks_w1{false};
    bool rule3_non_overlap{false};
    bool w2_w4_proportional{false};
    bool w5_complete{false};
    bool guideline_alternation{false};
    bool guideline_w3_extended{false};
    bool is_valid_motive{false};
};

struct LegPower {
    int wave_number{};
    double bars_d{};
    double pct_move{};
    double slope_deg_s{};
    double x_power{};
    bool is_bearish{};
};

struct DualScaleFib {
    double lin_382{};
    double lin_500{};
    double lin_618{};
    double lin_786{};
    double log_382{};
    double log_500{};
    double log_618{};
    double log_786{};
    double r5_13{};
};

class ElliottCoreEngine {
public:
    static constexpr double kDefaultSlopeScale4H = 2.20;
    static constexpr double kMinAtrProminence = 1.05;

    static double fib_linear(double lo, double hi, double ratio);
    static double fib_log(double lo, double hi, double ratio);

    static std::vector<double> compute_atr(const std::vector<Candle>& candles, int period = 14);
    static std::vector<double> compute_rsi(const std::vector<Candle>& candles, int period = 14);

    static LegPower compute_leg_power(
        int wave_number,
        int idx_a,
        double price_a,
        int idx_b,
        double price_b,
        double slope_scale = kDefaultSlopeScale4H
    );

    static std::vector<Pivot> filter_pivots_by_atr_prominence(
        const std::vector<Pivot>& raw_pivots,
        const std::vector<double>& atr_series,
        double min_atr_multiple = kMinAtrProminence
    );

    static ElliottAudit evaluate_elliott_audit(const std::vector<Pivot>& six_pivots);
    static DualScaleFib compute_dual_scale_fib(const std::vector<Pivot>& six_pivots);
    static double effective_pip_size(double base_pip, double live_price);
};

} // namespace jsonic
