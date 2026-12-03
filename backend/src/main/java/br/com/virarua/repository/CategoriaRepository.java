package br.com.virarua.repository;

import br.com.virarua.entity.Categoria;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;
import java.util.List;

public interface CategoriaRepository extends JpaRepository<Categoria, Long> {
    List<Categoria> findByAtivoTrueOrderByOrdemAscIdAsc();

    List<Categoria> findAllByOrderByNomeAscIdAsc();

    Optional<Categoria> findByIdAndAtivoTrue(long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select categoria from Categoria categoria order by categoria.id")
    List<Categoria> lockHierarchy();
}
