package br.com.virarua.dto;

import jakarta.validation.constraints.NotBlank;

public final class MediaDto {
    private MediaDto() {}

    public record Upload(@NotBlank String imagemBase64) {}

    public record Uploaded(String url) {}
}
