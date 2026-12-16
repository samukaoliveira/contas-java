package br.com.contas.domain;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity @Table(name="recurring_series")
public class Series {
    @Id @Column(length=36) public String id;
    @Column(name="start_date",nullable=false) public LocalDate startDate;
    @Column(name="next_sequence",nullable=false) public int nextSequence;
    @Column(nullable=false,length=120) public String description;
    @Column(nullable=false,precision=14,scale=2) public BigDecimal amount;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=10) public Kind kind;
    @Column(length=2000) public String notes;
    @ManyToOne @JoinColumn(name="card_id") public Card card;
    @ManyToOne @JoinColumn(name="account_id") public FinancialAccount account;
    @ManyToOne @JoinColumn(name="category_id") public Category category;
    @Column(name="transfer_group",length=36) public String transferGroup;
    @Column(name="transfer_side",length=10) public String transferSide;
    @Column(name="external_reference",length=140) public String externalReference;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=10) public Frequency frequency=Frequency.MENSAL;
}
