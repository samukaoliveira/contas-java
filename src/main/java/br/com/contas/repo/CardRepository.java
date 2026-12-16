package br.com.contas.repo;
import br.com.contas.domain.Card;
import org.springframework.data.jpa.repository.JpaRepository;
public interface CardRepository extends JpaRepository<Card, Long> {}
