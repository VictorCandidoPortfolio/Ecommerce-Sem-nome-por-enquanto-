package br.com.virarua.repository;

import br.com.virarua.entity.MovimentoEstoque;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;

public interface MovimentoEstoqueRepository extends JpaRepository<MovimentoEstoque, Long> {
    @Query("select movimento from MovimentoEstoque movimento left join fetch movimento.usuario where movimento.variacao.id = :id order by movimento.id desc limit 100")
    List<MovimentoEstoque> findRecentByVariant(long id);
}
