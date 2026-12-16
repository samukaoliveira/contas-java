package br.com.contas.domain;
import jakarta.persistence.*;

@Entity @Table(name="attachments")
public class Attachment {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
    @ManyToOne(optional=false) @JoinColumn(name="entry_id",nullable=false) public Entry entry;
    @Column(nullable=false,length=200) public String filename;
    @Column(name="media_type",nullable=false,length=100) public String mediaType;
    @Column(name="file_data",nullable=false) public byte[] data;
}
