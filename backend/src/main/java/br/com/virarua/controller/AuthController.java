package br.com.virarua.controller;

import br.com.virarua.dto.AuthDto;
import br.com.virarua.model.Actor;
import br.com.virarua.service.AuthService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import br.com.virarua.security.JwtSessionAuthentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
class AuthController {
    private final AuthService auth;

    AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/cadastro")
    @ResponseStatus(HttpStatus.CREATED)
    AuthDto.Session signup(@Valid @RequestBody AuthDto.Signup input) {
        return auth.signup(input);
    }

    @PostMapping("/login")
    AuthDto.Session login(@Valid @RequestBody AuthDto.Login input) {
        return auth.login(input, false);
    }

    @PostMapping("/gestao")
    AuthDto.Session staff(@Valid @RequestBody AuthDto.Login input) {
        return auth.login(input, true);
    }

    @GetMapping("/eu")
    @SecurityRequirement(name = "bearerAuth")
    AuthDto.User me(@AuthenticationPrincipal Actor actor) {
        return auth.profile(actor);
    }

    @PostMapping("/sair")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @SecurityRequirement(name = "bearerAuth")
    void logout(@AuthenticationPrincipal Actor actor, JwtSessionAuthentication session) {
        auth.logout(actor, session.getToken());
    }
}
