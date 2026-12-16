package br.com.contas.domain;
import jakarta.persistence.*;
@Entity @Table(name="ledger_lock")
public class LedgerLock {
    @Id public Integer id;
}
