const API="http://localhost:8080/api";let chart;
const money=n=>new Intl.NumberFormat("en-IN",{style:"currency",currency:"INR",maximumFractionDigits:0}).format(Number(n||0));
async function get(path,options={}){const r=await fetch(API+path,{headers:{"Content-Type":"application/json"},...options});if(!r.ok)throw Error(await r.text());return r.json()}
function safe(v){return String(v).replace(/[&<>"']/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]))}
async function load(){
 try{
  const [d,ins,daily]=await Promise.all([get("/dashboard"),get("/insights"),get("/analytics/daily")]);
  document.getElementById("totalValue").textContent=money(d.totalTransactionValue);
  document.getElementById("totalCount").textContent=d.totalTransactions;
  document.getElementById("successRate").textContent=d.successRate+"%";
  document.getElementById("failedCount").textContent=d.failedTransactions;
  document.getElementById("topMethod").textContent="Leading method: "+ins.topPaymentMethod;
  document.getElementById("insightText").textContent=ins.message;
  if(chart)chart.destroy();
  chart=new Chart(document.getElementById("salesChart"),{type:"line",data:{labels:daily.map(x=>x.date),datasets:[{data:daily.map(x=>Number(x.total)),borderColor:"#1769aa",backgroundColor:"rgba(23,105,170,.10)",fill:true,tension:.3}]},options:{plugins:{legend:{display:false}},scales:{y:{beginAtZero:true}}}});
  await loadRows();
 }catch(e){document.getElementById("answer").textContent="Could not load backend. Start Spring Boot and MySQL. "+e.message}
}
async function loadRows(){const s=document.getElementById("filter").value;const list=await get("/transactions"+(s?"?status="+s:""));document.getElementById("rows").innerHTML=list.map(t=>`<tr><td>${safe(t.referenceId)}</td><td>${safe(t.customerLabel)}</td><td>${safe(t.paymentMethod)}</td><td>${new Date(t.transactionTime).toLocaleString("en-IN")}</td><td>${money(t.amount)}</td><td class="${safe(t.status)} status">${safe(t.status)}</td></tr>`).join("")||'<tr><td colspan="6">No transactions found</td></tr>'}
document.getElementById("refresh").onclick=load;document.getElementById("filter").onchange=loadRows;
document.getElementById("askForm").onsubmit=async e=>{e.preventDefault();const out=document.getElementById("answer");out.textContent="Checking transaction data...";try{const r=await get("/assistant",{method:"POST",body:JSON.stringify({question:document.getElementById("question").value})});out.textContent=r.answer}catch(err){out.textContent="Assistant error: "+err.message}};
document.querySelectorAll(".chip").forEach(b=>b.onclick=()=>{document.getElementById("question").value=b.textContent;document.getElementById("askForm").requestSubmit()});
load();
