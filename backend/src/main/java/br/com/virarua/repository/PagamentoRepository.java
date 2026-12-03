package br.com.virarua.repository;

import br.com.virarua.entity.Pagamento;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;
import java.util.List;

public interface PagamentoRepository extends JpaRepository<Pagamento, Long> {
    List<Pagamento> findByPedido_IdOrderByIdAsc(long pedidoId);

    List<Pagamento> findByPedido_IdAndStatus(long pedidoId, String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select pagamento from Pagamento pagamento
        where pagamento.pedido.id = :pedidoId and pagamento.provedor = 'DEMO'
            and pagamento.status in ('APROVADO', 'PARCIALMENTE_REEMBOLSADO')
        """)
    Optional<Pagamento> lockRefundablePayment(long pedidoId);
}
