package br.com.virarua.entity;

import jakarta.persistence.*;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "cargo")
public class Cargo {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 80, unique = true)
    private String nome;

    @ManyToMany
    @JoinTable(name = "cargo_permissao",
        joinColumns = @JoinColumn(name = "cargo_id"),
        inverseJoinColumns = @JoinColumn(name = "permissao_codigo"))
    private Set<Permissao> permissoes = new HashSet<>();

    protected Cargo() {}
}
