package br.com.contas.api;
import br.com.contas.domain.*;
import jakarta.validation.constraints.*;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;

public final class LedgerModels {
    private LedgerModels() {}
    public record AccountInput(@NotBlank @Size(max=80) String name, @NotNull AccountType type,
        @NotNull @Digits(integer=12,fraction=2) BigDecimal initialBalance, boolean includeInTotal, boolean archived) {}
    public record AccountView(Long id,String name,AccountType type,BigDecimal initialBalance,
                              boolean includeInTotal,boolean archived,BigDecimal balance) {}
    public record CategoryInput(@NotBlank @Size(max=80) String name,
        @NotBlank @Pattern(regexp="#[0-9a-fA-F]{6}") String color, Long parentId, boolean archived) {}
    public record CategoryView(Long id,String name,String color,Long parentId,boolean archived) {}
    public record BudgetInput(@NotNull @DecimalMin(value="0.00",inclusive=false) @Digits(integer=12,fraction=2) BigDecimal amount) {}
    public record BudgetView(Long categoryId,String month,BigDecimal limit,BigDecimal paid,BigDecimal pending,BigDecimal remaining) {}
    public record BudgetSummary(String month,BigDecimal rootLimits,List<BudgetView> budgets) {}
    public record Adjustment(@NotNull @Digits(integer=12,fraction=2) BigDecimal balance,@NotNull LocalDate date) {}
    public record TransferInput(@NotNull Long fromAccountId,@NotNull Long toAccountId,
        @NotBlank @Size(max=120) String description,@NotNull LocalDate date,
        @NotNull @DecimalMin(value="0.00",inclusive=false) @Digits(integer=12,fraction=2) BigDecimal amount,
        boolean paid,LocalDate settledOn,@NotNull Repetition repetition,Integer count,Frequency frequency) {
        public TransferInput(Long from,Long to,String d,LocalDate date,BigDecimal amount,boolean paid,LocalDate settled,Repetition r,Integer count) {
            this(from,to,d,date,amount,paid,settled,r,count,Frequency.MENSAL);
        }
    }
    public record BulkInput(@NotEmpty @Size(max=500) List<Long> ids, Boolean paid, LocalDate settledOn,
                            Long categoryId, boolean delete) {}
    public record AttachmentView(Long id,String filename,String mediaType,int size) {}
    public record ReportRow(String period,Long categoryId,String category,String color,BigDecimal income,
                            BigDecimal expenses) {}
    public record PeriodTotals(LocalDate from,LocalDate to,BigDecimal expectedIncome,BigDecimal expectedExpenses,
        BigDecimal realizedIncome,BigDecimal realizedExpenses,BigDecimal previousBalance,BigDecimal projectedBalance) {}
    public record BalancePoint(String period,BigDecimal income,BigDecimal expenses,BigDecimal balance) {}
    public record InvoiceSummary(Long id,Long cardId,String month,LocalDate dueDate,BigDecimal total,
                                 BigDecimal paid,BigDecimal outstanding,String status) {}
    public record PageView<T>(List<T> items,int page,int size,long total) {}
    public record AuditView(Long id,Instant time,String actor,String action,String detail,String beforeState,String afterState) {}
    public record CarryInput(@NotNull @DecimalMin("0.00") @Digits(integer=12,fraction=2) BigDecimal interest) {}
    public record ExternalInput(@NotBlank @Pattern(regexp="[A-Za-z0-9._-]{1,140}") String reference,@Valid @NotNull ApiModels.EntryInput entry) {}
}
