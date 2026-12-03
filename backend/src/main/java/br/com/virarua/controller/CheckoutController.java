package br.com.virarua.controller;

import br.com.virarua.dto.CheckoutDto;
import br.com.virarua.dto.PedidoDto;
import br.com.virarua.model.Actor;
import br.com.virarua.service.CheckoutService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/checkout")
class CheckoutController {
    private final CheckoutService checkout;

    CheckoutController(CheckoutService checkout) {
        this.checkout = checkout;
    }

    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/cotacao")
    CheckoutDto.Quote cotar(@AuthenticationPrincipal Actor actor, @Valid @RequestBody CheckoutDto.QuoteInput input) {
        return checkout.quote(actor, input);
    }

    @SecurityRequirement(name = "bearerAuth")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    PedidoDto.Order finalizar(@AuthenticationPrincipal Actor actor, @Valid @RequestBody CheckoutDto.Checkout input) {
        return checkout.checkout(actor, input);
    }
}
