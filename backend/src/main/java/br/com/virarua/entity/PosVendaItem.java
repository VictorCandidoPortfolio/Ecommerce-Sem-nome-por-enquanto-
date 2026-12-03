package br.com.virarua.entity;

import jakarta.persistence.*;
import java.io.Serializable;
import java.math.BigDecimal;

@Entity
@Table(name = "pos_venda_item")
@IdClass(PosVendaItem.Chave.class)
public class PosVendaItem {
    @Id
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pos_venda_id", nullable = false)
    private PosVenda posVenda;

    @Id
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pedido_item_id", nullable = false)
    private PedidoItem pedidoItem;

    @Column(nullable = false)
    private int quantidade;

    @Column(name = "valor_reembolso", precision = 15, scale = 2)
    private BigDecimal valorReembolso;

    @Column(name = "quantidade_reintegrada", nullable = false)
    private int quantidadeReintegrada;

    public PosVenda getPosVenda() {
        return posVenda;
    }

    public void setPosVenda(PosVenda posVenda) {
        this.posVenda = posVenda;
    }

    public PedidoItem getPedidoItem() {
        return pedidoItem;
    }

    public void setPedidoItem(PedidoItem pedidoItem) {
        this.pedidoItem = pedidoItem;
    }

    public int getQuantidade() {
        return quantidade;
    }

    public void setQuantidade(int quantidade) {
        this.quantidade = quantidade;
    }

    public BigDecimal getValorReembolso() {
        return valorReembolso;
    }

    public void setValorReembolso(BigDecimal valorReembolso) {
        this.valorReembolso = valorReembolso;
    }

    public int getQuantidadeReintegrada() {
        return quantidadeReintegrada;
    }

    public void setQuantidadeReintegrada(int quantidadeReintegrada) {
        this.quantidadeReintegrada = quantidadeReintegrada;
    }

    public record Chave(Long posVenda, Long pedidoItem) implements Serializable {}
}
