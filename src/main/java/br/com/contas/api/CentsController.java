package br.com.contas.api;

import br.com.contas.api.ApiModels.*;
import br.com.contas.api.LedgerModels.*;
import br.com.contas.domain.*;
import br.com.contas.service.*;
import br.com.contas.security.WorkspaceRegistry;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

/** JSON amounts in this API are integer cents. The web interface uses /api in BRL. */
@RestController @RequestMapping("/api/v2")
public class CentsController {
    private final FinanceService finance;
    private final LedgerService ledger;
    private final WorkspaceRegistry spaces;
    public CentsController(FinanceService finance,LedgerService ledger,WorkspaceRegistry spaces) {
        this.finance=finance; this.ledger=ledger; this.spaces=spaces;
    }
    private static BigDecimal brl(long cents) { return BigDecimal.valueOf(cents,2); }
    private Object cents(Object value) {
        if (value==null) return null;
        if (value instanceof List<?> list) return list.stream().map(this::cents).toList();
        if (value instanceof BigDecimal n) return n.movePointRight(2).longValueExact();
        if (value.getClass().isRecord()) {
            Map<String,Object> result=new LinkedHashMap<>();
            for (RecordComponent c:value.getClass().getRecordComponents()) {
                try {
                    Object v=c.getAccessor().invoke(value);
                    result.put(c.getName()+(v instanceof BigDecimal?"Cents":""),cents(v));
                } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
            }
            return result;
        }
        return value;
    }
    public record EntryCents(@NotBlank @Size(max=120) String description,@NotNull LocalDate date,
        @Positive @Max(99999999999999L) long amountCents,@NotNull Kind kind,boolean paid,LocalDate settledOn,
        Long cardId,@NotNull Repetition repetition,Integer count,Long accountId,Long categoryId,@Size(max=2000) String notes,Frequency frequency) {
        EntryInput input() { return new EntryInput(description,date,brl(amountCents),kind,paid,settledOn,cardId,repetition,count,accountId,categoryId,notes,frequency); }
    }
    public record EditCents(@NotBlank @Size(max=120) String description,@NotNull LocalDate date,
        @Positive @Max(99999999999999L) long amountCents,@NotNull Kind kind,boolean paid,LocalDate settledOn,
        Long accountId,Long categoryId,@Size(max=2000) String notes) {
        EntryEdit input() { return new EntryEdit(description,date,brl(amountCents),kind,paid,settledOn,accountId,categoryId,notes); }
    }
    public record AccountCents(@NotBlank @Size(max=80) String name,@NotNull AccountType type,
        @Min(-99999999999999L) @Max(99999999999999L) long initialBalanceCents,boolean includeInTotal,boolean archived) {
        AccountInput input() { return new AccountInput(name,type,brl(initialBalanceCents),includeInTotal,archived); }
    }
    public record CardCents(@NotBlank @Size(max=70) String description,@PositiveOrZero @Max(99999999999999L) long creditLimitCents,
        @Min(1) @Max(31) int closingDay,@Min(1) @Max(31) int dueDay,boolean archived,Long paymentAccountId) {
        CardInput input() { return new CardInput(description,brl(creditLimitCents),closingDay,dueDay,archived,paymentAccountId); }
    }
    public record PaymentCents(@NotNull LocalDate date,@Positive @Max(99999999999999L) long amountCents,Long accountId) {}
    @GetMapping("/me") public Object me() { return Map.of("space",spaces.currentSpace(),"users",spaces.users(spaces.currentSpace())); }
    @GetMapping("/accounts") public Object accounts() { return cents(ledger.accounts()); }
    @PostMapping("/accounts") @ResponseStatus(HttpStatus.CREATED) public Object createAccount(@Valid @RequestBody AccountCents in) { return cents(ledger.saveAccount(null,in.input())); }
    @PutMapping("/accounts/{id}") public Object updateAccount(@PathVariable Long id,@Valid @RequestBody AccountCents in) { return cents(ledger.saveAccount(id,in.input())); }
    @GetMapping("/categories") public Object categories() { return ledger.categories(); }
    @PostMapping("/categories") @ResponseStatus(HttpStatus.CREATED) public Object createCategory(@Valid @RequestBody CategoryInput in) { return ledger.saveCategory(null,in); }
    @PutMapping("/categories/{id}") public Object updateCategory(@PathVariable Long id,@Valid @RequestBody CategoryInput in) { return ledger.saveCategory(id,in); }
    @DeleteMapping("/categories/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void deleteCategory(@PathVariable Long id,@RequestParam Long replacementId) { ledger.deleteCategory(id,replacementId); }
    @GetMapping("/cards") public Object cards() { return cents(finance.cards()); }
    @PostMapping("/cards") @ResponseStatus(HttpStatus.CREATED) public Object createCard(@Valid @RequestBody CardCents in) { return cents(finance.createCard(in.input())); }
    @PutMapping("/cards/{id}") public Object updateCard(@PathVariable Long id,@Valid @RequestBody CardCents in) { return cents(finance.updateCard(id,in.input())); }
    @DeleteMapping("/cards/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void deleteCard(@PathVariable Long id) { finance.deleteCard(id); }
    @GetMapping("/entries") public Object entries(@RequestParam(required=false) LocalDate from,@RequestParam(required=false) LocalDate to,
        @RequestParam(required=false) Kind kind,@RequestParam(required=false) Boolean paid,@RequestParam(required=false) Long accountId,
        @RequestParam(required=false) Long cardId,@RequestParam(required=false) Long categoryId,@RequestParam(required=false) String query,
        @RequestParam(required=false) String group,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="100") int size,
        @RequestParam(defaultValue="false") boolean excludeCards) {
        YearMonth month=YearMonth.now();
        return cents(ledger.listEntries(from==null?month.atDay(1):from,to==null?month.atEndOfMonth():to,kind,paid,accountId,cardId,categoryId,query,group,page,size,excludeCards));
    }
    @PostMapping("/entries") @ResponseStatus(HttpStatus.CREATED) public Object createEntry(@Valid @RequestBody EntryCents in) { return cents(finance.createEntry(in.input())); }
    @PutMapping("/entries/{id}") public Object editEntry(@PathVariable Long id,@RequestParam(defaultValue="ATUAL") Scope scope,@Valid @RequestBody EditCents in) { return cents(finance.updateEntry(id,in.input(),scope)); }
    @DeleteMapping("/entries/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void deleteEntry(@PathVariable Long id,@RequestParam(defaultValue="ATUAL") Scope scope) { finance.deleteEntry(id,scope); }
    @GetMapping("/series/{group}/occurrences") public Object occurrences(@PathVariable String group,@RequestParam(required=false) LocalDate from,
        @RequestParam(required=false) LocalDate to,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="100") int size) {
        YearMonth month=YearMonth.now();
        return cents(ledger.listEntries(from==null?month.atDay(1):from,to==null?month.atEndOfMonth():to,null,null,null,null,null,null,group,page,size,false));
    }
    @GetMapping("/invoices") public Object invoices(@RequestParam(required=false) Long cardId,@RequestParam(required=false) String from,@RequestParam(required=false) String to) {
        int year=Year.now().getValue();
        return cents(ledger.invoiceList(cardId,from==null?YearMonth.of(year,1):BillingCalendar.parse(from),to==null?YearMonth.of(year,12):BillingCalendar.parse(to)));
    }
    @GetMapping("/invoices/{id}") public Object invoice(@PathVariable Long id) { return cents(finance.invoiceDetail(id)); }
    @PostMapping("/invoices/{id}/payments") public Object payment(@PathVariable Long id,@Valid @RequestBody PaymentCents in) {
        return cents(finance.pay(id,new PaymentInput(in.date(),brl(in.amountCents()),in.accountId())));
    }
    @DeleteMapping("/payments/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void reversePayment(@PathVariable Long id) { finance.deletePayment(id); }
    @PostMapping("/invoices/{id}/carry") public Object carry(@PathVariable Long id) { return cents(finance.carryForward(id)); }
    @DeleteMapping("/carries/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void reverseCarry(@PathVariable Long id) { finance.undoCarry(id); }
    @GetMapping("/reports/period") public Object period(@RequestParam LocalDate from,@RequestParam LocalDate to,
        @RequestParam(required=false) Long accountId) { return cents(ledger.periodTotals(from,to,accountId)); }
    @GetMapping("/balances") public Object balances(@RequestParam LocalDate from,@RequestParam LocalDate to,
        @RequestParam(defaultValue="MES") String grouping,@RequestParam(required=false) Long accountId) {
        return cents(ledger.balances(from,to,grouping,accountId));
    }
}
