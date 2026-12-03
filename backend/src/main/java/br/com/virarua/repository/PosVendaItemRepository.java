package br.com.virarua.repository;

import br.com.virarua.entity.PosVendaItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.math.BigDecimal;

public interface PosVendaItemRepository extends JpaRepository<PosVendaItem, PosVendaItem.Chave> {
    interface PreviousReturns {
        Long getQuantidade();
        BigDecimal getReembolso();
    }

    @Query("""
        select coalesce(sum(item.quantidade), 0) from PosVendaItem item
        where item.pedidoItem.id = :pedidoItemId and item.posVenda.status <> 'RECUSADO'
        """)
    long countRequestedUnits(long pedidoItemId);

    @Query("""
        select coalesce(sum(item.quantidade), 0) as quantidade, coalesce(sum(item.valorReembolso), 0.00) as reembolso
        from PosVendaItem item where item.pedidoItem.id = :pedidoItemId and item.posVenda.status = 'FINALIZADO'
        """)
    PreviousReturns previousReturns(long pedidoItemId);

    List<PosVendaItem> findByPosVenda_Id(long id);

    @Query("select item from PosVendaItem item join fetch item.pedidoItem where item.posVenda.id in :ids")
    List<PosVendaItem> findItemsForCases(List<Long> ids);
}
