package br.com.contas.repo;
import br.com.contas.domain.Budget;
import org.springframework.data.jpa.repository.JpaRepository;
public interface BudgetRepository extends JpaRepository<Budget, Long> {}
