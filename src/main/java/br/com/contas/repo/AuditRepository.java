package br.com.contas.repo;
import br.com.contas.domain.AuditEvent;
import org.springframework.data.jpa.repository.JpaRepository;
public interface AuditRepository extends JpaRepository<AuditEvent, Long> {}
