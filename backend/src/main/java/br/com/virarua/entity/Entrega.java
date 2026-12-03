package br.com.virarua.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "entrega")
public class Entrega {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pedido_id", nullable = false, unique = true)
    private Pedido pedido;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "regra_frete_id", nullable = false)
    private RegraFrete regraFrete;

    @Column(nullable = false, length = 25)
    private String status;

    @Column(name = "prazo_previsto", nullable = false)
    private LocalDate prazoPrevisto;

    @Column(length = 120)
    private String rastreio;

    @Column(name = "despachado_em")
    private LocalDateTime despachadoEm;

    @Column(name = "entregue_em")
    private LocalDateTime entregueEm;

    public Long getId() {
        return id;
    }

    public Pedido getPedido() {
        return pedido;
    }

    public void setPedido(Pedido pedido) {
        this.pedido = pedido;
    }

    public RegraFrete getRegraFrete() {
        return regraFrete;
    }

    public void setRegraFrete(RegraFrete regraFrete) {
        this.regraFrete = regraFrete;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDate getPrazoPrevisto() {
        return prazoPrevisto;
    }

    public void setPrazoPrevisto(LocalDate prazoPrevisto) {
        this.prazoPrevisto = prazoPrevisto;
    }

    public String getRastreio() {
        return rastreio;
    }

    public void setRastreio(String rastreio) {
        this.rastreio = rastreio;
    }

    public LocalDateTime getDespachadoEm() {
        return despachadoEm;
    }

    public void setDespachadoEm(LocalDateTime despachadoEm) {
        this.despachadoEm = despachadoEm;
    }

    public LocalDateTime getEntregueEm() {
        return entregueEm;
    }

    public void setEntregueEm(LocalDateTime entregueEm) {
        this.entregueEm = entregueEm;
    }
}
