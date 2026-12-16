package br.com.contas.domain;
import java.time.LocalDate;

public enum Frequency {
    DIARIO, SEMANAL, MENSAL, ANUAL;
    public LocalDate occurrence(LocalDate start,int offset) {
        return switch (this) {
            case DIARIO -> start.plusDays(offset);
            case SEMANAL -> start.plusWeeks(offset);
            case MENSAL -> start.plusMonths(offset);
            case ANUAL -> start.plusYears(offset);
        };
    }
}
