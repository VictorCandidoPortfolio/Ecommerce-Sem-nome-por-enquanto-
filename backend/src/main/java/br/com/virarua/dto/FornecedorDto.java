package br.com.virarua.dto;

import jakarta.validation.constraints.*;

public final class FornecedorDto {
    private FornecedorDto() {}

    public record Supplier(@NotBlank @Size(max=100) String nome,@Email @Size(max=254) String email) {}

    public record SupplierEntry(long id, String nome, String email) {}
}
