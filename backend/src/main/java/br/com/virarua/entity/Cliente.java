package br.com.virarua.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "cliente")
public class Cliente {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false, unique = true)
    private Usuario usuario;

    @Column(name = "cpf_indice", length = 64, columnDefinition = "char(64)", unique = true)
    private String cpfIndice;

    protected Cliente() {}

    public Cliente(Usuario usuario) {
        this.usuario = usuario;
    }

    public Long getId() {
        return id;
    }

    public Usuario getUsuario() {
        return usuario;
    }

    public void setCpfIndice(String cpfIndice) {
        this.cpfIndice = cpfIndice;
    }
}
