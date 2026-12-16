package br.com.contas.repo;
import br.com.contas.domain.Payment;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
public interface PaymentRepository extends JpaRepository<Payment, Long> {
    List<Payment> findByInvoiceIdOrderByDate(Long id);
    boolean existsByInvoiceId(Long id);
}
