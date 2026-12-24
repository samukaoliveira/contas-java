package br.com.contas;
import br.com.contas.api.ApiModels.*;
import br.com.contas.api.LedgerModels.*;
import br.com.contas.service.LedgerService;
import br.com.contas.domain.*;
import br.com.contas.repo.*;
import br.com.contas.service.FinanceService;
import java.math.BigDecimal;
import java.time.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:testcontas;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "contas.api-token=test-token"})
@AutoConfigureMockMvc
@Transactional
class FinanceIntegrationTest {
    @Autowired FinanceService service;
    @Autowired LedgerService ledger;
    @Autowired MockMvc mvc;
    @Autowired InvoiceRepository invoices;
    @Autowired EntryRepository entries;
    static BigDecimal m(String s) { return new BigDecimal(s); }
    static CardInput card() { return new CardInput("Teste",m("5000.00"),10,20,false); }
    EntryInput input(Long card, Repetition r, Integer count, LocalDate date) {
        return new EntryInput("Compra",date,m("100.00"),Kind.DESPESA,false,null,card,r,count);
    }
    @Test void invoicePaymentAndCarryAreNotIncome() {
        Long card=service.createCard(card()).id();
        var e=service.createEntry(input(card,Repetition.UNICO,null,LocalDate.of(2026,12,5))).getFirst();
        assertEquals("2026-12",e.invoiceMonth());
        Long account=ledger.saveAccount(null,new AccountInput("Banco",AccountType.CHECKING,m("1000.00"),true,false)).id();
        var paid=service.pay(e.invoiceId(),new PaymentInput(LocalDate.of(2026,12,20),m("40.00"),account));
        assertEquals(m("960.00"),ledger.accounts().getFirst().balance());
        assertEquals(m("60.00"),paid.outstanding());
        var source=service.carryForward(e.invoiceId());
        assertNotNull(source.outgoingCarryId());
        assertEquals(source.outgoingCarryId(),service.carryForward(e.invoiceId()).outgoingCarryId());
        var next=service.dashboard(YearMonth.of(2027,1)).invoices().getFirst();
        assertEquals(m("60.00"),next.carry());
        var dash=service.dashboard(YearMonth.of(2026,12));
        assertEquals(m("0.00"),dash.realizedIncome());
        assertEquals(m("40.00"),dash.realizedExpenses());
        service.undoCarry(source.outgoingCarryId());
        assertEquals(m("0.00"),service.dashboard(YearMonth.of(2027,1)).invoices().getFirst().carry());
    }
    @Test void installmentDatesPreserveOriginalDayAndScopes() {
        var es=service.createEntry(input(null,Repetition.PARCELADO,3,LocalDate.of(2025,1,31)));
        assertEquals(LocalDate.of(2025,2,28),es.get(1).date());
        assertEquals(LocalDate.of(2025,3,31),es.get(2).date());
        var edit=new EntryEdit("Nova",es.get(1).date(),m("80.00"),Kind.DESPESA,false,null);
        var changed=service.updateEntry(es.get(1).id(),edit,Scope.FUTUROS);
        assertEquals(2,changed.size());
        assertEquals(m("33.34"),service.dashboard(YearMonth.of(2025,1)).entries().getFirst().amount());
        assertEquals(m("80.00"),service.dashboard(YearMonth.of(2025,3)).entries().getFirst().amount());
        service.deleteEntry(es.get(1).id(),Scope.FUTUROS);
        assertEquals(1,entries.count());
    }
    @Test void fixedContinuesAcrossYearsAndIsIdempotent() {
        Long card=service.createCard(card()).id();
        var es=service.createEntry(input(card,Repetition.FIXO,null,LocalDate.of(2026,11,11)));
        assertEquals(1,es.size());
        var january=service.dashboard(YearMonth.of(2027,1));
        assertEquals(1,january.entries().size());
        long n=entries.count();
        service.dashboard(YearMonth.of(2027,1));
        assertEquals(n,entries.count());
    }
    @Test void monthlyAccountEntriesKeepTheirOriginalDayAfterFebruary() {
        Long account=ledger.saveAccount(null,new AccountInput("Principal",AccountType.CHECKING,m("0.00"),true,false)).id();
        for (int year : new int[]{2024,2025}) {
            for (int day=29;day<=31;day++) {
                var first=service.createEntry(new EntryInput("Mensal",LocalDate.of(year,1,day),m("10.00"),Kind.DESPESA,
                    false,null,null,Repetition.FIXO,null,account,null,null)).getFirst();
                var feb=YearMonth.of(year,2);
                var march=service.dashboard(feb.plusMonths(1)).entries().stream()
                    .filter(e->first.groupId().equals(e.groupId())).toList();
                assertEquals(1,march.size());
                assertEquals(LocalDate.of(year,3,day),march.getFirst().date());
                var february=service.dashboard(feb).entries().stream().filter(e->first.groupId().equals(e.groupId())).toList();
                assertEquals(1,february.size());
                assertEquals(feb.atEndOfMonth(),february.getFirst().date());
                assertEquals(2,february.getFirst().sequence());
            }
        }
    }
    @Test void monthlyCardEntryStaysInConsecutiveInvoicesWhenFebruaryShortensTheCycle() {
        Long card=service.createCard(new CardInput("Cartão",m("5000.00"),29,31,false)).id();
        service.createEntry(input(card,Repetition.FIXO,null,LocalDate.of(2025,1,29)));
        service.createEntry(input(card,Repetition.FIXO,null,LocalDate.of(2025,1,31)));
        var march=service.dashboard(YearMonth.of(2025,3));
        var february=service.dashboard(YearMonth.of(2025,2));
        assertEquals(1,february.invoices().size());
        assertEquals(LocalDate.of(2025,2,28),february.invoices().getFirst().dueDate());
        assertEquals(m("200.00"),february.invoices().getFirst().total());
        assertEquals(m("200.00"),march.invoices().getFirst().total());
        assertEquals(LocalDate.of(2025,2,28),march.entries().getFirst().date());
        assertEquals(LocalDate.of(2025,3,29),march.entries().getLast().date());
    }
    @Test void accountSearchExcludesCardPurchasesBeforePagination() throws Exception {
        Long card=service.createCard(card()).id();
        service.createEntry(input(card,Repetition.UNICO,null,LocalDate.of(2025,2,1)));
        var accountEntry=service.createEntry(input(null,Repetition.UNICO,null,LocalDate.of(2025,2,2))).getFirst();
        mvc.perform(get("/api/entries").header("Authorization","Bearer test-token")
            .param("from","2025-02-01").param("to","2025-02-28").param("excludeCards","true").param("size","1"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
            .andExpect(jsonPath("$.items[0].id").value(accountEntry.id()));
    }
    @Test void installmentUsesTotalAndProtectsSettledEntries() {
        var es=service.createEntry(input(null,Repetition.PARCELADO,3,LocalDate.of(2026,12,31)));
        assertEquals(m("33.34"),es.getFirst().amount());
        assertEquals(m("33.33"),es.get(1).amount());
        assertEquals(LocalDate.of(2027,2,28),es.get(2).date());
        service.updateEntry(es.getFirst().id(),new EntryEdit("Compra",es.getFirst().date(),m("33.34"),Kind.DESPESA,true,es.getFirst().date()),Scope.ATUAL);
        assertThrows(ResponseStatusException.class,()->service.deleteEntry(es.getFirst().id(),Scope.ATUAL));
    }
    @Test void accountsTransfersBudgetsAndReports() {
        Long a=ledger.saveAccount(null,new AccountInput("Origem",AccountType.CHECKING,m("500.00"),true,false)).id();
        Long b=ledger.saveAccount(null,new AccountInput("Destino",AccountType.SAVINGS,m("0.00"),true,false)).id();
        Long cat=ledger.saveCategory(null,new CategoryInput("Casa","#123456",null,false)).id();
        Long sub=ledger.saveCategory(null,new CategoryInput("Luz","#abcdef",cat,false)).id();
        ledger.setBudget(cat,"2026-12",new BudgetInput(m("100.00")));
        service.createEntry(new EntryInput("Energia",LocalDate.of(2026,12,5),m("20.00"),Kind.DESPESA,true,
            LocalDate.of(2026,12,5),null,Repetition.UNICO,null,a,sub,"Conta de luz"));
        var pair=service.transfer(new TransferInput(a,b,"Transferência",LocalDate.of(2026,12,6),m("100.00"),true,
            LocalDate.of(2026,12,6),Repetition.UNICO,null));
        assertEquals(2,pair.size());
        assertEquals(m("380.00"),ledger.accounts().stream().filter(x->x.id().equals(a)).findFirst().orElseThrow().balance());
        assertEquals(m("100.00"),ledger.accounts().stream().filter(x->x.id().equals(b)).findFirst().orElseThrow().balance());
        var budget=ledger.budgetSummary("2026-12");
        assertEquals(m("20.00"),budget.budgets().getFirst().paid());
        var report=ledger.categoryReport(LocalDate.of(2026,12,1),LocalDate.of(2026,12,31),"MES",false,null,null,null,null);
        assertEquals(1,report.size());
        assertEquals(m("20.00"),report.getFirst().expenses());
        assertFalse(ledger.audit(0,100).isEmpty());
    }
    @Test void attachmentsAndExternalVisibility() {
        Long card=service.createCard(card()).id();
        var ext=service.externalEntry(new ExternalInput("bank-1",input(card,Repetition.UNICO,null,LocalDate.of(2026,12,5)))).getFirst();
        assertEquals(m("100.00"),service.invoiceDetail(ext.invoiceId()).total());
        service.hideExternal(ext.id(),true);
        assertEquals(0,service.invoiceDetail(ext.invoiceId()).total().compareTo(BigDecimal.ZERO));
        service.hideExternal(ext.id(),false);
        var file=ledger.attach(ext.id(),"comprovante.pdf","application/pdf",new byte[]{1,2,3});
        assertEquals(3,ledger.attachment(file.id()).data.length);
        ledger.deleteAttachment(file.id());
        assertTrue(ledger.attachments(ext.id()).isEmpty());
    }
    @Test void weeklyRecurrenceAndTransferSeries() {
        var date=LocalDate.of(2026,12,28);
        var e=service.createEntry(new EntryInput("Semanal",date,m("10.00"),Kind.DESPESA,false,null,null,
            Repetition.FIXO,null,null,null,null,Frequency.SEMANAL)).getFirst();
        var jan=service.dashboard(YearMonth.of(2027,1)).entries().stream()
            .filter(x->x.groupId().equals(e.groupId())).toList();
        assertEquals(4,jan.size());
        assertEquals(LocalDate.of(2027,1,4),jan.getFirst().date());
        service.deleteEntry(e.id(),Scope.TODOS);
        assertTrue(service.dashboard(YearMonth.of(2027,2)).entries().isEmpty());
    }
    @Test void carryInterestIsAppliedOnlyOnce() {
        Long a=ledger.saveAccount(null,new AccountInput("Banco",AccountType.CHECKING,m("0.00"),true,false)).id();
        Long card=service.createCard(new CardInput("Cartão",m("1000.00"),10,20,false,a)).id();
        var e=service.createEntry(input(card,Repetition.UNICO,null,LocalDate.of(2026,12,5))).getFirst();
        var carry=service.carryForward(e.invoiceId(),m("5.00"));
        assertEquals(m("100.00"),carry.transferredOut());
        service.carryForward(e.invoiceId(),m("5.00"));
        assertEquals(m("105.00"),service.dashboard(YearMonth.of(2027,1)).invoices().getFirst().carry());
    }
    @Test void centsApiUsesIntegerAmounts() throws Exception {
        mvc.perform(post("/api/v2/accounts").header("Authorization","Bearer test-token").contentType("application/json")
            .content("{\"name\":\"Banco\",\"type\":\"CHECKING\",\"initialBalanceCents\":12345,\"includeInTotal\":true,\"archived\":false}"))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.initialBalanceCents").value(12345));
    }
    @Test void rejectsOverpaymentAndMoves() {
        Long card=service.createCard(card()).id();
        var e=service.createEntry(input(card,Repetition.UNICO,null,LocalDate.of(2026,5,1))).getFirst();
        var moved=service.moveEntry(e.id(),1);
        assertEquals("2026-06",moved.month());
        assertEquals(m("100.00"),moved.total());
        assertThrows(ResponseStatusException.class,()->service.pay(moved.id(),new PaymentInput(LocalDate.now(),m("101.00"))));
    }
    @Test void authenticatedApiAndValidation() throws Exception {
        mvc.perform(get("/api/cards")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/cards").header("Authorization","Bearer test-token")).andExpect(status().isOk());
        mvc.perform(post("/api/cards").header("Authorization","Bearer test-token")
            .contentType("application/json").content("{\"description\":\"\",\"creditLimit\":-1,\"closingDay\":0,\"dueDay\":40}"))
            .andExpect(status().isBadRequest());
        mvc.perform(get("/api/dashboard").param("month","2026-13").header("Authorization","Bearer test-token"))
            .andExpect(status().isBadRequest());
    }
}
