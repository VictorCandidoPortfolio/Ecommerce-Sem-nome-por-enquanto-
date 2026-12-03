package br.com.virarua.repository;

import br.com.virarua.entity.Colecao;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ColecaoRepository extends JpaRepository<Colecao, Long> {
    List<Colecao> findAllByOrderByNomeAsc();
}
