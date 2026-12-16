package br.com.contas.repo;
import br.com.contas.domain.Invoice;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
public interface InvoiceRepository extends JpaRepository<Invoice, Long> {
    Optional<Invoice> findByCardIdAndBillingMonth(Long cardId, String month);
    List<Invoice> findByBillingMonth(String month);
    boolean existsByCardId(Long cardId);
}
