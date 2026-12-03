package br.com.virarua.controller;

import br.com.virarua.dto.NotificacaoDto;
import br.com.virarua.model.Actor;
import br.com.virarua.service.NotificacaoService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/notificacoes")
class NotificacaoController {
    private final NotificacaoService notifications;

    NotificacaoController(NotificacaoService notifications) {
        this.notifications = notifications;
    }

    @SecurityRequirement(name = "bearerAuth")
    @GetMapping
    List<NotificacaoDto> listar(@AuthenticationPrincipal Actor actor) {
        return notifications.list(actor);
    }

    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/{id}/ler")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void marcarComoLida(@AuthenticationPrincipal Actor actor, @PathVariable long id) {
        notifications.read(actor, id);
    }
}
