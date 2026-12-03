package br.com.virarua.repository;

import br.com.virarua.entity.Estoque;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;
import java.util.List;

public interface EstoqueRepository extends JpaRepository<Estoque, Long> {
    @Query("""
        select estoque from Estoque estoque
        join fetch estoque.variacao variacao join fetch variacao.produto produto
        where produto.id in :productIds and (:admin = true or variacao.ativo = true)
        order by variacao.id
        """)
    List<Estoque> findCatalogStock(List<Long> productIds, boolean admin);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select estoque from Estoque estoque where estoque.variacao.id = :id")
    Optional<Estoque> lockByVariant(long id);
}
