package br.com.virarua.repository;

import br.com.virarua.entity.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {
    boolean existsByEmail(String email);

    Optional<Usuario> findByEmailAndAtivoTrue(String email);

    Optional<Usuario> findByIdAndAtivoTrue(long id);
}
