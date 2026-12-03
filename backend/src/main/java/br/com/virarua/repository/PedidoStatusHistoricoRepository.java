package br.com.virarua.repository;

import br.com.virarua.entity.PedidoStatusHistorico;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PedidoStatusHistoricoRepository extends JpaRepository<PedidoStatusHistorico, Long> {
    List<PedidoStatusHistorico> findByPedido_IdOrderByIdAsc(long pedidoId);
}
