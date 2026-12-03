package br.com.virarua.repository;

import br.com.virarua.entity.Auditoria;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.Optional;
import java.util.List;

public interface AuditoriaRepository extends JpaRepository<Auditoria, Long> {
    @Query("select registro from Auditoria registro left join fetch registro.usuario order by registro.id desc limit 100")
    List<Auditoria> findRecent();

    Optional<Auditoria> findFirstByEntidadeAndEntidadeIdAndAcao(String entidade, long entidadeId, String acao);
}
