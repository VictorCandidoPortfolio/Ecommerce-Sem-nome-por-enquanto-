package br.com.virarua.controller;

import br.com.virarua.dto.FreteDto;
import br.com.virarua.service.FreteService;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import org.springframework.web.bind.annotation.*;

@RestController
class FreteController {
    private final FreteService fretes;

    FreteController(FreteService fretes) {
        this.fretes = fretes;
    }

    @GetMapping("/api/frete")
    FreteDto.Freight cotar(@RequestParam @Size(max = 9) String cep,
        @RequestParam(defaultValue = "São Paulo") @Size(max = 80) String cidade, @RequestParam(defaultValue = "SP") @Size(max = 2) String uf,
        @RequestParam(defaultValue = "") @Size(max = 80) String bairro,
        @RequestParam(defaultValue = "0") @PositiveOrZero @Digits(integer = 12,fraction = 2) BigDecimal subtotal) {
        return fretes.freight(cep, cidade, uf, bairro, subtotal);
    }
}
