package br.com.contas.service;
import java.time.*;

public final class BillingCalendar {
    private BillingCalendar() {}
    public static LocalDate day(YearMonth month, int day) {
        return month.atDay(Math.min(day, month.lengthOfMonth()));
    }
    // Compras no dia do fechamento entram no ciclo que está fechando.
    public static YearMonth invoiceMonth(LocalDate purchase, int closingDay, int dueDay) {
        YearMonth closingMonth = YearMonth.from(purchase);
        if (purchase.isAfter(day(closingMonth, closingDay))) closingMonth = closingMonth.plusMonths(1);
        LocalDate closing = day(closingMonth, closingDay);
        YearMonth dueMonth = closingMonth;
        if (!day(dueMonth, dueDay).isAfter(closing)) dueMonth = dueMonth.plusMonths(1);
        return dueMonth;
    }
    public static YearMonth parse(String value) {
        if (value == null || !value.matches("[0-9]{4}-[0-9]{2}")) throw new IllegalArgumentException("Use o mês no formato AAAA-MM.");
        try {
            YearMonth month = YearMonth.parse(value);
            if (month.getYear() < 1900 || month.getYear() > 9999) throw new IllegalArgumentException("Ano fora do intervalo.");
            return month;
        } catch (DateTimeException ex) { throw new IllegalArgumentException("Mês inválido."); }
    }
}
