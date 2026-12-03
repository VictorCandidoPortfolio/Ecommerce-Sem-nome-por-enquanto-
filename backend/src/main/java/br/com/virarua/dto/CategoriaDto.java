package br.com.virarua.dto;

import jakarta.validation.constraints.*;

public final class CategoriaDto {
    private static final String IMAGE_LOCATION = "/media/[a-zA-Z0-9._-]+|https://[^\\s]+";

    private CategoriaDto() {}

    public record CategoryInput(@NotBlank @Size(max=100) String nome,
        @NotBlank @Size(max=100) @Pattern(regexp="[a-z0-9]+(?:-[a-z0-9]+)*") String slug, @Positive Long paiId,
        @Pattern(regexp=IMAGE_LOCATION) @Size(max=255) String imagem, boolean removerImagem) {}

    public record CategoryEntry(long id, String nome, String slug, Long paiId, boolean ativo, String imagem) {}
}
