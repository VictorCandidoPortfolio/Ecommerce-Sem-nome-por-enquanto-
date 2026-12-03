package br.com.virarua.repository;

import br.com.virarua.entity.PosVenda;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;
import java.util.List;

public interface PosVendaRepository extends JpaRepository<PosVenda, Long> {
    @Query("select solicitacao.pedido.id from PosVenda solicitacao where solicitacao.id = :id")
    Optional<Long> findOrderId(long id);

    boolean existsByPedido_IdAndTipoAndStatus(long pedidoId, String tipo, String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select solicitacao from PosVenda solicitacao where solicitacao.id = :id")
    Optional<PosVenda> lockById(long id);

    @Query("""
        select solicitacao from PosVenda solicitacao join fetch solicitacao.pedido pedido
        where :clienteId is null or pedido.cliente.id = :clienteId
        order by solicitacao.id desc limit 150
        """)
    List<PosVenda> findRecent(Long clienteId);
}
