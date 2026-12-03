package br.com.virarua.repository;

import br.com.virarua.entity.ProdutoImagem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import java.util.List;

public interface ProdutoImagemRepository extends JpaRepository<ProdutoImagem, Long> {
    List<ProdutoImagem> findByProduto_IdInOrderByProduto_IdAscOrdemAsc(List<Long> productIds);

    @Modifying
    @Query("delete from ProdutoImagem imagem where imagem.produto.id = :produtoId")
    void deleteProductImages(long produtoId);
}
