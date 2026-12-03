package br.com.virarua.controller;

import br.com.virarua.dto.PosVendaDto;
import br.com.virarua.model.Actor;
import br.com.virarua.service.PosVendaService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
class PosVendaController {
    private final PosVendaService afterSales;

    PosVendaController(PosVendaService afterSales) {
        this.afterSales = afterSales;
    }

    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/api/pos-venda")
    List<PosVendaDto.Case> listarDoCliente(@AuthenticationPrincipal Actor actor) { return afterSales.forCustomer(actor); }

    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/api/gestao/pos-venda")
    List<PosVendaDto.Case> listar() {
        return afterSales.forManagement();
    }

    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/api/pedidos/{id}/pos-venda")
    @ResponseStatus(HttpStatus.CREATED)
    PosVendaDto.Acknowledgment solicitar(@AuthenticationPrincipal Actor actor, @PathVariable long id, @Valid @RequestBody PosVendaDto.Request input) {
        return afterSales.request(actor, id, input);
    }

    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/api/gestao/pos-venda/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decidir(@AuthenticationPrincipal Actor actor, @PathVariable long id, @Valid @RequestBody PosVendaDto.Decision input) {
        afterSales.decide(actor, id, input);
    }
}
