package br.com.virarua.dto;

import java.time.LocalDateTime;
import java.util.Map;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.List;

public final class CaixaDto {
    private CaixaDto() {}

    public record Entry(String tipo, String metodo, BigDecimal valor, String motivo, LocalDateTime ocorridoEm) {}

    public record Reconciliation(String metodo, BigDecimal esperado, BigDecimal informado, BigDecimal divergencia,
        String justificativa) {}

    public record Session(boolean aberto, Long id, Long operador, BigDecimal saldoInicial, LocalDateTime abertoEm,
        String nome, Map<String, BigDecimal> esperado, List<Entry> movimentos, List<Reconciliation> conferencia) {}

    public record Open(@NotNull @PositiveOrZero @Digits(integer=10,fraction=2) BigDecimal saldoInicial) {}
    public record Movement(@NotBlank @Pattern(regexp="SUPRIMENTO|SANGRIA") String tipo,
        @NotNull @Positive @Digits(integer=10,fraction=2) BigDecimal valor,@NotBlank @Size(max=255) String motivo) {}
    public record Close(@NotNull @PositiveOrZero @Digits(integer=10,fraction=2) BigDecimal dinheiro,
        @NotNull @PositiveOrZero @Digits(integer=10,fraction=2) BigDecimal pix,
        @NotNull @PositiveOrZero @Digits(integer=10,fraction=2) BigDecimal credito,
        @NotNull @PositiveOrZero @Digits(integer=10,fraction=2) BigDecimal debito,@Size(max=255) String motivo) {}
}
