package br.com.virarua.repository;

import br.com.virarua.entity.Reembolso;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.math.BigDecimal;

public interface ReembolsoRepository extends JpaRepository<Reembolso, Long> {
    @Query("select coalesce(sum(reembolso.valor), 0.00) from Reembolso reembolso where reembolso.pagamento.id = :id and reembolso.status = 'PROCESSADO'")
    BigDecimal totalProcessed(long id);
}
