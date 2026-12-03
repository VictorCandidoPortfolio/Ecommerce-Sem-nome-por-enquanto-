package br.com.virarua.controller;

import br.com.virarua.dto.CarrinhoDto;
import br.com.virarua.model.Actor;
import br.com.virarua.service.CarrinhoService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/carrinho")
class CarrinhoController {
    private final CarrinhoService carrinhos;

    CarrinhoController(CarrinhoService carrinhos) {
        this.carrinhos = carrinhos;
    }

    @SecurityRequirement(name = "bearerAuth")
    @GetMapping
    List<CarrinhoDto.CartItem> consultar(@AuthenticationPrincipal Actor actor) { return carrinhos.cart(actor); }

    @SecurityRequirement(name = "bearerAuth")
    @PutMapping
    List<CarrinhoDto.CartItem> atualizar(@AuthenticationPrincipal Actor actor, @Valid @RequestBody CarrinhoDto.CartChange input) {
        return carrinhos.changeCart(actor, input, false);
    }

    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/mesclar")
    List<CarrinhoDto.CartItem> mesclar(@AuthenticationPrincipal Actor actor, @Valid @RequestBody CarrinhoDto.CartChange input) {
        return carrinhos.changeCart(actor, input, true);
    }
}
