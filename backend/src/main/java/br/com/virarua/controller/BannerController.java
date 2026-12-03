package br.com.virarua.controller;

import br.com.virarua.dto.BannerDto;
import br.com.virarua.model.Actor;
import br.com.virarua.service.BannerService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
class BannerController {
    private final BannerService banners;

    BannerController(BannerService banners) {
        this.banners = banners;
    }

    @GetMapping("/api/catalogo/banner")
    BannerDto.Banner consultar() {
        return banners.banner();
    }

    @SecurityRequirement(name = "bearerAuth")
    @PutMapping("/api/gestao/banner")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void editar(@AuthenticationPrincipal Actor actor, @Valid @RequestBody BannerDto.BannerInput input) {
        banners.updateBanner(actor, input);
    }
}
