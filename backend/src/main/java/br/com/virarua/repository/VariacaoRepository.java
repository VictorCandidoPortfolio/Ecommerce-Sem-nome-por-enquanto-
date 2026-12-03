package br.com.virarua.repository;

import br.com.virarua.entity.Variacao;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import java.util.Optional;
import java.util.List;

public interface VariacaoRepository extends JpaRepository<Variacao, Long> {
    @Query("select variacao.produto.id from Variacao variacao where variacao.id = :id")
    Optional<Long> findProductId(long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select variacao from Variacao variacao where variacao.id = :id")
    Optional<Variacao> lockById(long id);
    Optional<Variacao> findByIdAndProduto_Id(long id, long produtoId);

    boolean existsByProduto_IdAndIdNotAndAtivoTrue(long produtoId, long id);

    List<Variacao> findByProduto_IdAndAtivoTrue(long produtoId);

    List<Variacao> findByProduto_IdAndIdNot(long produtoId, long id);
}
