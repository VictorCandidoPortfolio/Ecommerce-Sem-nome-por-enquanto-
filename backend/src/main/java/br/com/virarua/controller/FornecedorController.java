package br.com.virarua.controller;

import br.com.virarua.dto.CommonDto;
import br.com.virarua.dto.FornecedorDto;
import br.com.virarua.model.Actor;
import br.com.virarua.service.FornecedorService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/gestao/fornecedores")
class FornecedorController {
    private final FornecedorService fornecedores;

    FornecedorController(FornecedorService fornecedores) {
        this.fornecedores = fornecedores;
    }

    @SecurityRequirement(name = "bearerAuth")
    @GetMapping
    List<FornecedorDto.SupplierEntry> listar() {
        return fornecedores.suppliers();
    }

    @SecurityRequirement(name = "bearerAuth")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CommonDto.Id cadastrar(@Valid @RequestBody FornecedorDto.Supplier input) {
        return new CommonDto.Id(fornecedores.createSupplier(input));
    }

    @SecurityRequirement(name = "bearerAuth")
    @PutMapping("/{id}")
    CommonDto.Id editar(@AuthenticationPrincipal Actor actor, @PathVariable long id,
        @Valid @RequestBody FornecedorDto.Supplier input) {
        return new CommonDto.Id(fornecedores.updateSupplier(actor, id, input));
    }
}
