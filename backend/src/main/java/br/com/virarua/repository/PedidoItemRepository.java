package br.com.virarua.repository;

import br.com.virarua.entity.PedidoItem;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.List;

public interface PedidoItemRepository extends JpaRepository<PedidoItem, Long> {
    List<PedidoItem> findByPedido_IdOrderByIdAsc(long pedidoId);

    List<PedidoItem> findByPedido_IdOrderByVariacao_IdAsc(long pedidoId);

    Optional<PedidoItem> findByIdAndPedido_Id(long id, long pedidoId);
}
