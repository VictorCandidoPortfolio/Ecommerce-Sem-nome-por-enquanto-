package br.com.virarua.repository;

import br.com.virarua.entity.Marca;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MarcaRepository extends JpaRepository<Marca, Long> {
    List<Marca> findAllByOrderByNomeAsc();
}
