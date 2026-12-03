package br.com.virarua.controller;

import br.com.virarua.dto.PedidoDto;
import br.com.virarua.dto.VendaDto;
import br.com.virarua.model.Actor;
import br.com.virarua.service.VendaService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
class VendaController {
    private final VendaService vendas;

    VendaController(VendaService vendas) {
        this.vendas = vendas;
    }

    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/api/gestao/pdv/vendas")
    @ResponseStatus(HttpStatus.CREATED)
    PedidoDto.Order registrar(@AuthenticationPrincipal Actor actor, @Valid @RequestBody VendaDto.Sale input) {
        return vendas.sell(actor, input);
    }
}
