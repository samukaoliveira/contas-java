package br.com.contas.api;

import br.com.contas.domain.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class ApiModels {
    private ApiModels() {}
    public record CardInput(@NotBlank @Size(max=70) String description,
        @NotNull @DecimalMin("0.00") @Digits(integer=12,fraction=2) BigDecimal creditLimit,
        @Min(1) @Max(31) int closingDay, @Min(1) @Max(31) int dueDay, boolean archived, Long paymentAccountId) {
        public CardInput(String d, BigDecimal l, int c, int due, boolean a) { this(d,l,c,due,a,null); }
    }
    public record CardView(Long id, String description, BigDecimal creditLimit, int closingDay, int dueDay,
                           boolean archived, Long paymentAccountId, BigDecimal availableLimit) {}
    public record EntryInput(@NotBlank @Size(max=120) String description, @NotNull LocalDate date,
        @NotNull @DecimalMin(value="0.00",inclusive=false) @Digits(integer=12,fraction=2) BigDecimal amount,
        @NotNull Kind kind, boolean paid, LocalDate settledOn, Long cardId,
        @NotNull Repetition repetition, Integer count, Long accountId, Long categoryId, @Size(max=2000) String notes, Frequency frequency) {
        public EntryInput(String d, LocalDate date, BigDecimal a, Kind k, boolean p, LocalDate s, Long c, Repetition r, Integer n,
                          Long accountId,Long categoryId,String notes) {
            this(d,date,a,k,p,s,c,r,n,accountId,categoryId,notes,Frequency.MENSAL);
        }
        public EntryInput(String d, LocalDate date, BigDecimal a, Kind k, boolean p, LocalDate s, Long c, Repetition r, Integer n) {
            this(d,date,a,k,p,s,c,r,n,null,null,null,Frequency.MENSAL);
        }
    }
    public record EntryEdit(@NotBlank @Size(max=120) String description, @NotNull LocalDate date,
        @NotNull @DecimalMin(value="0.00",inclusive=false) @Digits(integer=12,fraction=2) BigDecimal amount,
        @NotNull Kind kind, boolean paid, LocalDate settledOn, Long accountId, Long categoryId, @Size(max=2000) String notes) {
        public EntryEdit(String d, LocalDate date, BigDecimal a, Kind k, boolean p, LocalDate s) {
            this(d,date,a,k,p,s,null,null,null);
        }
    }
    public enum Scope { ATUAL, FUTUROS, TODOS }
    public record EntryView(Long id, String description, LocalDate date, BigDecimal amount, Kind kind,
        boolean paid, LocalDate settledOn, Long cardId, Long invoiceId, String invoiceMonth,
        Repetition repetition, String groupId, int sequence, int count, Long accountId, Long categoryId,
        String notes, String transferId, String externalReference, boolean hiddenFromInvoice, Frequency frequency) {}
    public record PaymentInput(@NotNull LocalDate date,
        @NotNull @DecimalMin(value="0.00",inclusive=false) @Digits(integer=12,fraction=2) BigDecimal amount, Long accountId) {
        public PaymentInput(LocalDate d, BigDecimal a) { this(d,a,null); }
    }
    public record PaymentView(Long id, LocalDate date, BigDecimal amount, Long accountId) {}
    public record InvoiceView(Long id, Long cardId, String month, LocalDate dueDate,
        BigDecimal expenses, BigDecimal credits, BigDecimal carry, BigDecimal total,
        BigDecimal paid, BigDecimal outstanding, BigDecimal transferredOut, Long outgoingCarryId,
        List<EntryView> entries, List<PaymentView> payments, String status) {}
    public record Dashboard(String month, BigDecimal expectedIncome, BigDecimal expectedExpenses,
        BigDecimal realizedIncome, BigDecimal realizedExpenses, BigDecimal previousBalance,
        BigDecimal projectedBalance, BigDecimal cashBalance, List<EntryView> entries, List<InvoiceView> invoices) {}
}
