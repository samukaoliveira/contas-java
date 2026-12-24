package br.com.contas.service;

import br.com.contas.api.ApiModels.*;
import br.com.contas.api.LedgerModels.*;
import br.com.contas.domain.*;
import br.com.contas.repo.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.time.*;
import java.time.temporal.*;
import java.util.*;
import java.util.function.Predicate;

@Service @Transactional(readOnly=true)
public class LedgerService {
    private static final BigDecimal ZERO=new BigDecimal("0.00");
    private final AccountRepository accounts;
    private final CategoryRepository categories;
    private final EntryRepository entries;
    private final PaymentRepository payments;
    private final BudgetRepository budgets;
    private final AttachmentRepository attachments;
    private final SeriesRepository series;
    private final InvoiceRepository invoices;
    private final CarryRepository carries;
    private final AuditRepository audits;
    private final LedgerLockRepository locks;
    private final FinanceService finance;
    private final AuditService audit;
    public LedgerService(AccountRepository accounts,CategoryRepository categories,EntryRepository entries,
        PaymentRepository payments,BudgetRepository budgets,AttachmentRepository attachments,SeriesRepository series,
        InvoiceRepository invoices,CarryRepository carries,AuditRepository audits,LedgerLockRepository locks,
        FinanceService finance,AuditService audit) {
        this.accounts=accounts; this.categories=categories; this.entries=entries; this.payments=payments;
        this.budgets=budgets; this.attachments=attachments; this.series=series; this.invoices=invoices;
        this.carries=carries; this.audits=audits; this.locks=locks; this.finance=finance; this.audit=audit;
    }
    private void lock() { if (locks.lock(1)==null) throw new IllegalStateException("Trava ausente."); }
    private static ResponseStatusException missing(String name) { return new ResponseStatusException(HttpStatus.NOT_FOUND,name+" não encontrado."); }
    private static void conflict(String message) { throw new ResponseStatusException(HttpStatus.CONFLICT,message); }
    private FinancialAccount account(Long id) { return accounts.findById(id).orElseThrow(()->missing("Conta")); }
    private Category category(Long id) { return categories.findById(id).orElseThrow(()->missing("Categoria")); }
    private Entry entry(Long id) { return entries.findById(id).orElseThrow(()->missing("Lançamento")); }
    private BigDecimal balance(FinancialAccount a) {
        BigDecimal b=a.initialBalance;
        for (Entry e:entries.findAll()) if (e.account!=null && e.account.id.equals(a.id) && e.paid)
            b=b.add(e.kind==Kind.RECEITA?e.amount:e.amount.negate());
        for (Payment p:payments.findAll()) if (p.account!=null && p.account.id.equals(a.id)) b=b.subtract(p.amount);
        return b;
    }
    private AccountView view(FinancialAccount a) {
        return new AccountView(a.id,a.name,a.type,a.initialBalance,a.includeInTotal,a.archived,balance(a));
    }
    public List<AccountView> accounts() { return accounts.findAll().stream().map(this::view).toList(); }
    @Transactional public AccountView saveAccount(Long id,AccountInput in) {
        lock(); FinancialAccount a=id==null?new FinancialAccount():account(id);
        AccountView before=id==null?null:view(a);
        a.name=in.name().trim(); a.type=in.type(); a.initialBalance=in.initialBalance(); a.includeInTotal=in.includeInTotal();
        if (in.archived() && balance(a).signum()!=0) conflict("A conta precisa ter saldo zero para ser arquivada.");
        if (in.archived() && a.id!=null && series.findAll().stream().anyMatch(s->s.account!=null && s.account.id.equals(a.id)))
            conflict("Encerre as séries recorrentes desta conta antes de arquivá-la.");
        a.archived=in.archived(); accounts.save(a); AccountView after=view(a); audit.record(id==null?"ACCOUNT_CREATE":"ACCOUNT_UPDATE","Conta "+a.id,before,after);
        return after;
    }
    @Transactional public AccountView adjust(Long id,Adjustment in) {
        lock(); FinancialAccount a=account(id);
        if (a.archived) conflict("Conta arquivada.");
        BigDecimal diff=in.balance().subtract(balance(a));
        if (diff.signum()!=0) {
            finance.createEntry(new EntryInput("Ajuste de saldo",in.date(),diff.abs(),
                diff.signum()>0?Kind.RECEITA:Kind.DESPESA,true,in.date(),null,Repetition.UNICO,null,id,null,null));
            audit.record("ACCOUNT_ADJUST","Conta "+id+", diferença "+diff);
        }
        return view(a);
    }
    private CategoryView view(Category c) { return new CategoryView(c.id,c.name,c.color,c.parent==null?null:c.parent.id,c.archived); }
    public List<CategoryView> categories() { return categories.findAll().stream().map(this::view).toList(); }
    @Transactional public CategoryView saveCategory(Long id,CategoryInput in) {
        lock(); Category c=id==null?new Category():category(id);
        CategoryView before=id==null?null:view(c);
        Category parent=in.parentId()==null?null:category(in.parentId());
        if (parent!=null && (parent.parent!=null || Objects.equals(parent.id,id) || parent.archived))
            throw new IllegalArgumentException("Selecione uma categoria principal ativa.");
        if (in.archived() && id!=null && series.findAll().stream().anyMatch(t->t.category!=null && t.category.id.equals(id)))
            conflict("Encerre as séries recorrentes desta categoria antes de arquivá-la.");
        if (parent!=null && id!=null && categories.findAll().stream().anyMatch(x->x.parent!=null && x.parent.id.equals(id)))
            conflict("Uma categoria com subcategorias não pode virar subcategoria.");
        c.name=in.name().trim(); c.color=in.color(); c.parent=parent; c.archived=in.archived();
        categories.save(c); CategoryView after=view(c);
        audit.record(id==null?"CATEGORY_CREATE":"CATEGORY_UPDATE","Categoria "+c.id,before,after); return after;
    }
    @Transactional public void deleteCategory(Long id,Long replacementId) {
        lock(); Category c=category(id), replacement=category(replacementId);
        if (!c.archived) conflict("Arquive a categoria antes de excluí-la.");
        if (id.equals(replacementId) || replacement.archived || replacement.parent!=null)
            throw new IllegalArgumentException("Escolha uma categoria principal ativa diferente.");
        for (Entry e:entries.findAll()) if (e.category!=null && e.category.id.equals(id)) e.category=replacement;
        for (Series s:series.findAll()) if (s.category!=null && s.category.id.equals(id)) s.category=replacement;
        for (Category child:categories.findAll()) if (child.parent!=null && child.parent.id.equals(id)) child.parent=replacement;
        if (budgets.findAll().stream().anyMatch(b->b.category.id.equals(id)))
            conflict("Remova ou copie os limites desta categoria antes de excluí-la.");
        categories.delete(c); audit.record("CATEGORY_DELETE","Categoria "+id+", substituta "+replacementId);
    }
    @Transactional public BudgetView setBudget(Long categoryId,String month,BudgetInput in) {
        lock(); BillingCalendar.parse(month); Category c=category(categoryId);
        if (c.archived) conflict("Categoria arquivada.");
        Budget b=budgets.findAll().stream().filter(x->x.category.id.equals(categoryId) && x.month.equals(month)).findFirst().orElseGet(Budget::new);
        b.category=c; b.month=month; b.amount=in.amount(); budgets.save(b);
        audit.record("BUDGET_SET","Categoria "+categoryId+", mês "+month); return budgetView(b);
    }
    @Transactional public void deleteBudget(Long categoryId,String month) {
        lock(); BillingCalendar.parse(month);
        Budget b=budgets.findAll().stream().filter(x->x.category.id.equals(categoryId) && x.month.equals(month)).findFirst().orElseThrow(()->missing("Limite"));
        budgets.delete(b); audit.record("BUDGET_DELETE","Categoria "+categoryId+", mês "+month);
    }
    private boolean inCategory(Category item,Category root) {
        return item!=null && (item.id.equals(root.id) || item.parent!=null && item.parent.id.equals(root.id));
    }
    private BudgetView budgetView(Budget b) {
        BigDecimal paid=ZERO,pending=ZERO;
        for (Entry e:entries.findAll()) {
            if (e.hiddenFromInvoice || e.transferId!=null || e.kind!=Kind.DESPESA || !inCategory(e.category,b.category)) continue;
            // Budget uses purchase competence, including card purchases.
            if (!YearMonth.from(e.date).toString().equals(b.month)) continue;
            boolean settled=e.invoice==null?e.paid:finance.invoiceDetail(e.invoice.id).status().equals("PAGA");
            if (settled) paid=paid.add(e.amount); else pending=pending.add(e.amount);
        }
        return new BudgetView(b.category.id,b.month,b.amount,paid,pending,b.amount.subtract(paid));
    }
    @Transactional public BudgetSummary budgetSummary(String month) {
        YearMonth m=BillingCalendar.parse(month); finance.ensureSeries(m);
        List<Budget> bs=budgets.findAll().stream().filter(b->b.month.equals(month)).toList();
        BigDecimal roots=bs.stream().filter(b->b.category.parent==null).map(b->b.amount).reduce(ZERO,BigDecimal::add);
        return new BudgetSummary(month,roots,bs.stream().map(this::budgetView).toList());
    }
    @Transactional public BudgetSummary copyBudgets(String from,String to) {
        lock(); BillingCalendar.parse(from); BillingCalendar.parse(to);
        if (from.equals(to)) throw new IllegalArgumentException("Escolha meses diferentes.");
        List<Budget> source=budgets.findAll().stream().filter(b->b.month.equals(from)).toList();
        Set<Long> existing=new HashSet<>();
        budgets.findAll().stream().filter(b->b.month.equals(to)).forEach(b->existing.add(b.category.id));
        for (Budget b:source) if (!existing.contains(b.category.id) && !b.category.archived) {
            Budget n=new Budget(); n.category=b.category; n.month=to; n.amount=b.amount; budgets.save(n);
        }
        audit.record("BUDGET_COPY",from+" para "+to); return budgetSummary(to);
    }
    private EntryView view(Entry e) {
        Invoice i=e.invoice;
        return new EntryView(e.id,e.description,e.date,e.amount,e.kind,e.paid,e.settledOn,i==null?null:i.card.id,
            i==null?null:i.id,i==null?null:i.billingMonth,e.repetition,e.groupId,e.sequenceNo,e.totalCount,
            e.account==null?null:e.account.id,e.category==null?null:e.category.id,e.notes,e.transferId,e.externalReference,e.hiddenFromInvoice,e.frequency);
    }
    private Predicate<Entry> filter(Kind kind,Boolean paid,Long accountId,Long cardId,Long categoryId,String query) {
        return e->(kind==null || e.kind==kind) && (paid==null || (e.invoice==null?e.paid:
                finance.invoiceDetail(e.invoice.id).status().equals("PAGA"))==paid)
            && (accountId==null || e.account!=null && e.account.id.equals(accountId))
            && (cardId==null || e.invoice!=null && e.invoice.card.id.equals(cardId))
            && (categoryId==null || e.category!=null && inCategory(e.category,category(categoryId)))
            && (query==null || query.isBlank() || e.description.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)));
    }
    @Transactional public PageView<EntryView> listEntries(LocalDate from,LocalDate to,Kind kind,Boolean paid,
        Long accountId,Long cardId,Long categoryId,String query,String group,int page,int size,boolean excludeCards) {
        if (from.isAfter(to) || page<0 || size<1 || size>500) throw new IllegalArgumentException("Período ou paginação inválidos.");
        finance.ensureSeries(YearMonth.from(to));
        List<Entry> found=entries.findAll().stream().filter(e->!e.date.isBefore(from) && !e.date.isAfter(to))
            .filter(e->!excludeCards || e.invoice==null)
            .filter(filter(kind,paid,accountId,cardId,categoryId,query)).filter(e->group==null || e.groupId.equals(group))
            .sorted(Comparator.comparing((Entry e)->e.date).thenComparing(e->e.id)).toList();
        return new PageView<>(found.stream().skip((long)page*size).limit(size).map(this::view).toList(),page,size,found.size());
    }
    @Transactional public EntryView duplicate(Long id,LocalDate date) {
        lock(); Entry e=entry(id);
        if (e.transferId!=null) conflict("Duplique a transferência pelo formulário de transferência.");
        return finance.createEntry(new EntryInput(e.description,date==null?e.date:date,e.amount,e.kind,false,null,
            e.invoice==null?null:e.invoice.card.id,Repetition.UNICO,null,e.account==null?null:e.account.id,
            e.category==null?null:e.category.id,e.notes)).getFirst();
    }
    @Transactional public void bulk(BulkInput in) {
        lock();
        for (Long id:new LinkedHashSet<>(in.ids())) {
            Entry e=entry(id);
            if (e.transferId!=null || e.invoice!=null && in.paid()!=null)
                conflict("Transferências e pagamentos de fatura exigem a operação específica.");
            if (in.delete()) finance.deleteEntry(id,Scope.ATUAL);
            else {
                boolean paid=in.paid()==null?e.paid:in.paid();
                Long cat=in.categoryId()==null?(e.category==null?null:e.category.id):in.categoryId();
                finance.updateEntry(id,new EntryEdit(e.description,e.date,e.amount,e.kind,paid,
                    in.settledOn()==null?e.settledOn:in.settledOn(),e.account==null?null:e.account.id,cat,e.notes),Scope.ATUAL);
            }
        }
        audit.record("ENTRY_BULK","Quantidade "+in.ids().size());
    }
    public List<AttachmentView> attachments(Long entryId) {
        entry(entryId); return attachments.findByEntryId(entryId).stream()
            .map(a->new AttachmentView(a.id,a.filename,a.mediaType,a.data.length)).toList();
    }
    @Transactional public AttachmentView attach(Long entryId,String filename,String mediaType,byte[] bytes) {
        lock(); Entry e=entry(entryId);
        if (bytes.length==0 || bytes.length>5*1024*1024) throw new IllegalArgumentException("Arquivo vazio ou maior que 5 MB.");
        String safe=filename==null?"arquivo":filename.replace('\\','/'); safe=safe.substring(safe.lastIndexOf('/')+1).replaceAll("[\\p{Cntrl}]","_");
        if (safe.isBlank() || safe.length()>200) throw new IllegalArgumentException("Nome de arquivo inválido.");
        Attachment a=new Attachment(); a.entry=e; a.filename=safe;
        a.mediaType=mediaType!=null && Set.of("application/pdf","image/png","image/jpeg").contains(mediaType)?mediaType:"application/octet-stream";
        a.data=bytes; attachments.save(a); audit.record("ATTACHMENT_CREATE","Lançamento "+entryId+", arquivo "+a.id);
        return new AttachmentView(a.id,a.filename,a.mediaType,a.data.length);
    }
    public Attachment attachment(Long id) { return attachments.findById(id).orElseThrow(()->missing("Arquivo")); }
    @Transactional public void deleteAttachment(Long id) {
        lock(); attachments.delete(attachment(id)); audit.record("ATTACHMENT_DELETE","Arquivo "+id);
    }
    @Transactional public List<InvoiceSummary> invoiceList(Long cardId,YearMonth from,YearMonth to) {
        if (from.isAfter(to)) throw new IllegalArgumentException("Período inválido.");
        finance.ensureSeries(to);
        return invoices.findAll().stream().filter(i->(cardId==null || i.card.id.equals(cardId)) &&
            !BillingCalendar.parse(i.billingMonth).isBefore(from) && !BillingCalendar.parse(i.billingMonth).isAfter(to))
            .sorted(Comparator.comparing(i->i.billingMonth)).map(i->{
                InvoiceView v=finance.invoiceDetail(i.id);
                return new InvoiceSummary(v.id(),v.cardId(),v.month(),v.dueDate(),v.total(),v.paid(),v.outstanding(),v.status());
            }).toList();
    }
    public List<AuditView> audit(int page,int size) {
        if (page<0 || size<1 || size>500) throw new IllegalArgumentException("Paginação inválida.");
        return audits.findAll().stream().sorted(Comparator.comparing((AuditEvent a)->a.id).reversed())
            .skip((long)page*size).limit(size).map(a->new AuditView(a.id,a.time,a.actor,a.action,a.detail,a.beforeState,a.afterState)).toList();
    }
    @Transactional public void clear(String confirmation) {
        lock(); if (!"EXCLUIR MOVIMENTAÇÕES".equals(confirmation)) throw new IllegalArgumentException("Confirmação inválida.");
        series.deleteAll(); series.flush(); attachments.deleteAllInBatch(); payments.deleteAllInBatch();
        carries.deleteAllInBatch(); entries.deleteAllInBatch(); invoices.deleteAllInBatch();
        audit.record("LEDGER_CLEAR","Movimentações excluídas");
    }
    private String period(LocalDate d,String grouping) {
        return switch (grouping) {
            case "DIA" -> d.toString();
            case "SEMANA" -> d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString();
            case "MES" -> YearMonth.from(d).toString();
            case "ANO" -> Integer.toString(d.getYear());
            default -> throw new IllegalArgumentException("Agrupamento inválido.");
        };
    }
    private static class Totals {
        BigDecimal income=ZERO, expenses=ZERO;
        void add(Kind k,BigDecimal v) { if (k==Kind.RECEITA) income=income.add(v); else expenses=expenses.add(v); }
    }
    private void range(LocalDate from,LocalDate to) {
        if (from==null || to==null || from.isAfter(to) || from.getYear()<1900 || to.getYear()>9998 ||
            java.time.temporal.ChronoUnit.DAYS.between(from,to)>3660)
            throw new IllegalArgumentException("Informe um período de até dez anos.");
    }
    @Transactional public List<ReportRow> categoryReport(LocalDate from,LocalDate to,String grouping,
        boolean invoiceDate,Long categoryId,Long accountId,Long cardId,Boolean paid) {
        range(from,to); period(from,grouping); finance.ensureSeries(YearMonth.from(to));
        Category root=categoryId==null?null:category(categoryId);
        record Key(String period,Long id,String name,String color) {}
        Map<Key,Totals> result=new LinkedHashMap<>();
        for (Entry e:entries.findAll()) {
            if (e.hiddenFromInvoice || e.transferId!=null || accountId!=null && (e.account==null || !e.account.id.equals(accountId)) ||
                cardId!=null && (e.invoice==null || !e.invoice.card.id.equals(cardId)) ||
                root!=null && !inCategory(e.category,root)) continue;
            boolean settled=e.invoice==null?e.paid:finance.invoiceDetail(e.invoice.id).status().equals("PAGA");
            if (paid!=null && paid!=settled) continue;
            LocalDate d=invoiceDate && e.invoice!=null?e.invoice.dueDate:e.date;
            if (d.isBefore(from) || d.isAfter(to)) continue;
            Category c=e.category;
            Key k=new Key(period(d,grouping),c==null?null:c.id,c==null?"Sem categoria":c.name,c==null?"#8795a1":c.color);
            result.computeIfAbsent(k,x->new Totals()).add(e.kind,e.amount);
        }
        return result.entrySet().stream().sorted(Comparator.comparing(x->x.getKey().period()))
            .map(x->new ReportRow(x.getKey().period(),x.getKey().id(),x.getKey().name(),x.getKey().color(),
                x.getValue().income,x.getValue().expenses)).toList();
    }
    @Transactional public PeriodTotals periodTotals(LocalDate from,LocalDate to,Long accountId) {
        range(from,to); finance.ensureSeries(YearMonth.from(to));
        if (accountId!=null) account(accountId);
        BigDecimal previous=accounts.findAll().stream().filter(a->accountId==null?a.includeInTotal && !a.archived:a.id.equals(accountId))
            .map(a->a.initialBalance).reduce(ZERO,BigDecimal::add);
        BigDecimal ei=ZERO,ee=ZERO,ri=ZERO,re=ZERO;
        for (Entry e:entries.findAll()) {
            if (e.invoice!=null || e.hiddenFromInvoice ||
                (accountId==null?e.account!=null && (!e.account.includeInTotal || e.account.archived):
                    e.account==null || !e.account.id.equals(accountId))) continue;
            if (e.transferId==null && !e.date.isBefore(from) && !e.date.isAfter(to)) {
                if (e.kind==Kind.RECEITA) ei=ei.add(e.amount); else ee=ee.add(e.amount);
            }
            if (e.paid && e.settledOn!=null) {
                if (e.settledOn.isBefore(from)) previous=previous.add(e.kind==Kind.RECEITA?e.amount:e.amount.negate());
                else if (!e.settledOn.isAfter(to) && e.transferId==null) {
                    if (e.kind==Kind.RECEITA) ri=ri.add(e.amount); else re=re.add(e.amount);
                }
            }
        }
        for (Invoice i:invoices.findAll()) {
            if (accountId!=null && (i.card.paymentAccount==null || !i.card.paymentAccount.id.equals(accountId))) continue;
            if (accountId==null && i.card.paymentAccount!=null && (!i.card.paymentAccount.includeInTotal || i.card.paymentAccount.archived)) continue;
            if (!i.dueDate.isBefore(from) && !i.dueDate.isAfter(to)) {
                var v=finance.invoiceDetail(i.id);
                BigDecimal net=v.total().subtract(v.transferredOut());
                if (net.signum()<0) ei=ei.subtract(net); else ee=ee.add(net);
            }
        }
        for (Payment p:payments.findAll()) {
            if (accountId==null?p.account!=null && (!p.account.includeInTotal || p.account.archived):
                p.account==null || !p.account.id.equals(accountId)) continue;
            if (p.date.isBefore(from)) previous=previous.subtract(p.amount);
            else if (!p.date.isAfter(to)) re=re.add(p.amount);
        }
        return new PeriodTotals(from,to,ei,ee,ri,re,previous,previous.add(ei).subtract(ee));
    }
    @Transactional public List<BalancePoint> balances(LocalDate from,LocalDate to,String grouping,Long accountId) {
        range(from,to); period(from,grouping); finance.ensureSeries(YearMonth.from(to));
        if (accountId!=null) account(accountId);
        BigDecimal initial=accounts.findAll().stream().filter(a->accountId==null?a.includeInTotal && !a.archived:a.id.equals(accountId))
            .map(a->a.initialBalance).reduce(ZERO,BigDecimal::add);
        record Movement(LocalDate date,Kind kind,BigDecimal amount) {}
        List<Movement> moves=new ArrayList<>();
        for (Entry e:entries.findAll()) if (e.paid && e.settledOn!=null && e.invoice==null &&
            (accountId==null?e.account==null || e.account.includeInTotal && !e.account.archived:
             e.account!=null && e.account.id.equals(accountId))) moves.add(new Movement(e.settledOn,e.kind,e.amount));
        for (Payment p:payments.findAll()) if (accountId==null?p.account!=null && p.account.includeInTotal && !p.account.archived:
            p.account!=null && p.account.id.equals(accountId)) moves.add(new Movement(p.date,Kind.DESPESA,p.amount));
        BigDecimal running=initial;
        Map<String,Totals> groups=new TreeMap<>();
        for (Movement m:moves) {
            if (m.date().isBefore(from)) running=running.add(m.kind()==Kind.RECEITA?m.amount():m.amount().negate());
            else if (!m.date().isAfter(to)) groups.computeIfAbsent(period(m.date(),grouping),x->new Totals()).add(m.kind(),m.amount());
        }
        List<BalancePoint> result=new ArrayList<>();
        for (var g:groups.entrySet()) {
            running=running.add(g.getValue().income).subtract(g.getValue().expenses);
            result.add(new BalancePoint(g.getKey(),g.getValue().income,g.getValue().expenses,running));
        }
        return result;
    }
}
