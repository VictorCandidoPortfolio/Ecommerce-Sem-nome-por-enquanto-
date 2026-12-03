package br.com.virarua.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "pedido_item")
public class PedidoItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pedido_id", nullable = false)
    private Pedido pedido;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "variacao_id", nullable = false)
    private Variacao variacao;

    @Column(name = "sku_snapshot", nullable = false, length = 60)
    private String skuSnapshot;

    @Column(name = "nome_snapshot", nullable = false, length = 100)
    private String nomeSnapshot;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "atributos_snapshot", nullable = false, columnDefinition = "json")
    private String atributosSnapshot;

    @Column(nullable = false)
    private int quantidade;

    @Column(name = "preco_unitario", nullable = false, precision = 15, scale = 2)
    private BigDecimal precoUnitario;

    @Column(name = "desconto_rateado", nullable = false, precision = 15, scale = 2)
    private BigDecimal descontoRateado;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal total;

    @Column(name = "custo_unitario_snapshot", precision = 19, scale = 6)
    private BigDecimal custoUnitarioSnapshot;

    public Long getId() {
        return id;
    }

    public Pedido getPedido() {
        return pedido;
    }

    public void setPedido(Pedido pedido) {
        this.pedido = pedido;
    }

    public Variacao getVariacao() {
        return variacao;
    }

    public void setVariacao(Variacao variacao) {
        this.variacao = variacao;
    }

    public String getSkuSnapshot() {
        return skuSnapshot;
    }

    public void setSkuSnapshot(String skuSnapshot) {
        this.skuSnapshot = skuSnapshot;
    }

    public String getNomeSnapshot() {
        return nomeSnapshot;
    }

    public void setNomeSnapshot(String nomeSnapshot) {
        this.nomeSnapshot = nomeSnapshot;
    }

    public String getAtributosSnapshot() {
        return atributosSnapshot;
    }

    public void setAtributosSnapshot(String atributosSnapshot) {
        this.atributosSnapshot = atributosSnapshot;
    }

    public int getQuantidade() {
        return quantidade;
    }

    public void setQuantidade(int quantidade) {
        this.quantidade = quantidade;
    }

    public BigDecimal getPrecoUnitario() {
        return precoUnitario;
    }

    public void setPrecoUnitario(BigDecimal precoUnitario) {
        this.precoUnitario = precoUnitario;
    }

    public BigDecimal getDescontoRateado() {
        return descontoRateado;
    }

    public void setDescontoRateado(BigDecimal descontoRateado) {
        this.descontoRateado = descontoRateado;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public void setTotal(BigDecimal total) {
        this.total = total;
    }

    public BigDecimal getCustoUnitarioSnapshot() {
        return custoUnitarioSnapshot;
    }

    public void setCustoUnitarioSnapshot(BigDecimal custoUnitarioSnapshot) {
        this.custoUnitarioSnapshot = custoUnitarioSnapshot;
    }
}
