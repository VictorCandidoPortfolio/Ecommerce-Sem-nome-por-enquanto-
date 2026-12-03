package br.com.virarua.controller;

import br.com.virarua.dto.EstoqueDto;
import br.com.virarua.dto.ProdutoDto;
import br.com.virarua.model.Actor;
import br.com.virarua.service.EstoqueService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/gestao/estoque")
class EstoqueController {
    private final EstoqueService estoque;

    EstoqueController(EstoqueService estoque) {
        this.estoque = estoque;
    }

    @SecurityRequirement(name = "bearerAuth")
    @GetMapping
    List<ProdutoDto.Product> listar() {
        return estoque.listProducts();
    }

    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/{id}/movimentos")
    List<EstoqueDto.StockMovement> listarMovimentos(@PathVariable long id) {
        return estoque.stockLog(id);
    }

    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void ajustar(@AuthenticationPrincipal Actor actor, @PathVariable long id, @Valid @RequestBody EstoqueDto.StockInput input) {
        estoque.adjust(actor, id, input);
    }
}
