'use strict';
let activeTab='home',searchPage=0,searchData=null,historyPage=0,historyRows=[];
const ledgerButton=(label,action,id='')=>'<button type="button" class="small" data-ledger-action="'+action+'" data-id="'+esc(id)+'">'+esc(label)+'</button>';
const optionList=(items,label='Todos')=>[['',label],...items];
const accountList=()=>accounts.filter(a=>!a.archived).map(a=>[a.id,a.name]);
const categoryList=()=>categories.filter(c=>!c.archived).map(c=>[c.id,c.name]);
const cardList=()=>cards.filter(c=>!c.archived).map(c=>[c.id,c.description]);
const monthStart=()=>$('month').value+'-01';
const monthEnd=()=>{let [y,m]=$('month').value.split('-').map(Number);return y+'-'+String(m).padStart(2,'0')+'-'+String(new Date(y,m,0).getDate()).padStart(2,'0')};
function drawLedger(){
 $('accounts').innerHTML=accounts.map(a=>'<article><h3>'+esc(a.name)+(a.archived?' · Arquivada':'')+'</h3><div>'+esc(a.type)+' · Saldo '+money(a.balance)+(a.includeInTotal?'':' · Fora do saldo geral')+'</div><div class="actions">'+ledgerButton('Editar','account',a.id)+ledgerButton('Ajustar saldo','adjust',a.id)+'</div></article>').join('')||'<p>Cadastre uma conta financeira.</p>';
 $('categories').innerHTML=categories.map(c=>'<article><h3><span class="colorDot" style="background:'+esc(c.color)+'"></span>'+esc(c.name)+(c.archived?' · Arquivada':'')+'</h3><div class="muted">'+(c.parentId?'Subcategoria de '+esc(categories.find(p=>p.id===c.parentId)?.name):'Categoria principal')+'</div><div class="actions">'+ledgerButton('Editar','category',c.id)+ledgerButton('Excluir','deleteCategory',c.id)+'</div></article>').join('')||'<p>Nenhuma categoria.</p>';
}
const originalRender=render;
render=function(){originalRender();drawLedger()};
function accountForm(a){
 modal(a?'Editar conta':'Nova conta',field('Nome','name','text',a?.name||'','required maxlength="80"')+
 select('Tipo','type',[['CHECKING','Conta corrente'],['SAVINGS','Poupança'],['OTHER','Outra'],['CREDIT_CARD','Cartão de crédito']],a?.type||'CHECKING')+
 field('Saldo inicial','initialBalance','number',a?.initialBalance??0,'required step=".01"')+
 check('Incluir no saldo geral','include',a?.includeInTotal??true)+check('Arquivada','archived',a?.archived),async f=>{
  await api('/accounts'+(a?'/'+a.id:''),a?'PUT':'POST',{name:f.get('name'),type:f.get('type'),initialBalance:Number(f.get('initialBalance')),includeInTotal:f.has('include'),archived:f.has('archived')});
 });
}
function categoryForm(c){
 const parents=optionList(categories.filter(x=>!x.archived&&!x.parentId&&x.id!==c?.id).map(x=>[x.id,x.name]),'Principal');
 modal(c?'Editar categoria':'Nova categoria',field('Nome','name','text',c?.name||'','required maxlength="80"')+
 field('Cor','color','color',c?.color||'#377da7')+select('Categoria principal','parentId',parents,c?.parentId||'')+
 check('Arquivada','archived',c?.archived),async f=>api('/categories'+(c?'/'+c.id:''),c?'PUT':'POST',
 {name:f.get('name'),color:f.get('color'),parentId:num(f.get('parentId')),archived:f.has('archived')}));
}
function transferForm(){
 modal('Nova transferência',select('Origem','from',optionList(accountList(),'Selecione'),'')+
 select('Destino','to',optionList(accountList(),'Selecione'),'')+field('Descrição','description','text','Transferência','required maxlength="120"')+
 field('Valor total ou mensal','amount','number','','required min=".01" step=".01"')+field('Data','date','date',today(),'required')+
 select('Repetição','repetition',[['UNICO','Única'],['FIXO','Mensal'],['PARCELADO','Parcelada']],'UNICO')+
 field('Parcelas','count','number',2,'min="2" max="360"')+
 select('Periodicidade do fixo','frequency',[['DIARIO','Diária'],['SEMANAL','Semanal'],['MENSAL','Mensal'],['ANUAL','Anual']],'MENSAL')+check('Liquidada','paid',false),
 async f=>{if(!f.get('from')||!f.get('to'))throw Error('Selecione as duas contas.');
 await api('/transfers','POST',{fromAccountId:num(f.get('from')),toAccountId:num(f.get('to')),description:f.get('description'),
 date:f.get('date'),amount:Number(f.get('amount')),paid:f.has('paid'),repetition:f.get('repetition'),count:Number(f.get('count')),frequency:f.get('frequency')});});
}
$('newAccount').onclick=()=>accountForm();
$('newCategory').onclick=()=>categoryForm();
$('newTransfer').onclick=transferForm;
function transferActions(e){
 modal('Transferência',select('Escopo da exclusão','scope',[['ATUAL','Somente esta'],['FUTUROS','Esta e próximas'],['TODOS','Série inteira']],'ATUAL')+
 '<p>Valor '+money(e.amount)+' · '+(e.paid?'Liquidada':'Pendente')+'</p>'+
 select('Operação','op',[['settle',e.paid?'Reverter liquidação':'Liquidar'],['delete','Excluir transferência']],'settle'),
 async f=>{if(f.get('op')==='delete')await api('/transfers/'+e.id+'?scope='+f.get('scope'),'DELETE');
 else await api('/transfers/'+e.id+'/settlement','PUT',{paid:!e.paid,date:today()});});
}
async function attachmentsForm(id){
 const files=await api('/entries/'+id+'/attachments');
 const html=files.map(f=>'<p>'+esc(f.filename)+' · '+f.size+' bytes '+ledgerButton('Baixar','download',f.id)+ledgerButton('Excluir','removeFile',f.id)+'</p>').join('')+
 '<label>Adicionar arquivo até 5 MB<input type="file" name="file" required></label>';
 modal('Comprovantes',html,async f=>{
  const data=new FormData();data.append('file',f.get('file'));
  const r=await fetch('/api/entries/'+id+'/attachments',{method:'POST',headers:await authHeaders('POST'),credentials:'same-origin',body:data});
  if(!r.ok)throw Error('Falha ao enviar o arquivo.');
 },'Enviar');
}
async function downloadFile(id){
 const r=await fetch('/api/attachments/'+id,{headers:await authHeaders('GET'),credentials:'same-origin'});if(!r.ok)throw Error('Falha ao baixar.');
 const blob=await r.blob(), url=URL.createObjectURL(blob), a=document.createElement('a');
 a.href=url;const h=r.headers.get('Content-Disposition')||'';
 const m=h.match(/filename\*=UTF-8''([^;]+)/i)||h.match(/filename="?([^";]+)"?/i);
 a.download=m?decodeURIComponent(m[1]):'arquivo';a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);
}
function searchFields(){
 $('searchFields').innerHTML=field('De','from','date',monthStart(),'required')+field('Até','to','date',monthEnd(),'required')+
 field('Descrição','query','text','')+select('Natureza','kind',[['','Todas'],['RECEITA','Receita'],['DESPESA','Despesa']],'')+
 select('Situação','paid',[['','Todas'],['true','Liquidado'],['false','Pendente']],'')+
 select('Categoria','categoryId',optionList(categoryList()),'');
}
function resetSearch(){
 searchData=null;searchPage=0;
 $('filters').open=false;$('search').hidden=true;$('entries').hidden=false;
 $('searchResults').innerHTML='';
}
$('filters').ontoggle=()=>{if($('filters').open)searchFields();else resetSearch()};
async function searchEntries(){
 const f=new FormData($('searchForm')), p=new URLSearchParams();
 for(const [k,v] of f)if(v)p.set(k,v);p.set('page',searchPage);p.set('size',50);
 p.set('excludeCards','true');
 if(selectedAccountId)p.set('accountId',selectedAccountId);
 const account=selectedAccountId, month=$('month').value;
 const result=await api('/entries?'+p);
 if(!$('filters').open || account!==selectedAccountId || month!==$('month').value)return;
 searchData=result;
 $('search').hidden=false;$('entries').hidden=true;
 $('searchResults').innerHTML='<article><div class="scroll"><table><thead><tr><th>Marcar</th><th>Data</th><th>Descrição</th><th>Valor</th><th>Ações</th></tr></thead><tbody>'+
 searchData.items.filter(e=>!e.cardId).map(e=>'<tr><td><input type="checkbox" data-select-entry="'+e.id+'" '+(e.transferId?'disabled':'')+'></td><td>'+dateBR(e.date)+'</td><td>'+entryDescription(e)+'</td><td>'+money(e.amount)+'</td><td>'+
 ledgerButton('Editar','editSearch',e.id)+ledgerButton('Duplicar','duplicate',e.id)+ledgerButton('Anexos','attachments',e.id)+'</td></tr>').join('')+'</tbody></table></div></article>';
 $('pageInfo').textContent='Página '+(searchPage+1)+' · '+searchData.total+' registros';
 $('searchPrev').disabled=searchPage===0;$('searchNext').disabled=(searchPage+1)*50>=searchData.total;
}
$('searchForm').onsubmit=e=>{e.preventDefault();searchPage=0;guarded(searchEntries)};
$('searchPrev').onclick=()=>{if(searchPage>0)searchPage--;guarded(searchEntries)};
$('searchNext').onclick=()=>{searchPage++;guarded(searchEntries)};
function bulk(deleteEntries){
 const ids=[...document.querySelectorAll('[data-select-entry]:checked')].map(x=>Number(x.dataset.selectEntry));
 if(!ids.length)return msg('Selecione lançamentos.');
 if(!confirm(deleteEntries?'Excluir os lançamentos selecionados?':'Liquidar os lançamentos selecionados?'))return;
 guarded(async()=>{await api('/entries/bulk','POST',{ids,delete:deleteEntries,paid:deleteEntries?null:true,settledOn:today()});await refresh()});
}
$('bulkPaid').onclick=()=>bulk(false);$('bulkDelete').onclick=()=>bulk(true);
function reportFields(){
 $('reportFields').innerHTML=field('De','from','date',monthStart(),'required')+field('Até','to','date',monthEnd(),'required')+
 select('Agrupar','grouping',[['MES','Mês'],['DIA','Dia'],['SEMANA','Semana'],['ANO','Ano']],'MES')+
 select('Data do cartão','invoiceDate',[['false','Compra'],['true','Fatura']],'false')+
 select('Categoria','categoryId',optionList(categoryList()),'')+select('Conta','accountId',optionList(accountList()),'')+
 select('Cartão','cardId',optionList(cardList()),'')+select('Situação','paid',[['','Todas'],['true','Liquidado'],['false','Pendente']],'');
}
async function reports(){
 const f=new FormData($('reportForm')), p=new URLSearchParams();
 for(const [k,v] of f)if(v)p.set(k,v);
 const rows=await api('/reports/categories?'+p);
 const q=new URLSearchParams({from:f.get('from'),to:f.get('to'),grouping:f.get('grouping')});
 if(f.get('accountId'))q.set('accountId',f.get('accountId'));
 const points=await api('/balances?'+q);
 const max=Math.max(1,...rows.map(r=>Number(r.expenses)));
 $('reportResults').innerHTML='<article><h3>Receitas e despesas por categoria</h3>'+rows.map(r=>
 '<div class="barrow"><span>'+esc(r.period)+' · '+esc(r.category)+'</span><div class="bartrack"><div class="bar" style="width:'+Math.max(0,Number(r.expenses)/max*100)+'%"></div></div><span>'+money(r.expenses)+'</span></div><div class="muted">Receita '+money(r.income)+'</div>').join('')+
 '</article><article><h3>Saldo por período</h3>'+points.map(p=>'<p>'+esc(p.period)+' · '+money(p.balance)+'</p>').join('')+'</article>';
}
$('reportForm').onsubmit=e=>{e.preventDefault();guarded(reports)};
$('listInvoices').onclick=()=>guarded(async()=>{
 const y=$('month').value.slice(0,4), rows=await api('/invoices?from='+y+'-01&to='+y+'-12');
 $('invoiceList').innerHTML=rows.map(i=>'<article>'+esc(cards.find(c=>c.id===i.cardId)?.description)+' · '+esc(i.month)+' · '+money(i.total)+' · '+esc(i.status)+' '+ledgerButton('Detalhes','invoiceDetail',i.id)+'</article>').join('')||'<p>Sem faturas.</p>';
});
let budgetData=null;
async function showBudgets(){
 budgetData=await api('/budgets/'+$('month').value);const include=$('showPending').checked;
 $('budgetResults').innerHTML='<article><h3>Limites principais '+money(budgetData.rootLimits)+'</h3>'+budgetData.budgets.map(b=>{
 const used=Number(b.paid)+(include?Number(b.pending):0);
 return '<p><strong>'+esc(categories.find(c=>c.id===b.categoryId)?.name)+'</strong> · '+money(used)+' de '+money(b.limit)+
 ' · Restante '+money(Number(b.limit)-used)+' '+ledgerButton('Excluir','deleteBudget',b.categoryId)+'</p>';
 }).join('')+'</article>';
}
$('showPending').onchange=()=>guarded(showBudgets);
$('newBudget').onclick=()=>modal('Definir limite',select('Categoria','categoryId',optionList(categoryList(),'Selecione'),'')+
 field('Limite do mês','amount','number','','required min=".01" step=".01"'),async f=>{
 if(!f.get('categoryId'))throw Error('Selecione uma categoria.');
 await api('/budgets/'+$('month').value+'/'+f.get('categoryId'),'PUT',{amount:Number(f.get('amount'))});await showBudgets();
});
$('copyBudgets').onclick=()=>guarded(async()=>{
 let [y,m]=$('month').value.split('-').map(Number), d=new Date(y,m-2,1);
 const from=d.getFullYear()+'-'+String(d.getMonth()+1).padStart(2,'0');
 await api('/budgets/copy?from='+from+'&to='+$('month').value,'POST');await showBudgets();
});
async function showHistory(reset=false){
 if(reset){historyPage=0;historyRows=[]}
 const rows=await api('/audit?page='+historyPage+'&size=50');historyRows.push(...rows);
 $('auditResults').innerHTML=historyRows.map(a=>'<article><strong>'+esc(a.action)+'</strong> · '+esc(a.actor)+' · '+esc(new Date(a.time).toLocaleString('pt-BR'))+
 '<div>'+esc(a.detail)+'</div>'+(a.beforeState?'<details><summary>Antes</summary><pre>'+esc(a.beforeState)+'</pre></details>':'')+
 (a.afterState?'<details><summary>Depois</summary><pre>'+esc(a.afterState)+'</pre></details>':'')+'</article>').join('')||'<p>Sem registros.</p>';
 $('auditNext').disabled=rows.length<50;
}
$('auditNext').onclick=()=>{historyPage++;guarded(()=>showHistory())};
$('clearMovements').onclick=()=>modal('Excluir movimentações',field('Digite EXCLUIR MOVIMENTAÇÕES','confirmation','text','','required'),
 async f=>{await api('/movements/clear','POST',{confirmation:f.get('confirmation')});await showHistory(true)},'Excluir');
async function tab(name){
 activeTab=name;document.querySelectorAll('.tab').forEach(x=>x.hidden=x.id!==name);
 document.querySelectorAll('[data-tab]').forEach(x=>x.setAttribute('aria-current',String(x.dataset.tab===name)));
 if(name==='ledger')drawLedger();
 if(name!=='home')resetSearch();
 $('period').hidden=name!=='home' && name!=='cardInvoice';
 $('newTransfer').hidden=name==='cardInvoice';
 if(name==='cardInvoice')renderInvoice();
 if(name==='reports')reportFields();
 if(name==='budgets')await showBudgets();
 if(name==='history')await showHistory(true);
}
document.querySelectorAll('[data-tab]').forEach(b=>b.onclick=()=>guarded(()=>tab(b.dataset.tab)));
document.addEventListener('click',ev=>{
 const b=ev.target.closest('[data-ledger-action], [data-action="attachments"], [data-action="transferAction"]');if(!b)return;
 const action=b.dataset.ledgerAction||b.dataset.action, id=Number(b.dataset.id);
 guarded(async()=>{
  if(action==='account')return accountForm(accounts.find(a=>a.id===id));
  if(action==='adjust')return modal('Ajustar saldo',field('Saldo desejado','balance','number',accounts.find(a=>a.id===id)?.balance,'required step=".01"')+field('Data','date','date',today(),'required'),
    async f=>api('/accounts/'+id+'/adjust','POST',{balance:Number(f.get('balance')),date:f.get('date')}));
  if(action==='category')return categoryForm(categories.find(c=>c.id===id));
  if(action==='deleteCategory'){
    const c=categories.find(x=>x.id===id);
    if(!c.archived)throw Error('Arquive a categoria antes de excluir.');
    const choices=optionList(categories.filter(x=>!x.archived&&!x.parentId&&x.id!==id).map(x=>[x.id,x.name]),'Selecione');
    return modal('Substituir categoria',select('Categoria substituta','replacementId',choices,''),
      async f=>{if(!f.get('replacementId'))throw Error('Selecione uma substituta.');await api('/categories/'+id+'?replacementId='+f.get('replacementId'),'DELETE')},'Excluir');
  }
  if(action==='transferAction')return transferActions(dashboard.entries.find(e=>e.id===id));
  if(action==='attachments')return attachmentsForm(id);
  if(action==='download')return downloadFile(id);
  if(action==='removeFile'){if(confirm('Excluir comprovante?')){await api('/attachments/'+id,'DELETE');$('dialog').close();await refresh()}return}
  if(action==='editSearch'){const e=searchData.items.find(e=>e.id===id);return e.transferId?transferActions(e):entryForm(e)}
  if(action==='duplicate'){await api('/entries/'+id+'/duplicate','POST');await refresh();return}
  if(action==='deleteBudget'){await api('/budgets/'+$('month').value+'/'+id,'DELETE');await showBudgets();return}
  if(action==='invoiceDetail'){
   const i=await api('/invoices/'+id);
   $('month').value=i.month;invoiceCardId=i.cardId;
   await refresh();await tab('cardInvoice');
  }
 });
});
