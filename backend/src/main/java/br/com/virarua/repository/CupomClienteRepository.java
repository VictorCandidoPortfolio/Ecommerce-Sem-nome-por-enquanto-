package br.com.virarua.repository;

import br.com.virarua.entity.CupomCliente;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;

public interface CupomClienteRepository extends JpaRepository<CupomCliente, Long> {
    Optional<CupomCliente> findByCampanha_IdAndCliente_Id(long campanhaId, long clienteId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select cupom from CupomCliente cupom where cupom.campanha.id = :campanhaId and cupom.cliente.id = :clienteId")
    Optional<CupomCliente> lockByCampaignAndCustomer(long campanhaId, long clienteId);

    long countByCampanha_Id(long campanhaId);
}
