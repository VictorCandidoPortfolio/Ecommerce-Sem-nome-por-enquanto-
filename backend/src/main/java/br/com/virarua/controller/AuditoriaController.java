package br.com.virarua.controller;

import br.com.virarua.dto.AuditoriaDto;
import br.com.virarua.service.AuditoriaService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
class AuditoriaController {
    private final AuditoriaService audit;

    AuditoriaController(AuditoriaService audit) {
        this.audit = audit;
    }

    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/api/gestao/auditoria")
    List<AuditoriaDto.AuditEntry> listar() {
        return audit.list();
    }
}
