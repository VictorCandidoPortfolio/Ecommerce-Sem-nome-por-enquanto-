package br.com.virarua.controller;

import br.com.virarua.dto.CommonDto;
import br.com.virarua.dto.VariacaoDto;
import br.com.virarua.model.Actor;
import br.com.virarua.service.VariacaoService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/gestao/produtos/{id}/variacoes")
class VariacaoController {
    private final VariacaoService variacoes;

    VariacaoController(VariacaoService variacoes) {
        this.variacoes = variacoes;
    }

    @SecurityRequirement(name = "bearerAuth")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CommonDto.Id cadastrar(@AuthenticationPrincipal Actor actor, @PathVariable long id, @Valid @RequestBody VariacaoDto.VariantInput input) {
        return new CommonDto.Id(variacoes.saveVariant(actor, id, null, input));
    }

    @SecurityRequirement(name = "bearerAuth")
    @PutMapping("/{variant}")
    CommonDto.Id editar(@AuthenticationPrincipal Actor actor, @PathVariable long id, @PathVariable long variant,
        @Valid @RequestBody VariacaoDto.VariantInput input) {
        return new CommonDto.Id(variacoes.saveVariant(actor, id, variant, input));
    }
}
