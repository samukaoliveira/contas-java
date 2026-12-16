package br.com.contas.api;

import br.com.contas.api.ApiModels.*;
import br.com.contas.api.LedgerModels.CarryInput;
import br.com.contas.service.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.time.YearMonth;
import java.util.List;

@RestController @RequestMapping("/api")
public class FinanceController {
    private final FinanceService service;
    public FinanceController(FinanceService service) { this.service=service; }
    @GetMapping("/cards") public List<CardView> cards() { return service.cards(); }
    @PostMapping("/cards") @ResponseStatus(HttpStatus.CREATED)
    public CardView createCard(@Valid @RequestBody CardInput input) { return service.createCard(input); }
    @PutMapping("/cards/{id}")
    public CardView updateCard(@PathVariable Long id,@Valid @RequestBody CardInput input) { return service.updateCard(id,input); }
    @DeleteMapping("/cards/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCard(@PathVariable Long id) { service.deleteCard(id); }
    @GetMapping("/dashboard")
    public Dashboard dashboard(@RequestParam(required=false) String month) {
        return service.dashboard(month==null?YearMonth.now():BillingCalendar.parse(month));
    }
    @PostMapping("/entries") @ResponseStatus(HttpStatus.CREATED)
    public List<EntryView> create(@Valid @RequestBody EntryInput input) { return service.createEntry(input); }
    @PutMapping("/entries/{id}")
    public List<EntryView> update(@PathVariable Long id,@RequestParam(defaultValue="ATUAL") Scope scope,
                                   @Valid @RequestBody EntryEdit input) { return service.updateEntry(id,input,scope); }
    @DeleteMapping("/entries/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id,@RequestParam(defaultValue="ATUAL") Scope scope) { service.deleteEntry(id,scope); }
    @PostMapping("/entries/{id}/move")
    public InvoiceView move(@PathVariable Long id,@RequestParam int offset) { return service.moveEntry(id,offset); }
    @GetMapping("/invoices/{id}") public InvoiceView invoice(@PathVariable Long id) { return service.invoiceDetail(id); }
    @PostMapping("/invoices/{id}/payments")
    public InvoiceView pay(@PathVariable Long id,@Valid @RequestBody PaymentInput input) { return service.pay(id,input); }
    @DeleteMapping("/payments/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePayment(@PathVariable Long id) { service.deletePayment(id); }
    @PostMapping("/invoices/{id}/carry")
    public InvoiceView carry(@PathVariable Long id,@Valid @RequestBody(required=false) CarryInput input) {
        return input==null?service.carryForward(id):service.carryForward(id,input.interest());
    }
    @DeleteMapping("/carries/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void undoCarry(@PathVariable Long id) { service.undoCarry(id); }
}
