package br.com.contas.repo;
import br.com.contas.domain.LedgerLock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
public interface LedgerLockRepository extends JpaRepository<LedgerLock, Integer> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from LedgerLock l where l.id = :id")
    LedgerLock lock(@Param("id") Integer id);
}
