package br.com.contas.service;

import br.com.contas.api.ApiModels.*;
import br.com.contas.api.LedgerModels.TransferInput;
import br.com.contas.api.LedgerModels.ExternalInput;
import br.com.contas.domain.*;
import br.com.contas.repo.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

@Service
@Transactional(readOnly=true)
public class FinanceService {
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private final CardRepository cards;
    private final InvoiceRepository invoices;
    private final EntryRepository entries;
    private final PaymentRepository payments;
    private final CarryRepository carries;
    private final LedgerLockRepository locks;
    private final AccountRepository accounts;
    private final CategoryRepository categories;
    private final SeriesRepository series;
    private final AuditService audit;
    public FinanceService(CardRepository cards, InvoiceRepository invoices, EntryRepository entries,
                          PaymentRepository payments, CarryRepository carries, LedgerLockRepository locks,
                          AccountRepository accounts, CategoryRepository categories, SeriesRepository series, AuditService audit) {
        this.cards=cards; this.invoices=invoices; this.entries=entries; this.payments=payments;
        this.carries=carries; this.locks=locks; this.accounts=accounts; this.categories=categories;
        this.series=series; this.audit=audit;
    }
    private void lock() {
        if (locks.lock(1)==null) throw new IllegalStateException("Registro de controle ausente.");
    }
    private static ResponseStatusException missing(String name) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, name+" não encontrado.");
    }
    private static void conflict(String message) {
        throw new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
    private Card card(Long id) { return cards.findById(id).orElseThrow(()->missing("Cartão")); }
    private Invoice invoice(Long id) { return invoices.findById(id).orElseThrow(()->missing("Fatura")); }
    private Entry entry(Long id) { return entries.findById(id).orElseThrow(()->missing("Lançamento")); }
    private CardView view(Card c) {
        BigDecimal used=invoices.findAll().stream().filter(i->i.card.id.equals(c.id))
            .map(i->invoiceView(i).outstanding()).reduce(ZERO,BigDecimal::add);
        return new CardView(c.id,c.description,c.creditLimit,c.closingDay,c.dueDay,c.archived,
            c.paymentAccount==null?null:c.paymentAccount.id,c.creditLimit.subtract(used));
    }
    public List<CardView> cards() { return cards.findAll().stream().map(this::view).toList(); }
    private FinancialAccount account(Long id) {
        return id==null?null:accounts.findById(id).orElseThrow(()->missing("Conta"));
    }
    private Category category(Long id) {
        return id==null?null:categories.findById(id).orElseThrow(()->missing("Categoria"));
    }
    private void active(FinancialAccount a,Category c) {
        if (a!=null && a.archived) conflict("Conta arquivada.");
        if (c!=null && c.archived) conflict("Categoria arquivada.");
    }
    @Transactional public CardView createCard(CardInput input) {
        lock(); Card c=new Card(); apply(c,input); cards.save(c); CardView result=view(c); audit.record("CARD_CREATE","Cartão "+c.id,null,result); return result;
    }
    @Transactional public CardView updateCard(Long id, CardInput input) {
        lock(); Card c=card(id); CardView before=view(c); apply(c,input); cards.save(c); CardView after=view(c);
        audit.record("CARD_UPDATE","Cartão "+id,before,after); return after;
    }
    private void apply(Card c, CardInput i) {
        c.description=i.description().trim(); c.creditLimit=i.creditLimit();
        c.closingDay=i.closingDay(); c.dueDay=i.dueDay(); c.archived=i.archived();
        c.paymentAccount=account(i.paymentAccountId()); active(c.paymentAccount,null);
        if (c.archived && c.id!=null && series.findAll().stream().anyMatch(t->t.card!=null && t.card.id.equals(c.id)))
            conflict("Encerre as séries recorrentes do cartão antes de arquivá-lo.");
    }
    @Transactional public void deleteCard(Long id) {
        lock(); Card c=card(id);
        if (invoices.existsByCardId(id)) conflict("Cartão com faturas deve ser arquivado.");
        if (!c.archived) conflict("Arquive o cartão antes de excluí-lo.");
        if (series.findAll().stream().anyMatch(s->s.card!=null && s.card.id.equals(id))) conflict("Cartão vinculado a uma série.");
        CardView before=view(c); cards.delete(c); audit.record("CARD_DELETE","Cartão "+id,before,null);
    }
    private Invoice getOrCreate(Card c, YearMonth month) {
        return invoices.findByCardIdAndBillingMonth(c.id,month.toString()).orElseGet(()->{
            Invoice i=new Invoice(); i.card=c; i.billingMonth=month.toString();
            i.dueDate=BillingCalendar.day(month,c.dueDay); return invoices.save(i);
        });
    }
    private void editable(Invoice i) {
        if (i!=null && (payments.existsByInvoiceId(i.id) || carries.findBySourceId(i.id).isPresent()))
            conflict("Fatura com pagamento ou saldo transferido. Reverta esses registros antes de alterar.");
    }
    private static void validDate(LocalDate d) {
        if (d==null || d.getYear()<1900 || d.getYear()>9998)
            throw new IllegalArgumentException("Data fora do intervalo de 1900 a 9998.");
    }
    private static LocalDate settlement(boolean paid, LocalDate date, LocalDate settled) {
        if (!paid) return null;
        LocalDate result=settled==null?date:settled; validDate(result); return result;
    }
    private Invoice forPurchase(Card c, LocalDate date) {
        YearMonth month=BillingCalendar.invoiceMonth(date,c.closingDay,c.dueDay);
        return getOrCreate(c,month);
    }
    @Transactional public List<EntryView> createEntry(EntryInput in) {
        lock(); validDate(in.date());
        int count=switch(in.repetition()) {
            case UNICO -> 1;
            case FIXO -> 1;
            case PARCELADO -> in.count()==null?0:in.count();
        };
        if (in.repetition()==Repetition.PARCELADO && (count<2 || count>360))
            throw new IllegalArgumentException("Informe de 2 a 360 parcelas.");
        Card c=in.cardId()==null?null:card(in.cardId());
        if (c!=null && c.archived) conflict("Cartão arquivado.");
        if (c!=null && in.accountId()!=null) throw new IllegalArgumentException("Escolha conta ou cartão.");
        FinancialAccount a=account(in.accountId()); Category cat=category(in.categoryId()); active(a,cat);
        String group=UUID.randomUUID().toString(); List<Entry> created=new ArrayList<>();
        if (in.repetition()==Repetition.PARCELADO && in.amount().movePointRight(2).longValueExact()<count)
            throw new IllegalArgumentException("O total deve permitir ao menos um centavo por parcela.");
        long cents=in.amount().movePointRight(2).longValueExact();
        long base=cents/count, remainder=cents%count;
        for (int n=0;n<count;n++) {
            LocalDate d=in.date().plusMonths(n); validDate(d);
            Entry e=new Entry(); e.description=in.description().trim(); e.date=d;
            e.amount=in.repetition()==Repetition.PARCELADO?
                BigDecimal.valueOf(base+(n==0?remainder:0),2):in.amount();
            e.kind=in.kind(); e.repetition=in.repetition(); e.frequency=in.frequency()==null?Frequency.MENSAL:in.frequency(); e.account=a; e.category=cat; e.notes=in.notes();
            e.groupId=group; e.sequenceNo=n+1; e.totalCount=in.repetition()==Repetition.FIXO?0:count;
            e.paid=c==null && in.paid(); 
            e.settledOn=c==null?settlement(e.paid,d,in.settledOn()==null?null:in.settledOn().plusMonths(n)):null;
            if (c!=null) { e.invoice=forPurchase(c,d); editable(e.invoice); }
            created.add(entries.save(e));
        }
        if (in.repetition()==Repetition.FIXO) {
            Series s=new Series(); s.id=group; s.startDate=in.date(); s.nextSequence=2;
            s.description=in.description().trim(); s.amount=in.amount(); s.kind=in.kind(); s.notes=in.notes();
            s.card=c; s.account=a; s.category=cat; s.frequency=in.frequency()==null?Frequency.MENSAL:in.frequency(); series.save(s);
        }
        audit.record("ENTRY_CREATE","Série "+group+", ocorrências "+count,null,view(created.getFirst()));
        return created.stream().map(this::view).toList();
    }
    // Materialize fixed entries as the requested period advances, using the original day of month.
    public void ensureSeries(YearMonth through) {
        lock();
        int generated=0;
        for (Series s:series.findAll()) {
            int firstSequence=s.nextSequence;
            while (!s.frequency.occurrence(s.startDate,s.nextSequence-1).isAfter(through.atEndOfMonth())) {
                if (++generated>10000) throw new IllegalArgumentException("Consulte períodos intermediários para expandir as séries.");
                int n=s.nextSequence; LocalDate d=s.frequency.occurrence(s.startDate,n-1); validDate(d);
                Entry e=new Entry(); e.description=s.description; e.amount=s.amount; e.kind=s.kind; e.date=d;
                e.repetition=Repetition.FIXO; e.frequency=s.frequency; e.groupId=s.id; e.sequenceNo=n; e.totalCount=0;
                e.account=s.account; e.category=s.category; e.notes=s.notes;
                if (s.card!=null) {
                    // Uma data ajustada para fevereiro pode cair do outro lado do fechamento.
                    // A série mensal avança uma fatura por mês, mesmo nesse caso.
                    e.invoice=s.frequency==Frequency.MENSAL
                        ? getOrCreate(s.card,BillingCalendar.invoiceMonth(s.startDate,s.card.closingDay,s.card.dueDay).plusMonths(n-1))
                        : forPurchase(s.card,d);
                    editable(e.invoice);
                }
                if (s.transferGroup!=null) e.transferId=s.transferGroup+":"+n;
                if (s.externalReference!=null) e.externalReference=s.externalReference+":"+n;
                entries.save(e); s.nextSequence++; series.save(s);
            }
            if (s.nextSequence!=firstSequence)
                audit.record("SERIES_EXPAND","Série "+s.id+", ocorrências "+firstSequence+" a "+(s.nextSequence-1));
        }
    }
    private List<Entry> scope(Entry e, Scope scope) {
        if (scope==Scope.ATUAL || e.repetition==Repetition.UNICO) return List.of(e);
        return entries.findByGroupIdOrderBySequenceNo(e.groupId).stream()
            .filter(x->scope==Scope.TODOS || x.sequenceNo>=e.sequenceNo).toList();
    }
    @Transactional public List<EntryView> updateEntry(Long id, EntryEdit in, Scope scope) {
        lock(); validDate(in.date()); Entry original=entry(id);
        if (original.transferId!=null) conflict("Use a operação de transferência para alterar este lançamento.");
        LocalDate originalDate=original.date;
        if (scope!=Scope.ATUAL && original.repetition!=Repetition.UNICO && !in.date().equals(originalDate))
            throw new IllegalArgumentException("Altere a data somente no escopo ATUAL.");
        List<Entry> selected=scope(original,scope);
        FinancialAccount a=account(in.accountId()); Category cat=category(in.categoryId()); active(a,cat);
        if (original.invoice!=null && a!=null) throw new IllegalArgumentException("Compra de cartão não aceita conta.");
        for (Entry e:selected) {
            editable(e.invoice);
            boolean onlyUnsettle=scope==Scope.ATUAL && !in.paid() && e.date.equals(in.date())
                && e.description.equals(in.description().trim()) && e.amount.compareTo(in.amount())==0 && e.kind==in.kind()
                && Objects.equals(e.account==null?null:e.account.id,in.accountId())
                && Objects.equals(e.category==null?null:e.category.id,in.categoryId()) && Objects.equals(e.notes,in.notes());
            if (e.paid && !onlyUnsettle) conflict("Reverta a liquidação antes de alterar o lançamento.");
        }
        EntryView before=view(original);
        for (Entry e:selected) {
            e.description=in.description().trim(); e.amount=in.amount(); e.kind=in.kind();
            e.account=a; e.category=cat; e.notes=in.notes();
            if (scope==Scope.ATUAL || original.repetition==Repetition.UNICO) {
                e.date=in.date();
                if (e.invoice!=null && !e.date.equals(originalDate)) {
                    e.invoice=forPurchase(e.invoice.card,e.date); editable(e.invoice);
                }
            }
            if (e.invoice==null) {
                e.paid=in.paid();
                e.settledOn=settlement(e.paid,e.date,in.settledOn()==null?null:
                    in.settledOn().plusMonths(e.sequenceNo-original.sequenceNo));
            }
            entries.save(e);
        }
        if (scope!=Scope.ATUAL) series.findById(original.groupId).ifPresent(s->{
            s.description=in.description().trim(); s.amount=in.amount(); s.kind=in.kind();
            s.account=a; s.category=cat; s.notes=in.notes(); series.save(s);
        });
        audit.record("ENTRY_UPDATE","Lançamento "+id+", escopo "+scope,before,view(original));
        return selected.stream().map(this::view).toList();
    }
    @Transactional public void deleteEntry(Long id, Scope scope) {
        lock(); Entry original=entry(id);
        if (original.transferId!=null) conflict("Use a operação de transferência para excluir este lançamento.");
        List<Entry> selected=scope(original,scope);
        for (Entry e:selected) { editable(e.invoice); if (e.paid) conflict("Reverta a liquidação antes de excluir."); }
        if (scope!=Scope.ATUAL) series.deleteById(original.groupId);
        EntryView before=view(original);
        entries.deleteAll(selected); audit.record("ENTRY_DELETE","Lançamento "+id+", escopo "+scope,before,null);
    }
    @Transactional public InvoiceView moveEntry(Long id, int offset) {
        lock();
        if (offset!=-1 && offset!=1) throw new IllegalArgumentException("Use -1 ou 1.");
        Entry e=entry(id);
        if (e.invoice==null) throw new IllegalArgumentException("Lançamento sem cartão.");
        editable(e.invoice); Card c=e.invoice.card;
        if (c.archived) conflict("Cartão arquivado.");
        Invoice target=getOrCreate(c,BillingCalendar.parse(e.invoice.billingMonth).plusMonths(offset));
        editable(target); e.invoice=target; entries.save(e); audit.record("ENTRY_MOVE","Lançamento "+id); return invoiceView(target);
    }
    private EntryView view(Entry e) {
        Invoice i=e.invoice;
        return new EntryView(e.id,e.description,e.date,e.amount,e.kind,e.paid,e.settledOn,
            i==null?null:i.card.id,i==null?null:i.id,i==null?null:i.billingMonth,
            e.repetition,e.groupId,e.sequenceNo,e.totalCount,e.account==null?null:e.account.id,
            e.category==null?null:e.category.id,e.notes,e.transferId,e.externalReference,e.hiddenFromInvoice,e.frequency);
    }
    private static BigDecimal sum(Collection<BigDecimal> values) {
        return values.stream().reduce(ZERO,BigDecimal::add);
    }
    private InvoiceView invoiceView(Invoice i) {
        List<Entry> es=entries.findByInvoiceId(i.id);
        BigDecimal expense=sum(es.stream().filter(e->!e.hiddenFromInvoice).filter(e->e.kind==Kind.DESPESA).map(e->e.amount).toList());
        BigDecimal credit=sum(es.stream().filter(e->!e.hiddenFromInvoice).filter(e->e.kind==Kind.RECEITA).map(e->e.amount).toList());
        BigDecimal carry=carries.findByTargetId(i.id).map(c->c.amount.add(c.interest)).orElse(ZERO);
        BigDecimal total=expense.subtract(credit).add(carry);
        List<Payment> ps=payments.findByInvoiceIdOrderByDate(i.id);
        BigDecimal paid=sum(ps.stream().map(p->p.amount).toList());
        Carry outgoing=carries.findBySourceId(i.id).orElse(null);
        BigDecimal transferred=outgoing==null?ZERO:outgoing.amount;
        return new InvoiceView(i.id,i.card.id,i.billingMonth,i.dueDate,expense,credit,carry,total,paid,
            total.subtract(paid).subtract(transferred).max(ZERO),transferred,outgoing==null?null:outgoing.id,es.stream().map(this::view).toList(),
            ps.stream().map(p->new PaymentView(p.id,p.date,p.amount,p.account==null?null:p.account.id)).toList(),
            transferred.signum()>0?"TRANSFERIDA":total.signum()<=0 || paid.compareTo(total)>=0?"PAGA":paid.signum()>0?"PARCIAL":"ABERTA");
    }
    public InvoiceView invoiceDetail(Long id) { return invoiceView(invoice(id)); }
    @Transactional public InvoiceView pay(Long id, PaymentInput in) {
        lock(); validDate(in.date()); Invoice i=invoice(id);
        ensureSeries(BillingCalendar.parse(i.billingMonth));
        if (carries.findBySourceId(id).isPresent()) conflict("Saldo já transferido para a próxima fatura.");
        InvoiceView v=invoiceView(i);
        if (in.amount().compareTo(v.outstanding())>0) conflict("Pagamento excede o saldo em aberto.");
        FinancialAccount a=in.accountId()==null?i.card.paymentAccount:account(in.accountId());
        if (a==null) throw new IllegalArgumentException("Informe a conta de pagamento.");
        active(a,null);
        Payment p=new Payment(); p.invoice=i; p.date=in.date(); p.amount=in.amount(); p.account=a; payments.save(p);
        audit.record("INVOICE_PAYMENT","Fatura "+id+", pagamento "+p.id);
        return invoiceView(i);
    }
    @Transactional public void deletePayment(Long id) {
        lock(); Payment p=payments.findById(id).orElseThrow(()->missing("Pagamento"));
        if (carries.findBySourceId(p.invoice.id).isPresent()) conflict("Reverta a transferência do saldo primeiro.");
        payments.delete(p); audit.record("PAYMENT_REVERSE","Pagamento "+id);
    }
    @Transactional public InvoiceView carryForward(Long id) { return carryForward(id,ZERO); }
    @Transactional public InvoiceView carryForward(Long id,BigDecimal interest) {
        if (interest==null || interest.signum()<0 || interest.scale()>2 || interest.precision()-interest.scale()>12)
            throw new IllegalArgumentException("Juros inválidos.");
        lock(); Invoice source=invoice(id);
        if (carries.findBySourceId(id).isPresent()) return invoiceView(source);
        BigDecimal balance=invoiceView(source).outstanding();
        if (balance.signum()<=0) conflict("Fatura sem saldo em aberto.");
        Invoice target=getOrCreate(source.card,BillingCalendar.parse(source.billingMonth).plusMonths(1));
        if (payments.existsByInvoiceId(target.id) || carries.findBySourceId(target.id).isPresent())
            conflict("A próxima fatura já possui pagamento ou saldo transferido.");
        Carry carry=new Carry(); carry.source=source; carry.target=target; carry.amount=balance; carry.interest=interest; carries.save(carry);
        audit.record("CARRY_CREATE","Fatura "+id+", transferência "+carry.id);
        return invoiceView(source);
    }
    @Transactional public void undoCarry(Long id) {
        lock(); Carry c=carries.findById(id).orElseThrow(()->missing("Transferência de saldo"));
        if (payments.existsByInvoiceId(c.target.id) || carries.findBySourceId(c.target.id).isPresent())
            conflict("Reverta pagamentos e transferências da fatura de destino primeiro.");
        carries.delete(c); audit.record("CARRY_REVERSE","Transferência "+id);
    }
    @Transactional public List<EntryView> externalEntry(ExternalInput in) {
        lock();
        if (in.entry().cardId()==null || in.reference().isBlank())
            throw new IllegalArgumentException("Informe cartão e referência externa.");
        if (entries.findAll().stream().anyMatch(e->e.externalReference!=null &&
            e.externalReference.startsWith(in.reference()+":"))) conflict("Referência externa já cadastrada.");
        List<EntryView> created=createEntry(in.entry());
        List<EntryView> result=new ArrayList<>();
        for (EntryView v:created) {
            Entry e=entry(v.id()); e.externalReference=in.reference()+":"+e.sequenceNo; entries.save(e); result.add(view(e));
        }
        if (in.entry().repetition()==Repetition.FIXO) {
            Series t=series.findById(created.getFirst().groupId()).orElseThrow();
            t.externalReference=in.reference(); series.save(t);
        }
        audit.record("EXTERNAL_ENTRY_CREATE","Referência "+in.reference()); return result;
    }
    @Transactional public EntryView hideExternal(Long id,boolean hidden) {
        lock(); Entry e=entry(id);
        if (e.externalReference==null || e.invoice==null) throw new IllegalArgumentException("Lançamento não é externo de cartão.");
        editable(e.invoice); e.hiddenFromInvoice=hidden; entries.save(e);
        audit.record("EXTERNAL_ENTRY_VISIBILITY","Lançamento "+id+", oculto "+hidden); return view(e);
    }
    @Transactional public List<EntryView> transfer(TransferInput in) {
        lock();
        if (in.fromAccountId().equals(in.toAccountId())) throw new IllegalArgumentException("Escolha contas diferentes.");
        FinancialAccount from=account(in.fromAccountId()), to=account(in.toAccountId());
        active(from,null); active(to,null);
        var outgoing=createEntry(new EntryInput(in.description(),in.date(),in.amount(),Kind.DESPESA,in.paid(),
            in.settledOn(),null,in.repetition(),in.count(),from.id,null,null,in.frequency()));
        var incoming=createEntry(new EntryInput(in.description(),in.date(),in.amount(),Kind.RECEITA,in.paid(),
            in.settledOn(),null,in.repetition(),in.count(),to.id,null,null,in.frequency()));
        String group=UUID.randomUUID().toString();
        List<Entry> result=new ArrayList<>();
        for (int n=0;n<outgoing.size();n++) {
            Entry debit=entry(outgoing.get(n).id()), credit=entry(incoming.get(n).id());
            debit.transferId=group+":"+(n+1); credit.transferId=debit.transferId;
            result.add(debit); result.add(credit);
        }
        if (in.repetition()==Repetition.FIXO) {
            for (var e:List.of(outgoing.getFirst(),incoming.getFirst())) {
                Series t=series.findById(e.groupId()).orElseThrow();
                t.transferGroup=group; t.transferSide=e.kind().name(); series.save(t);
            }
        }
        entries.saveAll(result); audit.record("TRANSFER_CREATE","Transferência "+group);
        return result.stream().map(this::view).toList();
    }
    @Transactional public void deleteTransfer(Long id, Scope scope) {
        lock(); Entry original=entry(id);
        if (original.transferId==null) throw new IllegalArgumentException("Lançamento não é transferência.");
        String[] parts=original.transferId.split(":"); int sequence=Integer.parseInt(parts[1]);
        List<Entry> selected=entries.findAll().stream().filter(e->e.transferId!=null &&
            e.transferId.startsWith(parts[0]+":") && (scope==Scope.TODOS ||
            scope==Scope.ATUAL && e.transferId.equals(original.transferId) ||
            scope==Scope.FUTUROS && Integer.parseInt(e.transferId.split(":")[1])>=sequence)).toList();
        if (selected.stream().anyMatch(e->e.paid)) conflict("Reverta a liquidação antes de excluir a transferência.");
        if (scope!=Scope.ATUAL) {
            for (Series t:series.findAll()) if (parts[0].equals(t.transferGroup)) series.delete(t);
        }
        entries.deleteAll(selected); audit.record("TRANSFER_DELETE","Transferência "+parts[0]+", "+scope);
    }
    @Transactional public void settleTransfer(Long id, boolean paid, LocalDate date) {
        lock(); Entry original=entry(id);
        if (original.transferId==null) throw new IllegalArgumentException("Lançamento não é transferência.");
        List<Entry> pair=entries.findAll().stream().filter(e->original.transferId.equals(e.transferId)).toList();
        for (Entry e:pair) { e.paid=paid; e.settledOn=settlement(paid,e.date,date); }
        entries.saveAll(pair); audit.record("TRANSFER_SETTLE","Transferência "+original.transferId+", pago "+paid);
    }
    @Transactional public Dashboard dashboard(YearMonth month) {
        ensureSeries(month);
        LocalDate start=month.atDay(1), end=month.plusMonths(1).atDay(1);
        List<Entry> monthEntries=entries.forMonth(start,end,month.toString());
        List<InvoiceView> iv=invoices.findByBillingMonth(month.toString()).stream().map(this::invoiceView).toList();
        // Fluxo de caixa usa despesas sem cartão e o total líquido das faturas na competência de vencimento.
        List<Entry> all=entries.findAll();
        BigDecimal ei=ZERO, ee=ZERO, ri=ZERO, re=ZERO, prev=ZERO, cash=ZERO;
        for (FinancialAccount a:accounts.findAll()) if (a.includeInTotal && !a.archived) {
            prev=prev.add(a.initialBalance); cash=cash.add(a.initialBalance);
        }
        for (Entry e:all) {
            if (e.invoice!=null) continue;
            if (e.account!=null && (!e.account.includeInTotal || e.account.archived)) continue;
            if (e.transferId!=null) continue;
            if (!e.date.isBefore(start) && e.date.isBefore(end)) {
                if (e.kind==Kind.RECEITA) ei=ei.add(e.amount); else ee=ee.add(e.amount);
            }
            if (e.paid && e.settledOn!=null) {
                BigDecimal signed=e.kind==Kind.RECEITA?e.amount:e.amount.negate();
                if (e.settledOn.isBefore(start)) prev=prev.add(signed);
                cash=cash.add(signed);
                if (!e.settledOn.isBefore(start) && e.settledOn.isBefore(end)) {
                    if (e.kind==Kind.RECEITA) ri=ri.add(e.amount); else re=re.add(e.amount);
                }
            }
        }
        for (Entry e:all) if (e.transferId!=null && e.paid && e.settledOn!=null &&
                e.account!=null && e.account.includeInTotal && !e.account.archived) {
            BigDecimal signed=e.kind==Kind.RECEITA?e.amount:e.amount.negate();
            cash=cash.add(signed); if (e.settledOn.isBefore(start)) prev=prev.add(signed);
        }
        for (InvoiceView i:iv) ee=ee.add(i.total().subtract(i.transferredOut()).max(ZERO));
        for (Payment p:payments.findAll()) {
            if (p.account!=null && (!p.account.includeInTotal || p.account.archived)) continue;
            if (p.date.isBefore(start)) prev=prev.subtract(p.amount);
            cash=cash.subtract(p.amount);
            if (!p.date.isBefore(start) && p.date.isBefore(end)) re=re.add(p.amount);
        }
        return new Dashboard(month.toString(),ei,ee,ri,re,prev,prev.add(ei).subtract(ee),cash,
            monthEntries.stream().map(this::view).toList(),iv);
    }
}
