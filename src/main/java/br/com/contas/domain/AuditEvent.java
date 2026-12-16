package br.com.contas.domain;
import jakarta.persistence.*;
import java.time.Instant;

@Entity @Table(name="audit_events")
public class AuditEvent {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
    @Column(name="event_time",nullable=false) public Instant time;
    @Column(nullable=false,length=80) public String actor;
    @Column(nullable=false,length=80) public String action;
    @Column(nullable=false,length=500) public String detail;
    @Column(name="before_state",length=16000) public String beforeState;
    @Column(name="after_state",length=16000) public String afterState;
}
