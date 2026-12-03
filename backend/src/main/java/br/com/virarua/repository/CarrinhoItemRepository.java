package br.com.virarua.repository;

import br.com.virarua.entity.CarrinhoItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;

public interface CarrinhoItemRepository extends JpaRepository<CarrinhoItem, CarrinhoItem.Chave> {
    List<CarrinhoItem> findByCarrinho_Id(long carrinhoId);

    @Query("""
        select item from CarrinhoItem item join fetch item.variacao variacao join fetch variacao.produto
        where item.carrinho.id = :carrinhoId order by variacao.id
        """)
    List<CarrinhoItem> findItems(long carrinhoId);

}
