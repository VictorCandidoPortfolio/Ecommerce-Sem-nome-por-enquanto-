package br.com.virarua.repository;

import br.com.virarua.entity.SessaoAuth;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDateTime;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Modifying;

public interface SessaoAuthRepository extends JpaRepository<SessaoAuth, String> {
    boolean existsByTokenHashAndUsuario_IdAndExpiraEmAfter(String tokenHash, long usuarioId, LocalDateTime now);

    @Modifying
    @Query("delete from SessaoAuth sessao where sessao.tokenHash = :tokenHash and sessao.usuario.id = :usuarioId")
    void revoke(@Param("tokenHash") String tokenHash, @Param("usuarioId") long usuarioId);

    @Modifying
    @Query("delete from SessaoAuth sessao where sessao.expiraEm <= :now")
    void deleteExpired(@Param("now") LocalDateTime now);
}
