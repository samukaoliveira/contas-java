package br.com.contas.domain;

import jakarta.persistence.*;

@Entity @Table(name="invoices", uniqueConstraints=@UniqueConstraint(columnNames={"card_id","billing_month"}))
public class Invoice {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
    @ManyToOne(optional=false, fetch=FetchType.EAGER) @JoinColumn(name="card_id", nullable=false) public Card card;
    @Column(name="billing_month", nullable=false, length=7) public String billingMonth;
    @Column(name="due_date", nullable=false) public java.time.LocalDate dueDate;
}
