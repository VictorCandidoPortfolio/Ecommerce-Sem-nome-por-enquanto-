package br.com.virarua.controller;

import br.com.virarua.dto.CommonDto;
import br.com.virarua.dto.ProdutoDto;
import br.com.virarua.model.Actor;
import br.com.virarua.service.ProdutoService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
class ProdutoController {
    private final ProdutoService produtos;

    ProdutoController(ProdutoService produtos) {
        this.produtos = produtos;
    }

    @GetMapping("/api/catalogo/produtos")
    List<ProdutoDto.Product> listarCatalogo() {
        return produtos.products(false);
    }

    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/api/gestao/produtos")
    List<ProdutoDto.Product> listarProdutos() {
        return produtos.products(true);
    }

    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/api/gestao/pdv/catalogo")
    List<ProdutoDto.Product> listarProdutosDisponiveis() {
        return produtos.posProducts();
    }

    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/api/gestao/produtos")
    @ResponseStatus(HttpStatus.CREATED)
    CommonDto.Id cadastrar(@AuthenticationPrincipal Actor actor, @Valid @RequestBody ProdutoDto.ProductInput input) {
        return new CommonDto.Id(produtos.saveProduct(actor, null, input));
    }

    @SecurityRequirement(name = "bearerAuth")
    @PutMapping("/api/gestao/produtos/{id}")
    CommonDto.Id editar(@AuthenticationPrincipal Actor actor, @PathVariable long id, @Valid @RequestBody ProdutoDto.ProductInput input) {
        return new CommonDto.Id(produtos.saveProduct(actor, id, input));
    }
}
