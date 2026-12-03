package br.com.virarua.repository;

import br.com.virarua.entity.UsoCupom;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.Optional;

public interface UsoCupomRepository extends JpaRepository<UsoCupom, Long> {
    @Query("select uso from UsoCupom uso join fetch uso.cupom where uso.pedido.id = :pedidoId")
    Optional<UsoCupom> findByOrder(long pedidoId);
}
