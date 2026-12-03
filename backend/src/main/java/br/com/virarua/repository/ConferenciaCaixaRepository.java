package br.com.virarua.repository;

import br.com.virarua.entity.ConferenciaCaixa;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ConferenciaCaixaRepository extends JpaRepository<ConferenciaCaixa, ConferenciaCaixa.Chave> {
    List<ConferenciaCaixa> findBySessao_IdOrderByMetodoAsc(long sessaoId);
}
