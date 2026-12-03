package br.com.virarua.controller;

import br.com.virarua.dto.RelatorioDto;
import br.com.virarua.service.RelatorioService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.constraints.*;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
class RelatorioController {
    private final RelatorioService reports;

    RelatorioController(RelatorioService reports) {
        this.reports = reports;
    }

    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/api/gestao/dashboard")
    RelatorioDto.Dashboard consultarIndicadores(@RequestParam(defaultValue = "30") @Min(1) @Max(365) int dias) {
        return reports.dashboard(dias);
    }

    @SecurityRequirement(name = "bearerAuth")
    @GetMapping(value = "/api/gestao/vendas.csv", produces="text/csv;charset=UTF-8")
    ResponseEntity<String> exportarVendas(@RequestParam(defaultValue = "30") @Min(1) @Max(365) int dias,
        @RequestParam(defaultValue = "TODOS") @Pattern(regexp = "TODOS|ONLINE|PDV") String canal) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
            .header("Content-Disposition", "attachment; filename=vendas-vira-rua.csv").body(reports.csv(dias, canal));
    }
}
