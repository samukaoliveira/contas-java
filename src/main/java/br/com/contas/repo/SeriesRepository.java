package br.com.contas.repo;
import br.com.contas.domain.Series;
import org.springframework.data.jpa.repository.JpaRepository;
public interface SeriesRepository extends JpaRepository<Series, String> {}
