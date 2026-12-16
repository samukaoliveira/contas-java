package br.com.contas.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity @Table(name="financial_accounts")
public class FinancialAccount {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
    @Column(nullable=false, length=80) public String name;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=20) public AccountType type;
    @Column(name="initial_balance",nullable=false,precision=14,scale=2) public BigDecimal initialBalance;
    @Column(name="include_in_total",nullable=false) public boolean includeInTotal;
    @Column(nullable=false) public boolean archived;
}
