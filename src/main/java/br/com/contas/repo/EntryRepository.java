package br.com.contas.repo;
import br.com.contas.domain.Entry;
import java.time.LocalDate;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
public interface EntryRepository extends JpaRepository<Entry, Long> {
    List<Entry> findByInvoiceId(Long invoiceId);
    List<Entry> findByGroupIdOrderBySequenceNo(String groupId);
    @Query("select e from Entry e left join e.invoice i where (i.id is null and e.date >= :start and e.date < :end) or i.billingMonth = :month order by e.date, e.id")
    List<Entry> forMonth(@Param("start") LocalDate start, @Param("end") LocalDate end, @Param("month") String month);
}
