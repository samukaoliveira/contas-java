package br.com.contas.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity @Table(name="payments")
public class Payment {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
    @ManyToOne(optional=false, fetch=FetchType.EAGER) @JoinColumn(name="invoice_id", nullable=false) public Invoice invoice;
    @Column(name="payment_date", nullable=false) public LocalDate date;
    @Column(nullable=false, precision=14, scale=2) public BigDecimal amount;
    @ManyToOne @JoinColumn(name="account_id") public FinancialAccount account;
}
