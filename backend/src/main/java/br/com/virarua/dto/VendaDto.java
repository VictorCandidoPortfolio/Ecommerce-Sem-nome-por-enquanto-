package br.com.virarua.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import br.com.virarua.dto.VariacaoDto.Quantity;

public final class VendaDto {
    private VendaDto() {}

    public record Pay(@NotBlank @Pattern(regexp="DINHEIRO|PIX|CREDITO|DEBITO") String metodo,
        @NotNull @Positive @Digits(integer=12,fraction=2) BigDecimal valor) {}

    public record Sale(@NotEmpty @Size(max=50) List<@NotNull @Valid Quantity> itens,
        @NotEmpty @Size(max=4) List<@NotNull @Valid Pay> pagamentos,
        @NotNull @PositiveOrZero @Digits(integer=12,fraction=2) BigDecimal desconto,
        @NotNull UUID chave) {}
}
