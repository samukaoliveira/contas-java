package br.com.contas.domain;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity @Table(name="budgets",uniqueConstraints=@UniqueConstraint(columnNames={"category_id","budget_month"}))
public class Budget {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
    @ManyToOne(optional=false) @JoinColumn(name="category_id",nullable=false) public Category category;
    @Column(name="budget_month",nullable=false,length=7) public String month;
    @Column(nullable=false,precision=14,scale=2) public BigDecimal amount;
}
