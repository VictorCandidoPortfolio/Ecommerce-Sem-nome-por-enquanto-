package br.com.virarua;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;

import static br.com.virarua.Api.*;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;

@Service
public class Identity implements ApplicationRunner {
    public record Actor(long id, String nome, String email, Long clienteId, Long funcionarioId, List<String> permissoes) {}
    public record Session(String token, Actor usuario) {}
    public record Login(@NotBlank @Email @Size(max=254) String email, @NotBlank @Size(max=72) String senha) {}
    public record Signup(@NotBlank @Size(max=100) String nome, @NotBlank @Email @Size(max=254) String email,
                         @NotBlank @Size(max=25) String telefone, @NotBlank @Size(min=8,max=72) String senha) {}

    private final Api api;
    private final BCryptPasswordEncoder password = new BCryptPasswordEncoder(12);
    private final String unknownAccountHash = password.encode(UUID.randomUUID().toString());
    private final SecureRandom random = new SecureRandom();
    private final String demoEmail;
    private final String demoPassword;
    private final byte[] cpfSecret;

    Identity(Api api, @Value("${demo.admin-email}") String demoEmail, @Value("${demo.admin-password}") String demoPassword,
             @Value("${CPF_SECRET:vira-rua-chave-cpf-demo-local}") String cpfSecret) {
        this.api = api;
        this.demoEmail = normalize(demoEmail);
        this.demoPassword = demoPassword;
        this.cpfSecret = cpfSecret.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (api.rows("SELECT id FROM usuario WHERE email=?", demoEmail).isEmpty()) {
            long user = api.insert("INSERT INTO usuario (email,senha_hash,nome) VALUES (?,?,?)",
                demoEmail, password.encode(demoPassword), "Operação Vira Rua");
            long staff = api.insert("INSERT INTO funcionario (usuario_id) VALUES (?)", user);
            api.db.update("INSERT INTO funcionario_cargo VALUES (?,1)", staff);
        }
    }

    @Transactional
    public Session signup(Signup input) {
        if (input.senha().getBytes(StandardCharsets.UTF_8).length > 72) throw bad("Use uma senha de até 72 bytes.");
        long id = api.insert("INSERT INTO usuario (email,senha_hash,nome,telefone) VALUES (?,?,?,?)",
            normalize(input.email()), password.encode(input.senha()), input.nome().strip(), input.telefone().strip());
        long customer = api.insert("INSERT INTO cliente (usuario_id) VALUES (?)", id);
        api.db.update("INSERT INTO carrinho (cliente_id) VALUES (?)", customer);
        return session(id);
    }

    public Session login(Login input, boolean management) {
        var users = api.rows("SELECT id,senha_hash FROM usuario WHERE email=? AND ativo=TRUE", normalize(input.email()));
        String hash = users.isEmpty() ? unknownAccountHash : str(users.getFirst(), "senha_hash");
        if (input.senha().getBytes(StandardCharsets.UTF_8).length > 72 || !password.matches(input.senha(), hash) || users.isEmpty()) {
            throw new Failure(HttpStatus.UNAUTHORIZED, "E-mail ou senha inválidos.");
        }
        long userId = id(users.getFirst(), "id");
        Actor actor = actor(userId);
        if (management && !actor.permissoes().contains("GESTAO")) throw forbidden("Sua conta não tem acesso à gestão.");
        if (!management && actor.clienteId() == null) throw forbidden("Entre com uma conta de cliente.");
        return session(userId);
    }

    private Session session(long id) {
        var tokenBytes = new byte[32];
        random.nextBytes(tokenBytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
        api.db.update("INSERT INTO sessao_auth VALUES (?,?,?)", hash(token), id, LocalDateTime.now(ZoneOffset.UTC).plusHours(4));
        return new Session(token, actor(id));
    }

    Optional<Actor> authenticate(String token) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) return Optional.empty();
        return api.rows("""
            SELECT s.usuario_id FROM sessao_auth s JOIN usuario u ON u.id=s.usuario_id
            WHERE s.token_hash=? AND s.expira_em>UTC_TIMESTAMP(6) AND u.ativo=TRUE
            """, hash(token)).stream().findFirst().map(row -> actor(id(row, "usuario_id")));
    }

    void logout(String authorization) {
        api.db.update("DELETE FROM sessao_auth WHERE token_hash=?", hash(authorization.substring(7)));
    }

    @Scheduled(fixedDelay=3600000)
    void clearSessions() {
        api.db.update("DELETE FROM sessao_auth WHERE expira_em<=UTC_TIMESTAMP(6)");
    }

    private Actor actor(long id) {
        var account = api.one("""
            SELECT u.id,u.nome,u.email,c.id AS clienteId,f.id AS funcionarioId
            FROM usuario u LEFT JOIN cliente c ON c.usuario_id=u.id
            LEFT JOIN funcionario f ON f.usuario_id=u.id AND f.ativo=TRUE WHERE u.id=?
            """, id);
        var permissions = api.db.queryForList("""
            SELECT DISTINCT cp.permissao_codigo FROM funcionario f
            JOIN funcionario_cargo fc ON fc.funcionario_id=f.id JOIN cargo_permissao cp ON cp.cargo_id=fc.cargo_id
            WHERE f.usuario_id=? AND f.ativo=TRUE ORDER BY cp.permissao_codigo
            """, String.class, id);
        return new Actor(id, str(account, "nome"), str(account, "email"), (Long) account.get("clienteId"),
            (Long) account.get("funcionarioId"), permissions);
    }

    static long customer(Actor actor) {
        if (actor.clienteId() == null) throw forbidden("Esta ação exige uma conta de cliente.");
        return actor.clienteId();
    }

    static void require(Actor actor, String permission) {
        if (!actor.permissoes().contains(permission)) throw forbidden("Sua conta não tem permissão para esta ação.");
    }

    String cpfIndex(String raw) {
        String digits = raw.replaceAll("[.\\- ]", "");
        if (!digits.matches("[0-9]{11}") || digits.chars().distinct().count() == 1
            || !cpfDigit(digits, 9) || !cpfDigit(digits, 10)) throw bad("Informe um CPF válido.");
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(cpfSecret, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(digits.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private boolean cpfDigit(String digits, int position) {
        int sum = 0;
        for (int index = 0; index < position; index++) sum += (digits.charAt(index) - '0') * (position + 1 - index);
        return ((sum * 10) % 11) % 10 == digits.charAt(position) - '0';
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static String normalize(String email) { return email.strip().toLowerCase(Locale.ROOT); }
}

@Configuration
class Security {
    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, Identity identity) throws Exception {
        return http.csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .requestCache(cache -> cache.disable())
            .formLogin(login -> login.disable()).httpBasic(basic -> basic.disable()).logout(logout -> logout.disable())
            .addFilterBefore(new OncePerRequestFilter() {
                @Override
                protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                        throws ServletException, IOException {
                    String header = request.getHeader("Authorization");
                    if (header != null && header.startsWith("Bearer ")) {
                        identity.authenticate(header.substring(7)).ifPresent(actor -> {
                            var authorities = actor.permissoes().stream().map(SimpleGrantedAuthority::new).toList();
                            SecurityContextHolder.getContext().setAuthentication(
                                UsernamePasswordAuthenticationToken.authenticated(actor, null, authorities));
                        });
                    }
                    chain.doFilter(request, response);
                }
            }, AnonymousAuthenticationFilter.class)
            .exceptionHandling(errors -> errors
                .authenticationEntryPoint((req,res,e) -> error(res, 401, "Entre para continuar."))
                .accessDeniedHandler((req,res,e) -> error(res, 403, "Sua conta não tem acesso a esta área.")))
            .authorizeHttpRequests(rules -> rules
                .requestMatchers("/actuator/health","/error","/swagger-ui.html","/swagger-ui/**","/v3/api-docs/**").permitAll()
                .requestMatchers(GET,"/api/catalogo/**","/api/frete").permitAll()
                .requestMatchers(POST,"/api/auth/login","/api/auth/cadastro","/api/auth/gestao").permitAll()
                .requestMatchers("/api/gestao/**").hasAuthority("GESTAO")
                .anyRequest().authenticated())
            .build();
    }

    private void error(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"mensagem\":\"" + message + "\"}");
    }
}

@RestController
@RequestMapping("/api/auth")
class IdentityController {
    private final Identity identity;

    IdentityController(Identity identity) {
        this.identity = identity;
    }

    @PostMapping("/cadastro")
    @ResponseStatus(HttpStatus.CREATED)
    Identity.Session signup(@Valid @RequestBody Identity.Signup input) { return identity.signup(input); }

    @PostMapping("/login")
    Identity.Session login(@Valid @RequestBody Identity.Login input) { return identity.login(input, false); }

    @PostMapping("/gestao")
    Identity.Session staff(@Valid @RequestBody Identity.Login input) { return identity.login(input, true); }

    @GetMapping("/eu")
    Identity.Actor me(@AuthenticationPrincipal Identity.Actor actor) { return actor; }

    @PostMapping("/sair")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@RequestHeader("Authorization") String authorization) { identity.logout(authorization); }
}
