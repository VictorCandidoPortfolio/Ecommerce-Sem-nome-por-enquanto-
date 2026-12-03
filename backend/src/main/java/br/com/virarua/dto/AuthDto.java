package br.com.virarua.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class AuthDto {
    private AuthDto() {}

    public record Login(
        @NotBlank @Email @Size(max = 254) String email,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) @NotBlank @Size(max = 72) String senha
    ) {}

    public record Signup(
        @NotBlank @Size(max = 100) String nome,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(max = 25) String telefone,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) @NotBlank @Size(min = 8, max = 72) String senha
    ) {}

    public record User(long id, String nome, String email, Long clienteId, Long funcionarioId, List<String> permissoes) {}

    public record Session(String token, User usuario) {}
}
