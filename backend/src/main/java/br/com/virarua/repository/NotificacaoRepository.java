package br.com.virarua.repository;

import br.com.virarua.entity.Notificacao;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import java.util.List;
import java.time.LocalDateTime;

public interface NotificacaoRepository extends JpaRepository<Notificacao, Long> {
    List<Notificacao> findTop50ByUsuario_IdOrderByIdDesc(long usuarioId);

    @Modifying
    @Query("update Notificacao aviso set aviso.lidaEm = :now where aviso.id = :id and aviso.usuario.id = :usuarioId and aviso.lidaEm is null")
    void markRead(long id, long usuarioId, LocalDateTime now);
}
