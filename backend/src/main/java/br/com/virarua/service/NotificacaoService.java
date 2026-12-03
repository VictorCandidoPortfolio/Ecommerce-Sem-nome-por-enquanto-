package br.com.virarua.service;

import br.com.virarua.dto.NotificacaoDto;
import br.com.virarua.entity.Notificacao;
import br.com.virarua.model.Actor;
import br.com.virarua.repository.NotificacaoRepository;
import br.com.virarua.repository.PedidoRepository;
import br.com.virarua.repository.UsuarioRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Service
public class NotificacaoService {
    private final NotificacaoRepository notificacoes;
    private final PedidoRepository pedidos;
    private final UsuarioRepository usuarios;

    NotificacaoService(NotificacaoRepository notificacoes, PedidoRepository pedidos, UsuarioRepository usuarios) {
        this.notificacoes = notificacoes;
        this.pedidos = pedidos;
        this.usuarios = usuarios;
    }

    @Transactional(readOnly = true)
    public List<NotificacaoDto> list(Actor actor) {
        return notificacoes.findTop50ByUsuario_IdOrderByIdDesc(actor.id()).stream()
            .map(aviso -> new NotificacaoDto(aviso.getId(), aviso.getPedido() == null ? null : aviso.getPedido().getId(),
                aviso.getTitulo(), aviso.getMensagem(), aviso.getLidaEm(), aviso.getCriadoEm()))
            .toList();
    }

    @Transactional
    public void read(Actor actor, long notice) {
        notificacoes.markRead(notice, actor.id(), LocalDateTime.now(ZoneOffset.UTC));
    }

    @Transactional
    public void send(Long userId, long orderId, String title, String message) {
        Notificacao aviso = new Notificacao();
        if (userId != null) {
            aviso.setUsuario(usuarios.getReferenceById(userId));
        }
        aviso.setPedido(pedidos.getReferenceById(orderId));
        aviso.setTitulo(title);
        aviso.setMensagem(message);
        notificacoes.save(aviso);
    }
}
