package br.com.virarua.repository;

import br.com.virarua.entity.Carrinho;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface CarrinhoRepository extends JpaRepository<Carrinho, Long> {
    Optional<Carrinho> findByCliente_Id(long clienteId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select carrinho from Carrinho carrinho where carrinho.cliente.id = :clienteId")
    Optional<Carrinho> lockByCustomer(long clienteId);
}
