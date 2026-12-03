package br.com.virarua.repository;

import br.com.virarua.entity.ReservaEstoque;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;

public interface ReservaEstoqueRepository extends JpaRepository<ReservaEstoque, Long> {
    @Query("""
        select reserva from ReservaEstoque reserva join fetch reserva.pedidoItem item
        where item.pedido.id = :pedidoId and reserva.status = 'ATIVA'
        order by item.variacao.id
        """)
    List<ReservaEstoque> findActiveByOrder(long pedidoId);
}
