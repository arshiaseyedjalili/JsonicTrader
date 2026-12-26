import {inspectExport,MAX_INPUT_BYTES} from './inspector.mjs';
const $=id=>document.getElementById(id);
const fmt=v=>typeof v==='number'?v.toLocaleString('en-US',{maximumFractionDigits:8}):String(v);
const node=(tag,text,cls)=>{const x=document.createElement(tag);if(text!==undefined)x.textContent=String(text);if(cls)x.className=cls;return x;};
const status=(text,type='')=>{ $('status').textContent=text;$('status').className=`status ${type}`; };
function rowList(target,entries){target.replaceChildren();for(const [k,v] of entries){target.append(node('dt',k),node('dd',fmt(v)));}}
function makeTable(target,headers,rows){const t=node('table');const h=node('thead'),hr=node('tr');for(const x of headers){const th=node('th',x);th.scope='col';hr.append(th);}h.append(hr);t.append(h);const b=node('tbody');for(const row of rows){const tr=node('tr');for(const item of row)tr.append(node('td',fmt(item)));b.append(tr);}t.append(b);target.replaceChildren(t);}
function clearResults(){ $('results').hidden=true;$('alerts').replaceChildren(); }
function render(){clearResults();const r=inspectExport($('payload').value);if(!r.ok){status('Unable to inspect this snapshot.','error');for(const e of r.errors)$('alerts').append(node('li',e));return;}const x=r.data;status('Snapshot schema validated. This is not a live feed.','ok');$('results').hidden=false;$('symbol').textContent=x.symbol;$('timeframe').textContent=x.timeframe.toUpperCase();$('price').textContent=fmt(x.last_price);$('grade').textContent=x.grade;$('source').textContent=x.data_source||'Not specified';$('state').textContent=x.signal_state||'Not specified';
 rowList($('market'),[['24h change (%)',x.change_24h_pct],['24h volume (USD)',x.volume_24h_usd],['RSI-14',x.rsi_14],['RSI SMA',x.rsi_sma_14],['Pattern',x.pattern],['Macro context',x.htf_macro],['Alert',x.alert]]);
 rowList($('score'),Object.entries(x.score).map(([k,v])=>[k.replaceAll('_',' '),v]));
 rowList($('flags'),[['Reported valid Elliott',x.valid_elliott],['Ending diagonal overlap',x.ending_diagonal_overlap],['Truncated wave 5',x.truncated_w5],['Forming wave 5',x.forming_w5],['RSI divergence',x.rsi_divergence],['Trendline break',x.trendline_break]].map(([k,v])=>[k,v?'Yes':'No']));
 if(x.legs.length)makeTable($('legs'),['Wave','Side','Bars (D)','Move %','Slope (°)','Power (X)'],x.legs.map(l=>[l.wave,l.side,l.bars_D,l.pct_move,l.slope_deg_S,l.power_X]));else $('legs').replaceChildren(node('p','No legs in this export.','muted'));
 for(const [id,key] of [['fib','dual_scale_fib'],['levels','trade_levels']]){const value=x[key];if(value)rowList($(id),Object.entries(value).map(([k,v])=>[k.replaceAll('_',' '),v]));else $(id).replaceChildren(node('dt','Not included'),node('dd','—'));}
 for(const notice of r.notices)$('alerts').append(node('li',notice));
 $('result-title').focus();
}
$('inspect').addEventListener('click',render);
$('clear').addEventListener('click',()=>{$('payload').value='';$('file').value='';clearResults();status('No snapshot loaded.');$('payload').focus();});
$('file').addEventListener('change',async()=>{const f=$('file').files[0];clearResults();if(!f)return;if(f.size>MAX_INPUT_BYTES){$('payload').value='';status('File exceeds the 1 MiB inspection limit.','error');return;}try{$('payload').value=await f.text();render();}catch{$('payload').value='';status('Could not read the selected file.','error');}});
