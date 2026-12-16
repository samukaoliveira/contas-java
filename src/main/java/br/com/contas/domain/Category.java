package br.com.contas.domain;
import jakarta.persistence.*;

@Entity @Table(name="categories")
public class Category {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
    @Column(nullable=false,length=80) public String name;
    @Column(nullable=false,length=7) public String color;
    @ManyToOne @JoinColumn(name="parent_id") public Category parent;
    @Column(nullable=false) public boolean archived;
}
