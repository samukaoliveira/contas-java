package br.com.contas.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity @Table(name="carries")
public class Carry {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
    @OneToOne(optional=false, fetch=FetchType.EAGER) @JoinColumn(name="source_id", nullable=false, unique=true) public Invoice source;
    @OneToOne(optional=false, fetch=FetchType.EAGER) @JoinColumn(name="target_id", nullable=false, unique=true) public Invoice target;
    @Column(nullable=false, precision=14, scale=2) public BigDecimal amount;
    @Column(nullable=false, precision=14, scale=2) public BigDecimal interest=BigDecimal.ZERO;
}
