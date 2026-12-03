package br.com.virarua.repository;

import br.com.virarua.entity.Pedido;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public interface RelatorioRepository extends JpaRepository<Pedido, Long> {
    interface Channel {
        String getCanal();
        long getPedidos();
        BigDecimal getValor();
    }

    interface Highlight {
        String getNome();
        long getUnidades();
    }

    interface LowStock {
        String getNome();
        String getSku();
        int getDisponivel();
    }

    interface Sales {
        long getPedidos();
        BigDecimal getBruto();
        BigDecimal getDescontos();
        BigDecimal getFrete();
        BigDecimal getPago();
    }

    interface Costs {
        BigDecimal getCustoConhecido();
        long getUnidadesSemCusto();
    }

    @Query("""
        select pedido.canal as canal, count(pedido) as pedidos, sum(pedido.total) as valor
        from Pedido pedido where pedido.pagoEm >= :start and pedido.pagoEm < :end
        group by pedido.canal
        """)
    List<Channel> salesChannels(LocalDateTime start, LocalDateTime end);

    @Query("""
        select item.nomeSnapshot as nome, sum(item.quantidade) as unidades
        from PedidoItem item join item.pedido pedido
        where pedido.pagoEm >= :start and pedido.pagoEm < :end and pedido.status <> 'CANCELADO'
        group by item.nomeSnapshot order by unidades desc limit 8
        """)
    List<Highlight> productHighlights(LocalDateTime start, LocalDateTime end);

    @Query("""
        select produto.nome as nome, variacao.sku as sku, estoque.fisico - estoque.reservado as disponivel
        from Estoque estoque join estoque.variacao variacao join variacao.produto produto
        where produto.ativo = true and variacao.ativo = true and estoque.fisico - estoque.reservado <= estoque.limiteBaixo
        order by disponivel, variacao.sku limit 20
        """)
    List<LowStock> lowStock();

    long countByStatus(String status);

    @Query("""
        select count(pedido) as pedidos, coalesce(sum(pedido.subtotal), 0.00) as bruto,
            coalesce(sum(pedido.descontoTotal), 0.00) as descontos,
            coalesce(sum(pedido.frete), 0.00) as frete, coalesce(sum(pedido.total), 0.00) as pago
        from Pedido pedido where pedido.pagoEm >= :start and pedido.pagoEm < :end
        """)
    Sales salesTotals(LocalDateTime start, LocalDateTime end);

    @Query("""
        select coalesce(sum(reembolso.valor), 0.00) from Reembolso reembolso
        where reembolso.status = 'PROCESSADO' and reembolso.criadoEm >= :start and reembolso.criadoEm < :end
        """)
    BigDecimal refundTotals(LocalDateTime start, LocalDateTime end);

    @Query("""
        select coalesce(sum(item.quantidade * item.custoUnitarioSnapshot), 0.00) as custoConhecido,
            coalesce(sum(case when item.custoUnitarioSnapshot is null then item.quantidade else 0 end), 0) as unidadesSemCusto
        from PedidoItem item join item.pedido pedido where pedido.concluidoEm >= :start and pedido.concluidoEm < :end
        """)
    Costs knownCostTotals(LocalDateTime start, LocalDateTime end);

    @Query("""
        select pedido from Pedido pedido
        where pedido.pagoEm >= :start and pedido.pagoEm < :end and (:channel = 'TODOS' or pedido.canal = :channel)
        order by pedido.pagoEm desc
        """)
    List<Pedido> csvOrders(LocalDateTime start, LocalDateTime end, String channel);
}
