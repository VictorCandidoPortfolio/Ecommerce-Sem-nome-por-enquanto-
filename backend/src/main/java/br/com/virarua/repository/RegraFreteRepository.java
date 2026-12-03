package br.com.virarua.repository;

import br.com.virarua.entity.RegraFrete;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.Optional;

public interface RegraFreteRepository extends JpaRepository<RegraFrete, Long> {
    @Query("""
        select regra from RegraFrete regra
        where regra.ativa = true and regra.cidade = :city and regra.uf = :uf
            and (regra.bairro is null or regra.bairro = :district)
            and (regra.cepInicio is null or regra.cepInicio <= :postalCode)
            and (regra.cepFim is null or regra.cepFim >= :postalCode)
        order by case when regra.bairro is null then 0 else 1 end desc,
            case when regra.cepInicio is null then 0 else 1 end desc, regra.prioridade desc, regra.id
        limit 1
        """)
    Optional<RegraFrete> findBestMatch(String city, String uf, String district, String postalCode);
}
