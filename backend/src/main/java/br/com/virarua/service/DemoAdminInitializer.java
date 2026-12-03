package br.com.virarua.service;

import br.com.virarua.entity.Funcionario;
import br.com.virarua.entity.Usuario;
import br.com.virarua.repository.CargoRepository;
import br.com.virarua.repository.FuncionarioRepository;
import br.com.virarua.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class DemoAdminInitializer implements ApplicationRunner {
    private final UsuarioRepository usuarios;
    private final FuncionarioRepository funcionarios;
    private final CargoRepository cargos;
    private final AuthService auth;
    private final String email;
    private final String password;

    DemoAdminInitializer(UsuarioRepository usuarios, FuncionarioRepository funcionarios, CargoRepository cargos,
                         AuthService auth, @Value("${demo.admin-email}") String email,
                         @Value("${demo.admin-password}") String password) {
        this.usuarios = usuarios;
        this.funcionarios = funcionarios;
        this.cargos = cargos;
        this.auth = auth;
        this.email = AuthService.normalize(email);
        this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (usuarios.existsByEmail(email)) return;
        Usuario usuario = usuarios.save(new Usuario(email, auth.hashPassword(password), "Operação Vira Rua", null));
        funcionarios.save(new Funcionario(usuario, cargos.getReferenceById(1L)));
    }
}
