package br.com.contas.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity @Table(name="entries", uniqueConstraints=@UniqueConstraint(columnNames={"group_id","sequence_no"}))
public class Entry {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
    @Column(nullable=false, length=120) public String description;
    @Column(name="entry_date", nullable=false) public LocalDate date;
    @Column(nullable=false, precision=14, scale=2) public BigDecimal amount;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=10) public Kind kind;
    @Column(nullable=false) public boolean paid;
    @Column(name="settled_on") public LocalDate settledOn;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=12) public Repetition repetition;
    @Column(name="group_id", nullable=false, length=36) public String groupId;
    @Column(name="sequence_no", nullable=false) public int sequenceNo;
    @Column(name="total_count", nullable=false) public int totalCount;
    @ManyToOne(fetch=FetchType.EAGER) @JoinColumn(name="invoice_id") public Invoice invoice;
    @ManyToOne @JoinColumn(name="account_id") public FinancialAccount account;
    @ManyToOne @JoinColumn(name="category_id") public Category category;
    @Column(length=2000) public String notes;
    @Column(name="transfer_id",length=50) public String transferId;
    @Column(name="external_reference",length=160,unique=true) public String externalReference;
    @Column(name="hidden_from_invoice",nullable=false) public boolean hiddenFromInvoice;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=10) public Frequency frequency=Frequency.MENSAL;
}
