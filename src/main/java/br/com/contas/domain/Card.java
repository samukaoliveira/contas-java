package br.com.contas.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity @Table(name="cards")
public class Card {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
    @Column(nullable=false, length=70) public String description;
    @Column(nullable=false, precision=14, scale=2) public BigDecimal creditLimit;
    @Column(nullable=false) public int closingDay;
    @Column(nullable=false) public int dueDay;
    @Column(nullable=false) public boolean archived;
    @ManyToOne @JoinColumn(name="payment_account_id") public FinancialAccount paymentAccount;
}
