package br.com.contas.repo;
import br.com.contas.domain.Carry;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
public interface CarryRepository extends JpaRepository<Carry, Long> {
    Optional<Carry> findBySourceId(Long id);
    Optional<Carry> findByTargetId(Long id);
}
