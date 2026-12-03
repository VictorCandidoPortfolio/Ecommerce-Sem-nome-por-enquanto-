package br.com.virarua.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

public final class ReferenciasCatalogoDto {
    private ReferenciasCatalogoDto() {}

    public record Reference(long id, String nome, String slug, Long paiId, String imagem,
        @JsonProperty("produto_id") Long produtoId) {}

    public record Attribute(long id, long atributoId, String nome, String valor,
        @JsonProperty("variacao_id") Long variacaoId) {}

    public record References(List<Reference> categorias, List<Reference> marcas, List<Reference> colecoes,
        List<Reference> fornecedores, List<Attribute> atributos) {}
}
