package br.com.virarua.controller;

import br.com.virarua.dto.CaixaDto;
import br.com.virarua.model.Actor;
import br.com.virarua.service.CaixaService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/gestao/caixa")
class CaixaController {
    private final CaixaService register;

    CaixaController(CaixaService register) {
        this.register = register;
    }

    @SecurityRequirement(name = "bearerAuth")
    @GetMapping
    CaixaDto.Session consultar() {
        return register.session();
    }

    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/abrir")
    CaixaDto.Session abrir(@AuthenticationPrincipal Actor actor, @Valid @RequestBody CaixaDto.Open input) {
        return register.open(actor, input);
    }

    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/movimento")
    CaixaDto.Session movimentar(@AuthenticationPrincipal Actor actor, @Valid @RequestBody CaixaDto.Movement input) {
        return register.movement(actor, input);
    }

    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/fechar")
    CaixaDto.Session fechar(@AuthenticationPrincipal Actor actor, @Valid @RequestBody CaixaDto.Close input) {
        return register.close(actor, input);
    }
}
