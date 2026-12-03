package br.com.virarua.repository;

import br.com.virarua.entity.ValorAtributo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;

public interface ValorAtributoRepository extends JpaRepository<ValorAtributo, Long> {
    @Query("select valor from ValorAtributo valor join fetch valor.atributo order by valor.atributo.id, valor.id")
    List<ValorAtributo> findOptions();
}
