package br.com.virarua.repository;

import br.com.virarua.entity.MovimentoCaixa;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.math.BigDecimal;

public interface MovimentoCaixaRepository extends JpaRepository<MovimentoCaixa, Long> {
    interface Balance {
        String getMetodo();
        BigDecimal getSaldo();
    }

    List<MovimentoCaixa> findTop20BySessao_IdOrderByIdDesc(long sessaoId);

    @Query("""
        select movimento.metodo as metodo,
            sum(case when movimento.tipo = 'SANGRIA' then -movimento.valor else movimento.valor end) as saldo
        from MovimentoCaixa movimento where movimento.sessao.id = :sessaoId group by movimento.metodo
        """)
    List<Balance> findBalances(long sessaoId);
}
