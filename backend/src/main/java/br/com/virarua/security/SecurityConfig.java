package br.com.virarua.security;

import br.com.virarua.dto.CommonDto;
import br.com.virarua.service.AuthService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Objects;

import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;

@Configuration
class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    SecretKey jwtKey(@Value("${app.jwt.secret}") String configuredSecret) {
        byte[] bytes;
        if (configuredSecret.isBlank()) {
            bytes = new byte[32];
            new SecureRandom().nextBytes(bytes);
        } else {
            bytes = Base64.getDecoder().decode(configuredSecret);
            if (bytes.length < 32) throw new IllegalArgumentException("JWT_SECRET deve conter pelo menos 32 bytes em Base64.");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtKey));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey jwtKey) {
        var decoder = NimbusJwtDecoder.withSecretKey(jwtKey).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
            new JwtTimestampValidator(Duration.ZERO),
            new JwtIssuerValidator(JwtTokens.ISSUER),
            new JwtClaimValidator<Instant>(JwtClaimNames.EXP, Objects::nonNull),
            new JwtClaimValidator<List<String>>(JwtClaimNames.AUD,
                audience -> audience != null && audience.contains(JwtTokens.AUDIENCE))
        ));
        return decoder;
    }

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, AuthService auth, ObjectMapper json) throws Exception {
        var paths = PathPatternRequestMatcher.withDefaults();
        var publicEndpoints = new OrRequestMatcher(
            paths.matcher("/actuator/health"), paths.matcher("/error"), paths.matcher("/swagger-ui.html"),
            paths.matcher("/swagger-ui/**"), paths.matcher("/v3/api-docs/**"),
            paths.matcher(GET, "/api/catalogo/**"), paths.matcher(GET, "/api/frete"),
            paths.matcher(POST, "/api/auth/login"), paths.matcher(POST, "/api/auth/cadastro"), paths.matcher(POST, "/api/auth/gestao")
        );
        var bearer = new DefaultBearerTokenResolver();
        AuthenticationEntryPoint unauthorized = (request, response, exception) -> {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
            writeError(json, response, 401, "Entre para continuar.");
        };

        return http.csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .requestCache(cache -> cache.disable())
            .formLogin(login -> login.disable()).httpBasic(basic -> basic.disable()).logout(logout -> logout.disable())
            .oauth2ResourceServer(resource -> resource
                .bearerTokenResolver(request -> publicEndpoints.matches(request) ? null : bearer.resolve(request))
                .authenticationEntryPoint(unauthorized)
                .jwt(jwt -> jwt.jwtAuthenticationConverter(token -> {
                    var actor = auth.authenticate(token).orElseThrow(() -> new InvalidBearerTokenException("Sessão inválida."));
                    return new JwtSessionAuthentication(token, actor);
                })))
            .exceptionHandling(errors -> errors
                .authenticationEntryPoint(unauthorized)
                .accessDeniedHandler((request, response, exception) -> {
                    var principal = request.getUserPrincipal();
                    boolean management = principal instanceof Authentication authentication
                        && authentication.getAuthorities().stream().anyMatch(authority -> "GESTAO".equals(authority.getAuthority()));
                    String message = management
                        ? "Sua conta não tem permissão para esta ação."
                        : "Sua conta não tem acesso a esta área.";
                    writeError(json, response, 403, message);
                }))
            .authorizeHttpRequests(rules -> rules
                .requestMatchers(publicEndpoints).permitAll()
                .requestMatchers("/api/gestao/referencias", "/api/gestao/produtos", "/api/gestao/produtos/**",
                    "/api/gestao/categorias", "/api/gestao/categorias/**", "/api/gestao/fornecedores",
                    "/api/gestao/fornecedores/**", "/api/gestao/banner", "/api/gestao/imagens")
                .access(managementPermission("CATALOGO"))
                .requestMatchers("/api/gestao/estoque", "/api/gestao/estoque/**")
                .access(managementPermission("ESTOQUE"))
                .requestMatchers("/api/gestao/pedidos", "/api/gestao/pedidos/**", "/api/gestao/pos-venda",
                    "/api/gestao/pos-venda/**")
                .access(managementPermission("PEDIDOS"))
                .requestMatchers("/api/gestao/caixa", "/api/gestao/caixa/**", "/api/gestao/pdv/catalogo",
                    "/api/gestao/pdv/vendas")
                .access(managementPermission("CAIXA"))
                .requestMatchers(paths.matcher("/api/gestao/**")).hasAuthority("GESTAO")
                .anyRequest().authenticated())
            .build();
    }

    private AuthorizationManager<RequestAuthorizationContext> managementPermission(String permission) {
        return AuthorizationManagers.allOf(
            AuthorityAuthorizationManager.hasAuthority("GESTAO"), AuthorityAuthorizationManager.hasAuthority(permission));
    }

    private void writeError(ObjectMapper json, HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        json.writeValue(response.getWriter(), new CommonDto.Error(message));
    }
}
