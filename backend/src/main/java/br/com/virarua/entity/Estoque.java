package br.com.virarua.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "estoque")
public class Estoque {
    @Id
    @Column(name = "variacao_id")
    private Long id;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "variacao_id", nullable = false)
    private Variacao variacao;

    @Column(nullable = false)
    private int fisico;

    @Column(nullable = false)
    private int reservado;

    @Column(name = "limite_baixo", nullable = false)
    private int limiteBaixo = 3;

    @Column(name = "custo_medio", precision = 19, scale = 6)
    private BigDecimal custoMedio;

    public Variacao getVariacao() {
        return variacao;
    }

    public void setVariacao(Variacao variacao) {
        this.variacao = variacao;
    }

    public int getFisico() {
        return fisico;
    }

    public void setFisico(int fisico) {
        this.fisico = fisico;
    }

    public int getReservado() {
        return reservado;
    }

    public void setReservado(int reservado) {
        this.reservado = reservado;
    }

    public int getLimiteBaixo() {
        return limiteBaixo;
    }

    public void setLimiteBaixo(int limiteBaixo) {
        this.limiteBaixo = limiteBaixo;
    }

    public BigDecimal getCustoMedio() {
        return custoMedio;
    }

    public void setCustoMedio(BigDecimal custoMedio) {
        this.custoMedio = custoMedio;
    }

    public int getDisponivel() {
        return fisico - reservado;
    }

    public void movimentar(int deltaFisico, int deltaReservado) {
        fisico += deltaFisico;
        reservado += deltaReservado;
    }
}
