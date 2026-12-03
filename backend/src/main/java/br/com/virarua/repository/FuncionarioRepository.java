package br.com.virarua.repository;

import br.com.virarua.entity.Funcionario;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FuncionarioRepository extends JpaRepository<Funcionario, Long> {
    Optional<Funcionario> findByUsuario_IdAndAtivoTrue(long usuarioId);

    @Query("""
        select distinct permissao.codigo
        from Funcionario funcionario join funcionario.cargos cargo join cargo.permissoes permissao
        where funcionario.id = :funcionarioId
        order by permissao.codigo
        """)
    List<String> findPermissionCodes(@Param("funcionarioId") long funcionarioId);
}
