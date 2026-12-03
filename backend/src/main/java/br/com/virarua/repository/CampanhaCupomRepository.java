package br.com.virarua.repository;

import br.com.virarua.entity.CampanhaCupom;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;
import java.time.LocalDateTime;

public interface CampanhaCupomRepository extends JpaRepository<CampanhaCupom, Long> {
    @Query("""
        select campanha from CampanhaCupom campanha
        where campanha.codigo = :code and campanha.ativa = true and :now between campanha.inicioEm and campanha.fimEm
        """)
    Optional<CampanhaCupom> findActive(String code, LocalDateTime now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select campanha from CampanhaCupom campanha
        where campanha.codigo = :code and campanha.ativa = true and :now between campanha.inicioEm and campanha.fimEm
        """)
    Optional<CampanhaCupom> lockActive(String code, LocalDateTime now);
}
