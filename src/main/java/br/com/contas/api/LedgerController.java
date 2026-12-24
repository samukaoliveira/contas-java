package br.com.contas.api;
import br.com.contas.api.ApiModels.*;
import br.com.contas.api.LedgerModels.*;
import br.com.contas.domain.Kind;
import br.com.contas.service.*;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.List;

@RestController @RequestMapping("/api")
public class LedgerController {
    private final LedgerService ledger;
    private final FinanceService finance;
    public LedgerController(LedgerService ledger,FinanceService finance) { this.ledger=ledger; this.finance=finance; }
    @GetMapping("/accounts") public List<AccountView> accounts() { return ledger.accounts(); }
    @PostMapping("/accounts") @ResponseStatus(HttpStatus.CREATED)
    public AccountView createAccount(@Valid @RequestBody AccountInput in) { return ledger.saveAccount(null,in); }
    @PutMapping("/accounts/{id}") public AccountView updateAccount(@PathVariable Long id,@Valid @RequestBody AccountInput in) { return ledger.saveAccount(id,in); }
    @PostMapping("/accounts/{id}/adjust") public AccountView adjust(@PathVariable Long id,@Valid @RequestBody Adjustment in) { return ledger.adjust(id,in); }
    @GetMapping("/categories") public List<CategoryView> categories() { return ledger.categories(); }
    @PostMapping("/categories") @ResponseStatus(HttpStatus.CREATED)
    public CategoryView createCategory(@Valid @RequestBody CategoryInput in) { return ledger.saveCategory(null,in); }
    @PutMapping("/categories/{id}") public CategoryView updateCategory(@PathVariable Long id,@Valid @RequestBody CategoryInput in) { return ledger.saveCategory(id,in); }
    @DeleteMapping("/categories/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCategory(@PathVariable Long id,@RequestParam Long replacementId) { ledger.deleteCategory(id,replacementId); }
    @GetMapping("/budgets/{month}") public BudgetSummary budgets(@PathVariable String month) { return ledger.budgetSummary(month); }
    @PutMapping("/budgets/{month}/{categoryId}") public BudgetView budget(@PathVariable String month,@PathVariable Long categoryId,@Valid @RequestBody BudgetInput in) { return ledger.setBudget(categoryId,month,in); }
    @DeleteMapping("/budgets/{month}/{categoryId}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteBudget(@PathVariable String month,@PathVariable Long categoryId) { ledger.deleteBudget(categoryId,month); }
    @PostMapping("/budgets/copy") public BudgetSummary copyBudgets(@RequestParam String from,@RequestParam String to) { return ledger.copyBudgets(from,to); }
    @PostMapping("/external-entries") @ResponseStatus(HttpStatus.CREATED)
    public List<EntryView> external(@Valid @RequestBody ExternalInput in) { return finance.externalEntry(in); }
    public record Visibility(boolean hidden) {}
    @PutMapping("/entries/{id}/visibility")
    public EntryView visibility(@PathVariable Long id,@RequestBody Visibility in) { return finance.hideExternal(id,in.hidden()); }
    @PostMapping("/transfers") @ResponseStatus(HttpStatus.CREATED)
    public List<EntryView> transfer(@Valid @RequestBody TransferInput in) { return finance.transfer(in); }
    @DeleteMapping("/transfers/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTransfer(@PathVariable Long id,@RequestParam(defaultValue="ATUAL") Scope scope) { finance.deleteTransfer(id,scope); }
    public record Settlement(boolean paid,LocalDate date) {}
    @PutMapping("/transfers/{id}/settlement") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void settleTransfer(@PathVariable Long id,@RequestBody Settlement in) { finance.settleTransfer(id,in.paid(),in.date()); }
    @GetMapping("/entries") public PageView<EntryView> entries(@RequestParam(required=false) LocalDate from,
        @RequestParam(required=false) LocalDate to,@RequestParam(required=false) Kind kind,
        @RequestParam(required=false) Boolean paid,@RequestParam(required=false) Long accountId,
        @RequestParam(required=false) Long cardId,@RequestParam(required=false) Long categoryId,
        @RequestParam(required=false) String query,@RequestParam(required=false) String group,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="100") int size,
        @RequestParam(defaultValue="false") boolean excludeCards) {
        YearMonth now=YearMonth.now();
        return ledger.listEntries(from==null?now.atDay(1):from,to==null?now.atEndOfMonth():to,kind,paid,accountId,cardId,categoryId,query,group,page,size,excludeCards);
    }
    @PostMapping("/entries/{id}/duplicate") @ResponseStatus(HttpStatus.CREATED)
    public EntryView duplicate(@PathVariable Long id,@RequestParam(required=false) LocalDate date) { return ledger.duplicate(id,date); }
    @PostMapping("/entries/bulk") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void bulk(@Valid @RequestBody BulkInput in) { ledger.bulk(in); }
    @GetMapping("/entries/{id}/attachments") public List<AttachmentView> attachments(@PathVariable Long id) { return ledger.attachments(id); }
    @PostMapping("/entries/{id}/attachments") @ResponseStatus(HttpStatus.CREATED)
    public AttachmentView attach(@PathVariable Long id,@RequestParam("file") MultipartFile file) throws IOException {
        return ledger.attach(id,file.getOriginalFilename(),file.getContentType(),file.getBytes());
    }
    @GetMapping("/attachments/{id}") public ResponseEntity<byte[]> download(@PathVariable Long id) {
        var a=ledger.attachment(id);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM)
            .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename(a.filename,StandardCharsets.UTF_8).build().toString())
            .header("X-Content-Type-Options","nosniff").body(a.data);
    }
    @DeleteMapping("/attachments/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAttachment(@PathVariable Long id) { ledger.deleteAttachment(id); }
    @GetMapping("/invoices") public List<InvoiceSummary> invoices(@RequestParam(required=false) Long cardId,
        @RequestParam(required=false) String from,@RequestParam(required=false) String to) {
        int year=Year.now().getValue();
        return ledger.invoiceList(cardId,from==null?YearMonth.of(year,1):BillingCalendar.parse(from),
            to==null?YearMonth.of(year,12):BillingCalendar.parse(to));
    }
    @GetMapping("/reports/categories") public List<ReportRow> report(@RequestParam LocalDate from,@RequestParam LocalDate to,
        @RequestParam(defaultValue="MES") String grouping,@RequestParam(defaultValue="false") boolean invoiceDate,
        @RequestParam(required=false) Long categoryId,@RequestParam(required=false) Long accountId,
        @RequestParam(required=false) Long cardId,@RequestParam(required=false) Boolean paid) {
        return ledger.categoryReport(from,to,grouping,invoiceDate,categoryId,accountId,cardId,paid);
    }
    @GetMapping("/reports/period") public PeriodTotals period(@RequestParam LocalDate from,@RequestParam LocalDate to,
        @RequestParam(required=false) Long accountId) { return ledger.periodTotals(from,to,accountId); }
    @GetMapping("/balances") public List<BalancePoint> balances(@RequestParam LocalDate from,@RequestParam LocalDate to,
        @RequestParam(defaultValue="MES") String grouping,@RequestParam(required=false) Long accountId) {
        return ledger.balances(from,to,grouping,accountId);
    }
    @GetMapping("/audit") public List<AuditView> audit(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="100") int size) { return ledger.audit(page,size); }
    public record ClearInput(String confirmation) {}
    @PostMapping("/movements/clear") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clear(@RequestBody ClearInput in) { ledger.clear(in.confirmation()); }
}
