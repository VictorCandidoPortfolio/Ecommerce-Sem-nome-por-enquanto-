package br.com.virarua.repository;

import br.com.virarua.entity.Endereco;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.Optional;

public interface EnderecoRepository extends JpaRepository<Endereco, Long> {
    @Query("""
        select endereco.id from Endereco endereco
        where endereco.cliente.id = :clienteId and endereco.cep = :cep and endereco.logradouro = :logradouro
            and endereco.numero = :numero and endereco.complemento is not distinct from :complemento
            and endereco.bairro = :bairro and endereco.cidade = :cidade and endereco.uf = :uf
            and endereco.destinatario = :destinatario
        order by endereco.id
        limit 1
        """)
    Optional<Long> findMatchingId(long clienteId, String cep, String logradouro, String numero, String complemento,
                                  String bairro, String cidade, String uf, String destinatario);
}
