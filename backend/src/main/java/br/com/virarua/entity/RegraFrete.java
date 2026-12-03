package br.com.virarua.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "regra_frete")
public class RegraFrete {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nome;

    @Column(nullable = false, length = 100)
    private String cidade;

    @Column(nullable = false, length = 2, columnDefinition = "char(2)")
    private String uf;

    @Column(length = 80)
    private String bairro;

    @Column(name = "cep_inicio", length = 8, columnDefinition = "char(8)")
    private String cepInicio;

    @Column(name = "cep_fim", length = 8, columnDefinition = "char(8)")
    private String cepFim;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal valor;

    @Column(name = "prazo_dias", nullable = false)
    private int prazoDias;

    @Column(name = "minimo_frete_gratis", precision = 15, scale = 2)
    private BigDecimal minimoFreteGratis;

    @Column(nullable = false)
    private int prioridade;

    @Column(nullable = false)
    private boolean ativa = true;

    public Long getId() {
        return id;
    }

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        this.nome = nome;
    }

    public String getCidade() {
        return cidade;
    }

    public void setCidade(String cidade) {
        this.cidade = cidade;
    }

    public String getUf() {
        return uf;
    }

    public void setUf(String uf) {
        this.uf = uf;
    }

    public String getBairro() {
        return bairro;
    }

    public void setBairro(String bairro) {
        this.bairro = bairro;
    }

    public String getCepInicio() {
        return cepInicio;
    }

    public void setCepInicio(String cepInicio) {
        this.cepInicio = cepInicio;
    }

    public String getCepFim() {
        return cepFim;
    }

    public void setCepFim(String cepFim) {
        this.cepFim = cepFim;
    }

    public BigDecimal getValor() {
        return valor;
    }

    public void setValor(BigDecimal valor) {
        this.valor = valor;
    }

    public int getPrazoDias() {
        return prazoDias;
    }

    public void setPrazoDias(int prazoDias) {
        this.prazoDias = prazoDias;
    }

    public BigDecimal getMinimoFreteGratis() {
        return minimoFreteGratis;
    }

    public void setMinimoFreteGratis(BigDecimal minimoFreteGratis) {
        this.minimoFreteGratis = minimoFreteGratis;
    }

    public int getPrioridade() {
        return prioridade;
    }

    public void setPrioridade(int prioridade) {
        this.prioridade = prioridade;
    }

    public boolean isAtiva() {
        return ativa;
    }

    public void setAtiva(boolean ativa) {
        this.ativa = ativa;
    }
}
