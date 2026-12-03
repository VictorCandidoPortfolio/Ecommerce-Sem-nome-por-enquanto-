package br.com.virarua.controller;

import br.com.virarua.dto.CategoriaDto;
import br.com.virarua.dto.CommonDto;
import br.com.virarua.model.Actor;
import br.com.virarua.service.CategoriaService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/gestao/categorias")
class CategoriaController {
    private final CategoriaService categorias;

    CategoriaController(CategoriaService categorias) {
        this.categorias = categorias;
    }

    @SecurityRequirement(name = "bearerAuth")
    @GetMapping
    List<CategoriaDto.CategoryEntry> listar() {
        return categorias.categories();
    }

    @SecurityRequirement(name = "bearerAuth")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CommonDto.Id cadastrar(@Valid @RequestBody CategoriaDto.CategoryInput input) {
        return new CommonDto.Id(categorias.createCategory(input));
    }

    @SecurityRequirement(name = "bearerAuth")
    @PutMapping("/{id}")
    CommonDto.Id editar(@AuthenticationPrincipal Actor actor, @PathVariable long id,
        @Valid @RequestBody CategoriaDto.CategoryInput input) {
        return new CommonDto.Id(categorias.updateCategory(actor, id, input));
    }
}
