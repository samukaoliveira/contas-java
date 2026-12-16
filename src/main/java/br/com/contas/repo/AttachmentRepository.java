package br.com.contas.repo;
import br.com.contas.domain.Attachment;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
public interface AttachmentRepository extends JpaRepository<Attachment,Long> {
    List<Attachment> findByEntryId(Long id);
}
