export type TradeDirection = "LONG" | "SHORT" | "NEUTRAL";
export type SetupGrade = "CLASS A" | "CLASS B" | "SCAN";

export interface LegPowerPayload {
  wave: number;
  side: "BUY" | "SELL";
  bars_D: number;
  pct_move: number;
  slope_deg_S: number;
  power_X: number;
}

export interface DualScaleFibPayload {
  prz_lower: number;
  prz_upper: number;
  prz_center: number;
  prz_dist_pct: number;
  confluence_count: number;
  prz_confirmed: boolean;
  w5_w4: number;
  w5_w1: number;
  lin_382: number;
  log_382: number;
  lin_500: number;
  log_500: number;
  lin_618: number;
  log_618: number;
}

export interface TradeLevelsPayload {
  direction: TradeDirection;
  entry: number;
  sl1: number;
  hard_invalidation: number;
  tp1: number;
  tp2: number;
  tp3: number;
  rr_tp1: number;
  rr_tp2: number;
  rr_tp3: number;
}

export interface JsonicExportPayload {
  symbol: string;
  timeframe: "4h";
  last_price: number;
  change_24h_pct: number;
  volume_24h_usd: number;
  data_source: string;
  grade: SetupGrade;
  signal_state: string;
  pattern: string;
  alert: string;
  valid_elliott: boolean;
  ending_diagonal_overlap: boolean;
  truncated_w5: boolean;
  forming_w5: boolean;
  htf_macro: string;
  rsi_14: number;
  rsi_sma_14: number;
  rsi_divergence: boolean;
  trendline_break: boolean;
  score: {
    total: number;
    elliott: number;
    fib_prz: number;
    leg_power: number;
    momentum: number;
  };
  legs: LegPowerPayload[];
  dual_scale_fib?: DualScaleFibPayload;
  trade_levels?: TradeLevelsPayload;
}

export interface RiskSanityAudit {
  riskPct: number;
  rr1Valid: boolean;
  riskBounded: boolean;
  statusLabel: "INSTITUTIONAL PASS" | "REVIEW RISK";
}

export function auditTradeRiskSanity(payload: JsonicExportPayload): RiskSanityAudit {
  const tl = payload.trade_levels;
  if (!tl || tl.entry <= 0) {
    return { riskPct: 0, rr1Valid: false, riskBounded: false, statusLabel: "REVIEW RISK" };
  }
  const riskPct = (Math.abs(tl.entry - tl.sl1) / tl.entry) * 100;
  const rr1Valid = tl.rr_tp1 >= 1.35;
  const riskBounded = riskPct >= 0.75 && riskPct <= 7.0;
  return {
    riskPct,
    rr1Valid,
    riskBounded,
    statusLabel: rr1Valid && riskBounded ? "INSTITUTIONAL PASS" : "REVIEW RISK",
  };
}
