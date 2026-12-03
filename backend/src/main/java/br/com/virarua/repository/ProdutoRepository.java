package br.com.virarua.repository;

import br.com.virarua.entity.Produto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;
import java.util.List;

public interface ProdutoRepository extends JpaRepository<Produto, Long> {
    @Query("""
        select produto from Produto produto left join fetch produto.marca
        where :admin = true or produto.ativo = true
        order by produto.destaque desc, produto.id
        """)
    List<Produto> findCatalog(boolean admin);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select produto from Produto produto where produto.id = :id")
    Optional<Produto> lockById(long id);
}
