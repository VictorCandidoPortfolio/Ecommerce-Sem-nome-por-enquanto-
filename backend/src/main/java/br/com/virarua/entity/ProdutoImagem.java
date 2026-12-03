package br.com.virarua.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "produto_imagem")
public class ProdutoImagem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "produto_id", nullable = false)
    private Produto produto;

    @Column(name = "objeto_key", nullable = false, length = 255)
    private String objetoKey;

    @Column(nullable = false)
    private int ordem;

    public Long getId() {
        return id;
    }

    public Produto getProduto() {
        return produto;
    }

    public void setProduto(Produto produto) {
        this.produto = produto;
    }

    public String getObjetoKey() {
        return objetoKey;
    }

    public void setObjetoKey(String objetoKey) {
        this.objetoKey = objetoKey;
    }

    public int getOrdem() {
        return ordem;
    }

    public void setOrdem(int ordem) {
        this.ordem = ordem;
    }
}
