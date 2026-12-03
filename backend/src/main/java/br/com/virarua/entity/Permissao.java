package br.com.virarua.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "permissao")
public class Permissao {
    @Id
    @Column(length = 40)
    private String codigo;

    protected Permissao() {}
}
