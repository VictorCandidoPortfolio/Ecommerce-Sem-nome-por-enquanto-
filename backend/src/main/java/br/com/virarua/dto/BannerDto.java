package br.com.virarua.dto;

import jakarta.validation.constraints.*;

public final class BannerDto {
    private static final String IMAGE_LOCATION = "/media/[a-zA-Z0-9._-]+|https://[^\\s]+";

    private BannerDto() {}

    public record Banner(String titulo, String imagem, boolean ativo) {}

    public record BannerInput(@NotBlank @Size(max=100) String titulo,
        @NotBlank @Pattern(regexp=IMAGE_LOCATION) @Size(max=255) String imagem, boolean ativo) {}
}
