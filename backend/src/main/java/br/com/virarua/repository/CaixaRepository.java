package br.com.virarua.repository;

import br.com.virarua.entity.Caixa;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;

public interface CaixaRepository extends JpaRepository<Caixa, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select caixa from Caixa caixa where caixa.id = :id and caixa.ativo = true")
    Optional<Caixa> lockActiveById(long id);
}
