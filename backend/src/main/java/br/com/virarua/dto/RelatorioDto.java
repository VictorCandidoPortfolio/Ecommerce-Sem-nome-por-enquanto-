package br.com.virarua.dto;

import java.math.BigDecimal;
import java.util.List;

public final class RelatorioDto {
    private RelatorioDto() {}

    public record Sales(long pedidos, BigDecimal bruto, BigDecimal descontos, BigDecimal frete, BigDecimal pago,
        BigDecimal reembolsos, BigDecimal custoConhecido, long unidadesSemCusto) {}

    public record Channel(String canal, long pedidos, BigDecimal valor) {}

    public record Highlight(String nome, long unidades) {}

    public record LowStock(String nome, String sku, int disponivel) {}

    public record Dashboard(Sales hoje, Sales periodo, List<Channel> canais, List<Highlight> destaques,
        List<LowStock> baixoEstoque, long aguardandoAceite) {}

}
