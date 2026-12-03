package br.com.virarua.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import jakarta.validation.constraints.*;

public final class EstoqueDto {
    private EstoqueDto() {}

    public record StockMovement(String tipo, int fisico, int reservado, String motivo,
        LocalDateTime criadoEm, String responsavel) {}

    public record StockInput(@Min(-999999) @Max(999999) int quantidade, @NotBlank @Size(max=255) String motivo,
        @PositiveOrZero @Digits(integer=10,fraction=6) BigDecimal custoEntrada) {}
}
