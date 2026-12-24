'use strict';
const $=id=>document.getElementById(id);
const esc=v=>String(v??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const money=n=>Number(n||0).toLocaleString('pt-BR',{style:'currency',currency:'BRL'});
const today=()=>{let d=new Date();return d.getFullYear()+'-'+String(d.getMonth()+1).padStart(2,'0')+'-'+String(d.getDate()).padStart(2,'0')};
const dateBR=d=>d?d.split('-').reverse().join('/'):'';
let space='',csrfToken=null,cards=[],accounts=[],categories=[],dashboard=null,submitAction=null;
let invoiceCardId=null, selectedAccountId;
$('month').value=today().slice(0,7);
function msg(s=''){$('message').textContent=s}
async function loadCsrf(){
 if(csrfToken)return csrfToken;
 const r=await fetch('/api/auth/csrf',{credentials:'same-origin'});
 if(!r.ok)throw Error('Não foi possível iniciar a autenticação.');
 csrfToken=await r.json();return csrfToken;
}
async function authHeaders(method='GET',body){
 const headers={...(space?{'X-Contas-Space':space}:{})};
 if(body!==undefined)headers['Content-Type']='application/json';
 if(!['GET','HEAD','OPTIONS','TRACE'].includes(method.toUpperCase())){
  const csrf=await loadCsrf();headers[csrf.headerName]=csrf.token;
 }
 return headers;
}
async function api(path,method='GET',body){
 const r=await fetch('/api'+path,{method,headers:await authHeaders(method,body),credentials:'same-origin',...(body!==undefined?{body:JSON.stringify(body)}:{})});
 if(r.status===401)throw Error('Sessão expirada. Entre novamente.');
 if(!r.ok){let detail=await r.json().catch(()=>({}));throw Error((detail.message||detail.detail||'Erro '+r.status)+(detail.fields?' '+detail.fields.join(', '):''))}
 return r.status===204?null:r.json();
}
function signOut(){resetWorkspace();space='';csrfToken=null;$('space').hidden=true;$('space').innerHTML='';$('username').value='';$('password').value='';$('login').hidden=false;$('workspace').hidden=true;$('logout').hidden=true}
async function guarded(fn){try{msg();await fn()}catch(e){msg(e.message)}}
async function refresh(){
 const month=$('month').value, currentSpace=space;
 const data=await Promise.all([api('/cards'),api('/accounts'),api('/categories'),api('/dashboard?month='+encodeURIComponent(month))]);
 if(month!==$('month').value || currentSpace!==space)return;
 [cards,accounts,categories,dashboard]=data;
 accounts.sort((a,b)=>a.id-b.id);
 const active=accounts.filter(a=>!a.archived);
 if(selectedAccountId===undefined || (selectedAccountId && !active.some(a=>a.id===selectedAccountId))){
  selectedAccountId=active.find(a=>a.type==='CHECKING')?.id;
 }
 $('selectedAccount').innerHTML='<option value="">Todas</option>'+active.map(a=>'<option value="'+a.id+'">'+esc(a.name)+'</option>').join('');
 $('selectedAccount').value=selectedAccountId??'';
 $('login').hidden=true;$('workspace').hidden=false;$('logout').hidden=false;render();
 if(searchData)await searchEntries();
}
$('login').onsubmit=e=>{e.preventDefault();guarded(async()=>{
 const csrf=await loadCsrf();
 const login=await fetch('/api/auth/login',{method:'POST',credentials:'same-origin',headers:{'Content-Type':'application/json',[csrf.headerName]:csrf.token},body:JSON.stringify({username:$('username').value.trim(),password:$('password').value})});
 if(!login.ok){const detail=await login.json().catch(()=>({}));throw Error(detail.message||detail.detail||'Usuário ou senha inválidos.')}
 csrfToken=null;await loadCsrf();
 const me=await api('/me');space=me.space;$('space').innerHTML=me.spaces.map(s=>'<option value="'+esc(s)+'">'+esc(s)+'</option>').join('');
 $('space').value=space;$('space').hidden=me.spaces.length<2;await refresh();
})};
function resetWorkspace(){
 selectedAccountId=undefined;invoiceCardId=null;
 resetSearch();tab('home');$('invoiceList').innerHTML='';
}
$('space').onchange=()=>{resetWorkspace();space=$('space').value;guarded(refresh)};
$('logout').onclick=()=>guarded(async()=>{await api('/auth/logout','POST');csrfToken=null;signOut();await loadCsrf();msg()});
(async()=>{try{const me=await api('/me');space=me.space;$('space').innerHTML=me.spaces.map(s=>'<option value="'+esc(s)+'">'+esc(s)+'</option>').join('');$('space').value=space;$('space').hidden=me.spaces.length<2;await refresh()}catch(_){}})();
function button(label,action,id,extra=''){return '<button type="button" class="small" data-action="'+action+'" data-id="'+id+'" '+extra+'>'+label+'</button>'}
function render(){
 const d=dashboard;
 $('summary').innerHTML=[['Receitas previstas',d.expectedIncome],['Despesas previstas',d.expectedExpenses],['Receitas realizadas',d.realizedIncome],['Despesas realizadas',d.realizedExpenses],['Saldo anterior',d.previousBalance],['Saldo previsto',d.projectedBalance],['Caixa liquidado',d.cashBalance]].map(([k,v])=>'<div class="metric">'+k+'<strong>'+money(v)+'</strong></div>').join('');
 renderEntries();
 if(activeTab==='cardInvoice')renderInvoice();
 $('cards').innerHTML=cards.map(c=>'<article><h3>'+esc(c.description)+(c.archived?' · Arquivado':'')+'</h3><div class="muted">Limite '+money(c.creditLimit)+' · Disponível '+money(c.availableLimit)+' · Fechamento '+c.closingDay+' · Vencimento '+c.dueDay+'</div><div class="actions">'+button('Fatura','cardInvoice',c.id)+button('Editar','editCard',c.id)+button('Excluir','deleteCard',c.id)+'</div></article>').join('')||'<p class="muted">Nenhum cartão cadastrado.</p>';
}
function repetitionLabel(e){
 if(e.repetition==='FIXO')return 'Fixo';
 return e.repetition==='PARCELADO'?'Parcelado '+e.sequence+'/'+e.count:'Único';
}
function entryDescription(e){
 const source=e.cardId?cards.find(c=>c.id===e.cardId)?.description:accounts.find(a=>a.id===e.accountId)?.name;
 return esc(e.description)+'<div class="muted">'+esc(source||'Sem conta')+' · '+repetitionLabel(e)+'</div>';
}
function entryRow(e){
 const actions=e.transferId?button('Transferência','transferAction',e.id):
  button('Editar','editEntry',e.id)+button('Duplicar','duplicateEntry',e.id)+button('Excluir','deleteEntry',e.id)+button('Anexos','attachments',e.id);
 const visibility=e.externalReference?button(e.hiddenFromInvoice?'Mostrar':'Ocultar','toggleExternal',e.id,'data-hidden="'+e.hiddenFromInvoice+'"'):'';
 return '<tr><td>'+dateBR(e.date)+'</td><td>'+entryDescription(e)+'</td><td>'+(e.kind==='DESPESA'?'− ':'+ ')+money(e.amount)+
  '</td><td>'+(e.cardId?(e.hiddenFromInvoice?'Oculto':'Na fatura'):e.paid?'Pago':'Pendente')+'</td><td>'+actions+
  (e.cardId?button('Mover','move',e.id):'')+visibility+'</td></tr>';
}
function entriesTable(rows){
 return '<article><div class="scroll"><table><thead><tr><th>Data</th><th>Descrição</th><th>Valor</th><th>Situação</th><th>Ações</th></tr></thead><tbody>'+rows+'</tbody></table></div></article>';
}
function renderEntries(){
 const rows=cards.map(c=>{
  const i=dashboard.invoices.find(invoice=>invoice.cardId===c.id);
  const due=i?.dueDate||dashboard.month+'-'+String(Math.min(c.dueDay,Number(monthEnd().slice(-2)))).padStart(2,'0');
  const status=i?({ABERTA:'Em aberto',PAGA:'Paga',PARCIAL:'Parcial',TRANSFERIDA:'Transferida'})[i.status]:'Sem lançamentos';
  return '<tr><td>'+dateBR(due)+'</td><td>Cartão '+esc(c.description)+'<div class="muted">Fatura do cartão</div></td><td>'+
   money(i?.total?-i.total:0)+'</td><td>'+esc(status)+'</td><td>'+(i?.outstanding>0?button('Pagar','pay',i.id):'')+button('Fatura','cardInvoice',c.id)+'</td></tr>';
 }).join('')+dashboard.entries.filter(e=>!e.cardId && (!selectedAccountId||e.accountId===selectedAccountId)).map(entryRow).join('');
 $('entries').innerHTML=rows?entriesTable(rows):'<p>Sem lançamentos neste mês.</p>';
}
function renderInvoice(){
 const i=dashboard.invoices.find(invoice=>invoice.cardId===invoiceCardId);
 const title='<h2>'+esc(cards.find(c=>c.id===invoiceCardId)?.description)+' · Fatura de '+esc(dashboard.month)+'</h2>';
 if(!i){$('invoiceDetails').innerHTML=title+'<p>Sem fatura neste mês.</p>';return}
 const actions=i.outgoingCarryId?button('Reverter saldo transferido','undoCarry',i.outgoingCarryId):
  i.outstanding>0?button('Pagar fatura','pay',i.id)+button('Transferir saldo','carry',i.id):'';
 $('invoiceDetails').innerHTML=title+'<article>Vencimento '+dateBR(i.dueDate)+' · Total '+money(i.total)+' · Pago '+money(i.paid)+' · Em aberto '+money(i.outstanding)+
  '<p>Despesas '+money(i.expenses)+' · Créditos '+money(i.credits)+' · Saldo anterior '+money(i.carry)+'</p>'+
  (i.transferredOut?'<p>Saldo transferido '+money(i.transferredOut)+'</p>':'')+actions+'</article>'+
  '<h3>Compras e créditos</h3>'+(i.entries.length?entriesTable(i.entries.map(entryRow).join('')):'<p>Sem compras nesta fatura.</p>')+
  '<h3>Pagamentos</h3>'+(i.payments.map(p=>'<p>'+dateBR(p.date)+' · '+money(p.amount)+' '+button('Excluir','deletePayment',p.id)+'</p>').join('')||'<p>Ainda não há pagamentos.</p>');
}
$('selectedAccount').onchange=()=>{
 selectedAccountId=num($('selectedAccount').value);
 renderEntries();
 if(searchData){searchPage=0;guarded(searchEntries)}
};
function modal(title,html,action,save='Salvar'){
 $('dialogTitle').textContent=title;$('fields').innerHTML=html;$('save').textContent=save;$('save').hidden=!action;submitAction=action;$('dialog').showModal();
}
const field=(label,name,type,value,attr='')=>'<label>'+label+'<input name="'+name+'" type="'+type+'" value="'+esc(value)+'" '+attr+'></label>';
const select=(label,name,opts,value)=>'<label>'+label+'<select name="'+name+'">'+opts.map(([v,t])=>'<option value="'+esc(v)+'" '+(String(v)===String(value)?'selected':'')+'>'+esc(t)+'</option>').join('')+'</select></label>';
const check=(label,name,value)=>'<label><input type="checkbox" name="'+name+'" '+(value?'checked':'')+'> '+label+'</label>';
$('cancel').onclick=()=>$('dialog').close();
$('editor').onsubmit=e=>{e.preventDefault();if(!submitAction)return;let form=new FormData(e.currentTarget);guarded(async()=>{await submitAction(form);$('dialog').close();await refresh()})};
const num=v=>v?Number(v):null;
const accountOptions=()=>[['','Sem conta'],...accounts.filter(a=>!a.archived).map(a=>[a.id,a.name])];
const categoryOptions=()=>[['','Sem categoria'],...categories.filter(c=>!c.archived).map(c=>[c.id,c.name])];
function cardForm(c){
 modal(c?'Editar cartão':'Novo cartão',field('Nome','description','text',c?.description||'','required maxlength="70"')+field('Limite','creditLimit','number',c?.creditLimit??0,'required min="0" step=".01"')+field('Dia de fechamento','closingDay','number',c?.closingDay??10,'required min="1" max="31"')+field('Dia de vencimento','dueDay','number',c?.dueDay??20,'required min="1" max="31"')+select('Conta de pagamento','paymentAccountId',accountOptions(),c?.paymentAccountId||'')+check('Arquivado','archived',c?.archived),async f=>{
  await api('/cards'+(c?'/'+c.id:''),c?'PUT':'POST',{description:f.get('description'),creditLimit:Number(f.get('creditLimit')),closingDay:Number(f.get('closingDay')),dueDay:Number(f.get('dueDay')),archived:f.has('archived'),paymentAccountId:num(f.get('paymentAccountId'))});
 });
}
function entryForm(e){
 let html=field('Descrição','description','text',e?.description||'','required maxlength="120"')+field(e?'Valor da ocorrência':'Valor total ou valor mensal','amount','number',e?.amount??'','required min=".01" step=".01"')+field('Data','date','date',e?.date||today(),'required')+select('Natureza','kind',[['DESPESA','Despesa'],['RECEITA','Receita ou crédito']],e?.kind||'DESPESA');
 html+=select('Categoria','categoryId',categoryOptions(),e?.categoryId||'')+field('Observações','notes','text',e?.notes||'','maxlength="2000"');
 if(e && !e.cardId)html+=select('Conta','accountId',accountOptions(),e.accountId||'');
 if(!e)html+=select('Conta','accountId',accountOptions(),activeTab==='cardInvoice'?'':selectedAccountId)+select('Cartão','cardId',[['','Sem cartão'],...cards.filter(c=>!c.archived).map(c=>[c.id,c.description])],activeTab==='cardInvoice'?invoiceCardId:'')+select('Repetição','repetition',[['UNICO','Único'],['FIXO','Fixo recorrente'],['PARCELADO','Parcelado']],'UNICO')+field('Quantidade de parcelas','count','number',2,'min="2" max="360"')+
 select('Periodicidade do fixo','frequency',[['DIARIO','Diária'],['SEMANAL','Semanal'],['MENSAL','Mensal'],['ANUAL','Anual']],'MENSAL');
 if(!e?.cardId)html+=check('Pago ou recebido','paid',e?.paid)+field('Data de liquidação (opcional)','settledOn','date',e?.settledOn||'');
 if(e && e.repetition!=='UNICO')html+=select('Aplicar alteração','scope',[['ATUAL','Somente este'],['FUTUROS','Este e próximos'],['TODOS','Série inteira']],'ATUAL');
 modal(e?'Editar lançamento':'Novo lançamento',html,async f=>{
  let body={description:f.get('description'),amount:Number(f.get('amount')),date:f.get('date'),kind:f.get('kind'),paid:f.has('paid'),settledOn:f.get('settledOn')||null,
    accountId:e?.cardId?null:num(f.get('accountId')),categoryId:num(f.get('categoryId')),notes:f.get('notes')||null};
  if(!e && body.accountId && f.get('cardId'))throw Error('Selecione conta ou cartão.');
  if(e)await api('/entries/'+e.id+'?scope='+(f.get('scope')||'ATUAL'),'PUT',body);
  else await api('/entries','POST',{...body,cardId:f.get('cardId')?Number(f.get('cardId')):null,repetition:f.get('repetition'),count:Number(f.get('count')),frequency:f.get('frequency')});
 });
 if(!e){
  const {cardId,accountId}=$('editor').elements;
  cardId.onchange=()=>{if(cardId.value)accountId.value=''};
  accountId.onchange=()=>{if(accountId.value)cardId.value=''};
 }
}
$('newCard').onclick=()=>cardForm();$('newEntry').onclick=()=>entryForm();
async function changePeriod(){
 if(!$('month').value){$('month').value=dashboard.month;return}
 const month=$('month').value;
 resetSearch();
 const page=$(activeTab);
 page.hidden=true;
 try{await refresh()}
 finally{
  if($('month').value===month){
   $('month').value=dashboard.month;
   if(page.id===activeTab)page.hidden=false;
  }
 }
}
function shift(n){
 const [y,m]=$('month').value.split('-').map(Number), d=new Date(y,m-1+n,1);
 $('month').value=d.getFullYear()+'-'+String(d.getMonth()+1).padStart(2,'0');
 guarded(changePeriod);
}
$('prev').onclick=()=>shift(-1);$('next').onclick=()=>shift(1);$('month').onchange=()=>guarded(changePeriod);
document.addEventListener('click',ev=>{
 const b=ev.target.closest('[data-action]');if(!b)return;
 const id=Number(b.dataset.id), action=b.dataset.action, e=dashboard?.entries.find(x=>x.id===id), c=cards.find(x=>x.id===id);
 if(action==='cardInvoice')return guarded(async()=>{invoiceCardId=id;await tab('cardInvoice')});
 if(action==='duplicateEntry')return guarded(async()=>{await api('/entries/'+id+'/duplicate','POST');await refresh()});
 if(action==='editCard')return cardForm(c);if(action==='editEntry')return entryForm(e);
 if(action==='deleteCard')return guarded(async()=>{if(confirm('Excluir cartão?')){await api('/cards/'+id,'DELETE');await refresh()}});
 if(action==='deleteEntry')return modal('Excluir lançamento',select('Escopo','scope',e.repetition==='UNICO'?[['ATUAL','Somente este']]:[['ATUAL','Somente este'],['FUTUROS','Este e próximos'],['TODOS','Série inteira']],'ATUAL'),async f=>api('/entries/'+id+'?scope='+f.get('scope'),'DELETE'),'Excluir');
 if(action==='move')return modal('Mover para outra fatura',select('Destino','offset',[[-1,'Anterior'],[1,'Próxima']],1),async f=>api('/entries/'+id+'/move?offset='+f.get('offset'),'POST'),'Mover');
 if(action==='pay')return guarded(async()=>{let i=await api('/invoices/'+id);modal('Pagar fatura',field('Valor em aberto '+money(i.outstanding),'amount','number',i.outstanding,'required min=".01" step=".01"')+field('Data do pagamento','date','date',today(),'required')+select('Conta de origem','accountId',accountOptions(),cards.find(c=>c.id===i.cardId)?.paymentAccountId||''),async f=>api('/invoices/'+id+'/payments','POST',{amount:Number(f.get('amount')),date:f.get('date'),accountId:num(f.get('accountId'))}),'Registrar pagamento')});
 if(action==='carry')return modal('Transferir saldo',field('Juros adicionais','interest','number',0,'required min="0" step=".01"'),async f=>api('/invoices/'+id+'/carry','POST',{interest:Number(f.get('interest'))}),'Transferir');
 if(action==='undoCarry')return guarded(async()=>{if(confirm('Reverter transferência de saldo?')){await api('/carries/'+id,'DELETE');await refresh()}});
 if(action==='toggleExternal')return guarded(async()=>{await api('/entries/'+id+'/visibility','PUT',{hidden:b.dataset.hidden!=='true'});$('dialog').close();await refresh()});
 if(action==='deletePayment')return guarded(async()=>{if(confirm('Excluir pagamento?')){await api('/payments/'+id,'DELETE');$('dialog').close();await refresh()}});
});
