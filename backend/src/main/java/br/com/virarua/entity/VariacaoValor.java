package br.com.virarua.entity;

import jakarta.persistence.*;
import java.io.Serializable;

@Entity
@Table(name = "variacao_valor")
@IdClass(VariacaoValor.Chave.class)
public class VariacaoValor {
    @Id
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "variacao_id", nullable = false)
    private Variacao variacao;

    @Id
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "atributo_id", nullable = false)
    private Atributo atributo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "valor_id", nullable = false)
    private ValorAtributo valor;

    protected VariacaoValor() {}

    public VariacaoValor(Variacao variacao, ValorAtributo valor) {
        this.variacao = variacao;
        this.atributo = valor.getAtributo();
        this.valor = valor;
    }

    public Variacao getVariacao() {
        return variacao;
    }

    public Atributo getAtributo() {
        return atributo;
    }

    public ValorAtributo getValor() {
        return valor;
    }

    public record Chave(Long variacao, Long atributo) implements Serializable {}
}
