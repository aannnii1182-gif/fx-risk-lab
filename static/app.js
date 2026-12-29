const $ = id => document.getElementById(id);
const fmt = n => new Intl.NumberFormat("en-CN",{style:"currency",currency:"CNY"}).format(n);
let quote = null, gross = 0, limit = 0, busy = false, revision = 0;

function show(message, error=false) {
  $("message").textContent = message;
  $("message").classList.toggle("bad", error);
}
async function api(path, payload) {
  const response = await fetch(path, payload===undefined ? {} : {
    method:"POST", headers:{"Content-Type":"application/json"}, body:JSON.stringify(payload)
  });
  const data = await response.json();
  if (!response.ok) throw Error(typeof data.detail==="string" ? data.detail : "Invalid input or server error.");
  return data;
}
function clearQuote() {
  quote=null;
  $("execute").disabled=true;
  for (const id of ["mid","var","bidask","notional","vol","risk"]) $(id).textContent="—";
  $("pairText").textContent=$("pair").value+" · CNY per base unit";
  $("varLabel").textContent="CNY · Normal approximation";
  $("source").textContent="Data source: —";
}
function renderQuote(q) {
  $("mid").textContent=q.mid.toFixed(4);
  $("pairText").textContent=q.pair+" · CNY per base unit";
  $("var").textContent=fmt(q.var);
  $("varLabel").textContent="CNY · "+Math.round(q.confidence*100)+"% confidence";
  $("bidask").textContent=q.bid.toFixed(4)+" / "+q.ask.toFixed(4);
  $("notional").textContent=fmt(q.notional);
  $("vol").textContent=(q.vol*100).toFixed(3)+"%";
  $("risk").textContent=fmt(q.var);
  $("source").textContent=q.source+(q.as_of ? " · "+q.as_of+" · "+q.observations+" returns"+(q.cached?" · cached":"") : " · fixed illustrative assumptions");
}
async function load() {
  const state=await api("/api/state"); gross=state.gross_notional; limit=state.limit;
  $("dashboardTitle").textContent = "FX dealing dashboard · " +
    (state.backend || "V3 Python");
  $("util").textContent=fmt(gross);
  $("limitLabel").textContent="Gross limit: "+fmt(limit);
  $("remaining").textContent=fmt(Math.max(0,limit-gross));
  $("fill").value=limit>0?Math.min(100,gross/limit*100):0;
  $("trades").replaceChildren();
  for (const t of state.trades) {
    const tr=document.createElement("tr");
    for (const v of [t.id,t.pair,t.side,t.amount.toLocaleString(),t.rate.toFixed(4),fmt(t.notional),t.source||"Legacy",new Date(t.time).toLocaleTimeString(),t.status]) {
      const td=document.createElement("td"); td.textContent=v; tr.appendChild(td);
    }
    $("trades").appendChild(tr);
  }
  $("empty").hidden=state.trades.length>0;
}
function invalidate() {
  revision++; clearQuote(); show("Request a quote to start.");
}
$("ticket").addEventListener("input",invalidate);
$("ticket").addEventListener("submit",async e=>{
  e.preventDefault(); if(busy)return;
  busy=true; $("quoteBtn").disabled=true; clearQuote();
  const rev=revision;
  show("Requesting quote and calculating risk…");
  try {
    const q=await api("/api/quote",{
      pair:$("pair").value,side:$("side").value,amount:Number($("amount").value),
      confidence:Number($("confidence").value),data_mode:$("mode").value
    });
    if(rev!==revision)return;
    quote=q;renderQuote(q);$("execute").disabled=false;
    show("Simulated quote approved at "+q.rate.toFixed(4)+" · valid for 30 seconds.");
  } catch(e){if(rev===revision)show(e.message,true);}
  finally{busy=false;$("quoteBtn").disabled=false;}
});
$("execute").addEventListener("click",async()=>{
  if(!quote||busy)return;
  const id=quote.quote_id;busy=true;$("execute").disabled=true;$("quoteBtn").disabled=true;
  try{
    const trade=await api("/api/execute",{quote_id:id});
    clearQuote();await load();
    show(trade.id+" executed in simulation and saved to the database.");
  }catch(e){clearQuote();show(e.message,true);try{await load()}catch(_){}}
  finally{busy=false;$("quoteBtn").disabled=false;}
});
$("reset").addEventListener("click",()=>load().then(()=>{invalidate();show("Trade records refreshed.");}).catch(e=>show(e.message,true)));
setInterval(()=>{if(quote&&!busy&&Date.now()/1000>=quote.expires_at){invalidate();show("Quote expired. Request a new quote.",true);}},500);
load().catch(()=>show("Backend not connected. Start the application server and open its forwarded port.",true));
