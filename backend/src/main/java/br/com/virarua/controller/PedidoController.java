package br.com.virarua.controller;

import br.com.virarua.dto.PedidoDto;
import br.com.virarua.model.Actor;
import br.com.virarua.service.PedidoService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
class PedidoController {
    private final PedidoService orders;

    PedidoController(PedidoService orders) {
        this.orders = orders;
    }

    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/api/pedidos")
    List<PedidoDto.Order> listarDoCliente(@AuthenticationPrincipal Actor actor) { return orders.forCustomer(actor); }

    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/api/gestao/pedidos")
    List<PedidoDto.Summary> listar() {
        return orders.forManagement();
    }

    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/api/gestao/pedidos/{id}")
    PedidoDto.Order consultar(@PathVariable long id) {
        return orders.managementOrder(id);
    }

    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/api/gestao/pedidos/{id}/status")
    PedidoDto.Order alterarStatus(@AuthenticationPrincipal Actor actor, @PathVariable long id, @Valid @RequestBody PedidoDto.Transition input) {
        return orders.transition(actor, id, input);
    }

    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/api/pedidos/{id}/pagamento-demo")
    PedidoDto.Order resolverPagamento(@AuthenticationPrincipal Actor actor, @PathVariable long id, @Valid @RequestBody PedidoDto.Resolution input) {
        return orders.resolve(actor, id, input);
    }
}
