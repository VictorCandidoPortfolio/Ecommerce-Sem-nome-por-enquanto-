package br.com.virarua.repository;

import br.com.virarua.entity.Pedido;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;
import java.util.List;
import java.time.LocalDateTime;

public interface PedidoRepository extends JpaRepository<Pedido, Long> {
    Optional<Pedido> findByChaveIdempotencia(String chaveIdempotencia);

    boolean existsByCliente_IdAndStatus(long clienteId, String status);

    List<Pedido> findTop60ByCliente_IdOrderByIdDesc(long clienteId);

    @Query("""
        select pedido from Pedido pedido left join fetch pedido.cliente cliente left join fetch cliente.usuario
        order by pedido.id desc limit 150
        """)
    List<Pedido> findRecent();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select pedido from Pedido pedido where pedido.id = :id")
    Optional<Pedido> lockById(long id);

    @Query("""
        select pedido.id from Pedido pedido
        where pedido.status = 'AGUARDANDO_PAGAMENTO' and pedido.reservaExpiraEm <= :now
        order by pedido.reservaExpiraEm limit 100
        """)
    List<Long> findExpiredOrderIds(LocalDateTime now);
}
