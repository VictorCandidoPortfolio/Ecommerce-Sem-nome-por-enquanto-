package br.com.virarua.dto;

import java.math.BigDecimal;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public final class CheckoutDto {
    private CheckoutDto() {}

    public record Address(@NotBlank @Pattern(regexp="[0-9]{5}-?[0-9]{3}") String cep,
        @NotBlank @Size(max=130) String logradouro, @NotBlank @Size(max=25) String numero,
        @Size(max=80) String complemento, @NotBlank @Size(max=80) String bairro,
        @NotBlank @Size(max=80) String cidade, @NotBlank @Pattern(regexp="[A-Z]{2}") String uf,
        @NotBlank @Size(max=100) String destinatario) {}

    public record QuoteInput(@NotNull @Valid Address endereco,@Size(max=30) String cupom) {}

    public record Checkout(@NotNull @Valid Address endereco,@Size(max=30) String cupom,
        @NotBlank @Size(max=16) String cpf, @NotBlank @Pattern(regexp="PIX|CREDITO") String metodo,
        @NotNull @PositiveOrZero @Digits(integer=12,fraction=2) BigDecimal total, @NotNull UUID chave) {}

    public record Quote(BigDecimal subtotal, BigDecimal desconto, BigDecimal frete, BigDecimal total, int prazoDias) {}
}
