#include "jsonic_elliott.hpp"

#include <cassert>
#include <cmath>
#include <iostream>
#include <vector>

using namespace jsonic;

int main() {
    // 1. Dual-Scale Fib Linear vs Log Proof
    assert(std::abs(ElliottCoreEngine::fib_linear(100.0, 400.0, 0.5) - 250.0) < 1e-6);
    assert(std::abs(ElliottCoreEngine::fib_log(100.0, 400.0, 0.5) - 200.0) < 1e-6);
    assert(ElliottCoreEngine::fib_log(100.0, 400.0, 0.618) < ElliottCoreEngine::fib_linear(100.0, 400.0, 0.618));

    // 2. 4H Slope Scale Calibration avoids >75 deg saturation
    const auto leg = ElliottCoreEngine::compute_leg_power(3, 10, 100.0, 16, 125.0, 2.20);
    assert(leg.slope_deg_s < 70.0 && leg.slope_deg_s > 55.0);

    // 3. Canonical Clean 5-Wave Impulse passes all laws & alternation
    std::vector<Pivot> impulse = {
        {10, 1000, 300.0, true, 72.0},
        {22, 2000, 260.0, false, 45.0},
        {30, 3000, 286.0, true, 62.0},
        {50, 4000, 214.0, false, 24.0},
        {66, 5000, 238.0, true, 48.0},
        {84, 6000, 185.0, false, 31.0}
    };
    const auto imp_audit = ElliottCoreEngine::evaluate_elliott_audit(impulse);
    assert(imp_audit.is_valid_motive);
    assert(imp_audit.structure == WaveStructureType::CLEAN_IMPULSE);
    assert(imp_audit.guideline_alternation);
    assert(imp_audit.guideline_w3_extended);

    // 4. Contracting Triangle is strictly rejected
    std::vector<Pivot> triangle = {
        {10, 1000, 150.0, true, 65.0},
        {22, 2000, 100.0, false, 35.0},
        {34, 3000, 142.0, true, 58.0},
        {46, 4000, 110.0, false, 42.0},
        {58, 5000, 134.0, true, 54.0},
        {70, 6000, 118.0, false, 46.0}
    };
    const auto tri_audit = ElliottCoreEngine::evaluate_elliott_audit(triangle);
    assert(!tri_audit.is_valid_motive);
    assert(tri_audit.structure == WaveStructureType::CONTRACTING_TRIANGLE);

    // 5. Adaptive pip sizing for repriced altcoins (e.g., OP @ $0.0647)
    assert(ElliottCoreEngine::effective_pip_size(0.005, 0.0647) <= 0.0005);

    std::cout << "[PASS] All C++17 jsonic_native_core unit tests passed!\n";
    return 0;
}
