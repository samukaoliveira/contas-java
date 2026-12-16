package br.com.contas.repo;
import br.com.contas.domain.FinancialAccount;
import org.springframework.data.jpa.repository.JpaRepository;
public interface AccountRepository extends JpaRepository<FinancialAccount, Long> {}
