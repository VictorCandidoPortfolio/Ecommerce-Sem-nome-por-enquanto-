package br.com.virarua.repository;

import br.com.virarua.entity.VariacaoValor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import java.util.List;

public interface VariacaoValorRepository extends JpaRepository<VariacaoValor, VariacaoValor.Chave> {
    @Query("""
        select opcao from VariacaoValor opcao join fetch opcao.atributo join fetch opcao.valor
        where opcao.variacao.id in :variantIds
        order by opcao.atributo.id
        """)
    List<VariacaoValor> findOptions(List<Long> variantIds);

    @Modifying
    @Query("delete from VariacaoValor opcao where opcao.variacao.id = :variacaoId")
    void deleteVariantValues(long variacaoId);
}
