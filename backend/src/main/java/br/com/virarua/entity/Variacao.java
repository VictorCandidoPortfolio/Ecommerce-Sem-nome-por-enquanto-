package br.com.virarua.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "variacao")
public class Variacao {
    public BigDecimal precoEfetivo() {
        return preco == null ? produto.getPrecoBase() : preco;
    }

    public boolean estaDisponivelParaVenda() {
        return ativo && produto.isAtivo();
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "produto_id", nullable = false)
    private Produto produto;

    @Column(nullable = false, unique = true, length = 60)
    private String sku;

    @Column(name = "codigo_barras", unique = true, length = 60)
    private String codigoBarras;

    @Column(precision = 15, scale = 2)
    private BigDecimal preco;

    @Column(nullable = false)
    private boolean ativo = true;

    public Long getId() {
        return id;
    }

    public Produto getProduto() {
        return produto;
    }

    public void setProduto(Produto produto) {
        this.produto = produto;
    }

    public String getSku() {
        return sku;
    }

    public void setSku(String sku) {
        this.sku = sku;
    }

    public String getCodigoBarras() {
        return codigoBarras;
    }

    public void setCodigoBarras(String codigoBarras) {
        this.codigoBarras = codigoBarras;
    }

    public BigDecimal getPreco() {
        return preco;
    }

    public void setPreco(BigDecimal preco) {
        this.preco = preco;
    }

    public boolean isAtivo() {
        return ativo;
    }

    public void setAtivo(boolean ativo) {
        this.ativo = ativo;
    }
}
