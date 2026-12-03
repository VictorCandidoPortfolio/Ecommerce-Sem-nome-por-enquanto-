package br.com.virarua.service;

import br.com.virarua.dto.AuthDto;
import br.com.virarua.entity.Carrinho;
import br.com.virarua.entity.Cliente;
import br.com.virarua.entity.Funcionario;
import br.com.virarua.entity.SessaoAuth;
import br.com.virarua.entity.Usuario;
import br.com.virarua.exception.ApiException;
import br.com.virarua.model.Actor;
import br.com.virarua.repository.CarrinhoRepository;
import br.com.virarua.repository.ClienteRepository;
import br.com.virarua.repository.FuncionarioRepository;
import br.com.virarua.repository.SessaoAuthRepository;
import br.com.virarua.repository.UsuarioRepository;
import br.com.virarua.security.JwtTokens;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import static br.com.virarua.exception.ApiException.bad;
import static br.com.virarua.exception.ApiException.forbidden;

@Service
public class AuthService {
    private static final int BCRYPT_MAX_BYTES = 72;

    private final UsuarioRepository usuarios;
    private final ClienteRepository clientes;
    private final CarrinhoRepository carrinhos;
    private final FuncionarioRepository funcionarios;
    private final SessaoAuthRepository sessoes;
    private final PasswordEncoder passwords;
    private final JwtTokens tokens;
    private final String unknownAccountHash;

    AuthService(UsuarioRepository usuarios, ClienteRepository clientes, CarrinhoRepository carrinhos,
                FuncionarioRepository funcionarios, SessaoAuthRepository sessoes,
                PasswordEncoder passwords, JwtTokens tokens) {
        this.usuarios = usuarios;
        this.clientes = clientes;
        this.carrinhos = carrinhos;
        this.funcionarios = funcionarios;
        this.sessoes = sessoes;
        this.passwords = passwords;
        this.tokens = tokens;
        this.unknownAccountHash = passwords.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public AuthDto.Session signup(AuthDto.Signup input) {
        Usuario usuario = usuarios.save(new Usuario(normalize(input.email()), hashPassword(input.senha()),
            input.nome().strip(), input.telefone().strip()));
        Cliente cliente = clientes.save(new Cliente(usuario));
        carrinhos.save(new Carrinho(cliente));
        return startSession(toActor(usuario));
    }

    @Transactional
    public AuthDto.Session login(AuthDto.Login input, boolean management) {
        var credentials = usuarios.findByEmailAndAtivoTrue(normalize(input.email()));
        String hash = credentials.map(Usuario::getSenhaHash).orElse(unknownAccountHash);
        if (!fitsBcrypt(input.senha()) || !passwords.matches(input.senha(), hash) || credentials.isEmpty()) {
            throw invalidCredentials();
        }
        Actor actor = toActor(credentials.orElseThrow());
        if (management && !actor.permissoes().contains("GESTAO")) throw forbidden("Sua conta não tem acesso à gestão.");
        if (!management && actor.clienteId() == null) throw forbidden("Entre com uma conta de cliente.");
        return startSession(actor);
    }

    private AuthDto.Session startSession(Actor actor) {
        Jwt jwt = tokens.issue(actor.id());
        sessoes.save(new SessaoAuth(tokens.hash(jwt.getTokenValue()), usuarios.getReferenceById(actor.id()),
            LocalDateTime.ofInstant(jwt.getExpiresAt(), ZoneOffset.UTC)));
        return new AuthDto.Session(jwt.getTokenValue(), profile(actor));
    }

    @Transactional(readOnly = true)
    public Optional<Actor> authenticate(Jwt jwt) {
        long user;
        try {
            user = Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException invalidSubject) {
            return Optional.empty();
        }
        if (user <= 0 || !sessoes.existsByTokenHashAndUsuario_IdAndExpiraEmAfter(
                tokens.hash(jwt.getTokenValue()), user, LocalDateTime.now(ZoneOffset.UTC))) {
            return Optional.empty();
        }
        return usuarios.findByIdAndAtivoTrue(user).map(this::toActor);
    }

    private Actor toActor(Usuario usuario) {
        Long clienteId = clientes.findByUsuario_Id(usuario.getId()).map(Cliente::getId).orElse(null);
        Long funcionarioId = funcionarios.findByUsuario_IdAndAtivoTrue(usuario.getId())
            .map(Funcionario::getId).orElse(null);
        List<String> permissoes = funcionarioId == null
            ? List.of()
            : funcionarios.findPermissionCodes(funcionarioId);
        return new Actor(usuario.getId(), usuario.getNome(), usuario.getEmail(), clienteId, funcionarioId, permissoes);
    }

    public AuthDto.User profile(Actor actor) {
        return new AuthDto.User(actor.id(), actor.nome(), actor.email(), actor.clienteId(), actor.funcionarioId(), actor.permissoes());
    }

    @Transactional
    public void logout(Actor actor, Jwt jwt) {
        sessoes.revoke(tokens.hash(jwt.getTokenValue()), actor.id());
    }

    @Scheduled(fixedDelay = 3_600_000)
    @Transactional
    public void clearSessions() {
        sessoes.deleteExpired(LocalDateTime.now(ZoneOffset.UTC));
    }

    String hashPassword(String password) {
        if (!fitsBcrypt(password)) throw bad("Use uma senha de até 72 bytes.");
        return passwords.encode(password);
    }

    private static boolean fitsBcrypt(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length <= BCRYPT_MAX_BYTES;
    }

    static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private ApiException invalidCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "E-mail ou senha inválidos.");
    }
}
