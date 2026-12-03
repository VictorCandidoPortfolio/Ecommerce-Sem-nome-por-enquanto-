package br.com.virarua.controller;

import br.com.virarua.dto.ReferenciasCatalogoDto;
import br.com.virarua.service.ReferenciasCatalogoService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.web.bind.annotation.*;

@RestController
class ReferenciasCatalogoController {
    private final ReferenciasCatalogoService referencias;

    ReferenciasCatalogoController(ReferenciasCatalogoService referencias) {
        this.referencias = referencias;
    }

    @GetMapping("/api/catalogo/filtros")
    ReferenciasCatalogoDto.References listarFiltros() {
        return referencias.references(false);
    }

    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/api/gestao/referencias")
    ReferenciasCatalogoDto.References listarReferencias() {
        return referencias.references(true);
    }
}
