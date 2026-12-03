package br.com.virarua.dto;

public final class CommonDto {
    private CommonDto() {}

    public record Id(long id) {}

    public record Error(String mensagem) {}
}
