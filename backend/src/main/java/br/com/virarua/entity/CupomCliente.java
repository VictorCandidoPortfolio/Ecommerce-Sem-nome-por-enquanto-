package br.com.virarua.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "cupom_cliente")
public class CupomCliente {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "campanha_id", nullable = false)
    private CampanhaCupom campanha;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id", nullable = false)
    private Cliente cliente;

    @Column(nullable = false, length = 20)
    private String status;

    public Long getId() {
        return id;
    }

    public CampanhaCupom getCampanha() {
        return campanha;
    }

    public void setCampanha(CampanhaCupom campanha) {
        this.campanha = campanha;
    }

    public Cliente getCliente() {
        return cliente;
    }

    public void setCliente(Cliente cliente) {
        this.cliente = cliente;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
