package br.com.virarua.entity;

import jakarta.persistence.*;
import java.io.Serializable;
import java.math.BigDecimal;

@Entity
@Table(name = "conferencia_caixa")
@IdClass(ConferenciaCaixa.Chave.class)
public class ConferenciaCaixa {
    @Id
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sessao_id", nullable = false)
    private SessaoCaixa sessao;

    @Id
    @Column(length = 20)
    private String metodo;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal esperado;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal informado;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal divergencia;

    @Column(length = 255)
    private String justificativa;

    public SessaoCaixa getSessao() {
        return sessao;
    }

    public void setSessao(SessaoCaixa sessao) {
        this.sessao = sessao;
    }

    public String getMetodo() {
        return metodo;
    }

    public void setMetodo(String metodo) {
        this.metodo = metodo;
    }

    public BigDecimal getEsperado() {
        return esperado;
    }

    public void setEsperado(BigDecimal esperado) {
        this.esperado = esperado;
    }

    public BigDecimal getInformado() {
        return informado;
    }

    public void setInformado(BigDecimal informado) {
        this.informado = informado;
    }

    public BigDecimal getDivergencia() {
        return divergencia;
    }

    public void setDivergencia(BigDecimal divergencia) {
        this.divergencia = divergencia;
    }

    public String getJustificativa() {
        return justificativa;
    }

    public void setJustificativa(String justificativa) {
        this.justificativa = justificativa;
    }

    public record Chave(Long sessao, String metodo) implements Serializable {}
}
