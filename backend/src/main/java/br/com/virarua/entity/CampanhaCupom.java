package br.com.virarua.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "campanha_cupom")
public class CampanhaCupom {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 30)
    private String codigo;

    @Column(nullable = false, length = 100)
    private String nome;

    @Column(name = "tipo_desconto", nullable = false, length = 15)
    private String tipoDesconto;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal valor;

    @Column(name = "minimo_compra", nullable = false, precision = 15, scale = 2)
    private BigDecimal minimoCompra;

    @Column(name = "max_desconto", precision = 15, scale = 2)
    private BigDecimal maxDesconto;

    @Column(name = "inicio_em", nullable = false)
    private LocalDateTime inicioEm;

    @Column(name = "fim_em", nullable = false)
    private LocalDateTime fimEm;

    @Column(name = "limite_distribuicao", nullable = false)
    private int limiteDistribuicao;

    @Column(nullable = false)
    private boolean ativa = true;

    public Long getId() {
        return id;
    }

    public String getCodigo() {
        return codigo;
    }

    public void setCodigo(String codigo) {
        this.codigo = codigo;
    }

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        this.nome = nome;
    }

    public String getTipoDesconto() {
        return tipoDesconto;
    }

    public void setTipoDesconto(String tipoDesconto) {
        this.tipoDesconto = tipoDesconto;
    }

    public BigDecimal getValor() {
        return valor;
    }

    public void setValor(BigDecimal valor) {
        this.valor = valor;
    }

    public BigDecimal getMinimoCompra() {
        return minimoCompra;
    }

    public void setMinimoCompra(BigDecimal minimoCompra) {
        this.minimoCompra = minimoCompra;
    }

    public BigDecimal getMaxDesconto() {
        return maxDesconto;
    }

    public void setMaxDesconto(BigDecimal maxDesconto) {
        this.maxDesconto = maxDesconto;
    }

    public LocalDateTime getInicioEm() {
        return inicioEm;
    }

    public void setInicioEm(LocalDateTime inicioEm) {
        this.inicioEm = inicioEm;
    }

    public LocalDateTime getFimEm() {
        return fimEm;
    }

    public void setFimEm(LocalDateTime fimEm) {
        this.fimEm = fimEm;
    }

    public int getLimiteDistribuicao() {
        return limiteDistribuicao;
    }

    public void setLimiteDistribuicao(int limiteDistribuicao) {
        this.limiteDistribuicao = limiteDistribuicao;
    }

    public boolean isAtiva() {
        return ativa;
    }

    public void setAtiva(boolean ativa) {
        this.ativa = ativa;
    }
}
