package br.com.contas;
import br.com.contas.service.BillingCalendar;
import java.time.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class BillingCalendarTest {
    @Test void closingBoundaryAndYearChange() {
        assertEquals(YearMonth.of(2026,12),BillingCalendar.invoiceMonth(LocalDate.of(2026,12,10),10,20));
        assertEquals(YearMonth.of(2027,1),BillingCalendar.invoiceMonth(LocalDate.of(2026,12,11),10,20));
        assertEquals(YearMonth.of(2027,1),BillingCalendar.invoiceMonth(LocalDate.of(2026,12,8),25,5));
    }
    @Test void clampsDaysInShortMonths() {
        assertEquals(LocalDate.of(2024,2,29),BillingCalendar.day(YearMonth.of(2024,2),31));
        assertEquals(LocalDate.of(2025,2,28),BillingCalendar.day(YearMonth.of(2025,2),31));
        assertThrows(IllegalArgumentException.class,()->BillingCalendar.parse("2026-13"));
        assertThrows(IllegalArgumentException.class,()->BillingCalendar.parse("2026-2"));
    }
}
