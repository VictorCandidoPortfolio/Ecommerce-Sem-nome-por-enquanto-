package br.com.virarua.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.List;
import jakarta.validation.constraints.*;
import br.com.virarua.dto.ReferenciasCatalogoDto.Attribute;

public final class VariacaoDto {
    private VariacaoDto() {}

    public record Variant(long id, String sku, String codigoBarras, BigDecimal precoProprio, BigDecimal preco,
        boolean ativo, Integer fisico, Integer reservado, int disponivel, BigDecimal custo, Integer limiteBaixo,
        @JsonProperty("produto_id") long produtoId, List<Attribute> atributos) {}

    public record VariantInput(@NotBlank @Size(max=60) String sku, @Size(max=60) String codigoBarras,
        @DecimalMin("0.01") @Digits(integer=10,fraction=2) BigDecimal preco, boolean ativo,
        @NotNull @Size(max=20) List<@NotNull @Positive Long> valores, @Min(0) @Max(999999) int limiteBaixo) {}

    public record AttributeValue(String nome, String valor) {}

    public record Quantity(@Positive long variacaoId,@Min(1) @Max(99) int quantidade,
        @PositiveOrZero @Digits(integer=12,fraction=2) BigDecimal precoVisto) {}
}
