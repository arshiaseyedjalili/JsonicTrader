// Local-only, read-only inspector for the Android JSON export format.
// This does not fetch quotes, place orders, recommend trades, or persist input.
export const MAX_INPUT_BYTES = 1024 * 1024;
const TEXT_FIELDS = ['symbol', 'data_source', 'signal_state', 'pattern', 'alert', 'htf_macro'];
const NUMBER_FIELDS = ['last_price', 'change_24h_pct', 'volume_24h_usd', 'rsi_14', 'rsi_sma_14'];
const BOOLEAN_FIELDS = ['valid_elliott', 'ending_diagonal_overlap', 'truncated_w5', 'forming_w5', 'rsi_divergence', 'trendline_break'];
const SCORE_FIELDS = ['total', 'elliott', 'fib_prz', 'leg_power', 'momentum'];
const LEG_NUMBERS = ['wave', 'bars_D', 'pct_move', 'slope_deg_S', 'power_X'];
const FIB_NUMBERS = ['prz_lower', 'prz_upper', 'prz_center', 'prz_dist_pct', 'confluence_count', 'w5_w4', 'w5_w1', 'lin_382', 'log_382', 'lin_500', 'log_500', 'lin_618', 'log_618'];
const LEVEL_NUMBERS = ['entry', 'sl1', 'hard_invalidation', 'tp1', 'tp2', 'tp3', 'rr_tp1', 'rr_tp2', 'rr_tp3'];
const asObject = (value) => value !== null && typeof value === 'object' && !Array.isArray(value);
const finite = (value) => typeof value === 'number' && Number.isFinite(value);
export function inspectExport(source) {
  if (typeof source !== 'string' || !source.trim()) return { ok:false, errors:['Paste or choose an exported JSON file.'] };
  if (new TextEncoder().encode(source).byteLength > MAX_INPUT_BYTES) return { ok:false, errors:['File exceeds the 1 MiB inspection limit.'] };
  let raw;
  try { raw = JSON.parse(source); } catch { return { ok:false, errors:['Invalid JSON: check the syntax and try again.'] }; }
  if (!asObject(raw)) return { ok:false, errors:['Expected a single JSON object exported by the 4H companion.'] };
  const errors = [];
  const take = (obj, key, predicate, prefix = '') => {
    if (!Object.hasOwn(obj,key) || !predicate(obj[key])) { errors.push(`${prefix}${key}: missing or invalid value.`); return undefined; }
    return obj[key];
  };
  const takeFields = (obj, keys, predicate, prefix='') => Object.fromEntries(keys.map(k => [k,take(obj,k,predicate,prefix)]));
  const shortText = v => typeof v==='string' && v.length <= 512;
  const data = {...takeFields(raw,TEXT_FIELDS,shortText), ...takeFields(raw,NUMBER_FIELDS,finite), ...takeFields(raw,BOOLEAN_FIELDS,v=>typeof v==='boolean')};
  data.timeframe = take(raw,'timeframe',v=>v==='4h');
  data.grade = take(raw,'grade',v=>['CLASS A','CLASS B','SCAN'].includes(v));
  if (finite(data.last_price) && data.last_price < 0) errors.push('last_price: cannot be negative.');
  if (finite(data.volume_24h_usd) && data.volume_24h_usd < 0) errors.push('volume_24h_usd: cannot be negative.');
  for(const key of ['rsi_14','rsi_sma_14']) if(finite(data[key])&&(data[key]<0||data[key]>100))errors.push(`${key}: expected 0–100.`);
  const score = take(raw,'score',asObject); if(score) data.score=takeFields(score,SCORE_FIELDS,finite,'score.');
  const legs=take(raw,'legs',v=>Array.isArray(v)&&v.length<=200);
  if(legs) data.legs=legs.map((l,i)=>{if(!asObject(l)){errors.push(`legs[${i}]: expected object.`);return null;}const p=`legs[${i}].`;return {...takeFields(l,LEG_NUMBERS,finite,p),side:take(l,'side',v=>v==='BUY'||v==='SELL',p)};});
  if(Object.hasOwn(raw,'dual_scale_fib')&&raw.dual_scale_fib!==null){const f=take(raw,'dual_scale_fib',asObject);if(f)data.dual_scale_fib={...takeFields(f,FIB_NUMBERS,finite,'dual_scale_fib.'),prz_confirmed:take(f,'prz_confirmed',v=>typeof v==='boolean','dual_scale_fib.')};}
  if(Object.hasOwn(raw,'trade_levels')&&raw.trade_levels!==null){const l=take(raw,'trade_levels',asObject);if(l)data.trade_levels={...takeFields(l,LEVEL_NUMBERS,finite,'trade_levels.'),direction:take(l,'direction',v=>['LONG','SHORT','NEUTRAL'].includes(v),'trade_levels.')};}
  if(errors.length)return {ok:false,errors:errors.slice(0,30)};
  const notices=[];
  if(data.dual_scale_fib&&!(data.dual_scale_fib.prz_lower<=data.dual_scale_fib.prz_center&&data.dual_scale_fib.prz_center<=data.dual_scale_fib.prz_upper))notices.push('PRZ values are not ordered lower → center → upper. Review the export.');
  const l=data.trade_levels;
  if(l){
    const validOrder=l.direction==='LONG'?l.sl1<l.entry&&l.tp1>=l.entry&&l.tp2>=l.tp1&&l.tp3>=l.tp2:l.direction==='SHORT'?l.sl1>l.entry&&l.tp1<=l.entry&&l.tp2<=l.tp1&&l.tp3<=l.tp2:true;
    if(!validOrder)notices.push('Reported levels are inconsistent with the exported direction.');
    const distance=Math.abs(l.entry-l.sl1);
    if(l.entry>0&&distance>0){for(let i=1;i<=3;i++){const computed=Math.abs(l[`tp${i}`]-l.entry)/distance,reported=l[`rr_tp${i}`];if(Math.abs(computed-reported)>0.03*Math.max(1,computed))notices.push(`TP${i}: reported risk/reward differs from simple level arithmetic.`);}}
    else notices.push('Level arithmetic cannot be checked because the entry or stop distance is zero.');
  }
  return {ok:true,data,notices};
}
