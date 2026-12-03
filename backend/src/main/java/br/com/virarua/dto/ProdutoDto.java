package br.com.virarua.dto;

import java.math.BigDecimal;
import java.util.List;
import jakarta.validation.constraints.*;
import br.com.virarua.dto.ReferenciasCatalogoDto.Reference;
import br.com.virarua.dto.VariacaoDto.Variant;

public final class ProdutoDto {
    private static final String IMAGE_LOCATION = "/media/[a-zA-Z0-9._-]+|https://[^\\s]+";

    private ProdutoDto() {}

    public record Product(long id, String nome, String slug, String descricao, BigDecimal precoBase, boolean ativo,
        boolean destaque, Long marcaId, String marca, Long fornecedorId, List<String> imagens,
        List<Reference> categorias, List<Reference> colecoes, List<Variant> variacoes,
        BigDecimal menorPreco, BigDecimal maiorPreco, int disponivel) {}

    public record ProductInput(@NotBlank @Size(max=100) String nome,
        @NotBlank @Pattern(regexp="[a-z0-9]+(?:-[a-z0-9]+)*") @Size(max=110) String slug,
        @NotBlank @Size(max=5000) String descricao, @Positive Long marcaId, @Positive Long fornecedorId,
        @DecimalMin("0.01") @Digits(integer=10,fraction=2) BigDecimal precoBase,
        boolean ativo, boolean destaque, @NotEmpty @Size(max=20) List<@NotNull @Positive Long> categorias,
        @NotNull @Size(max=20) List<@NotNull @Positive Long> colecoes,
        @NotNull @Size(max=12) List<@NotBlank @Pattern(regexp=IMAGE_LOCATION) @Size(max=255) String> imagens) {}
}
