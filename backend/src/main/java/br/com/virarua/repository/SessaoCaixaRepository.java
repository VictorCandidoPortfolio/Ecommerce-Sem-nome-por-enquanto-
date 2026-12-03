package br.com.virarua.repository;

import br.com.virarua.entity.SessaoCaixa;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;

public interface SessaoCaixaRepository extends JpaRepository<SessaoCaixa, Long> {
    Optional<SessaoCaixa> findByCaixa_IdAndStatus(long caixaId, String status);

    Optional<SessaoCaixa> findFirstByCaixa_IdAndStatusOrderByIdDesc(long caixaId, String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select sessao from SessaoCaixa sessao where sessao.caixa.id = :caixaId and sessao.status = 'ABERTO'")
    Optional<SessaoCaixa> lockOpenSession(long caixaId);
}
