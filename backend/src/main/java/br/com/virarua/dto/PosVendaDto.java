package br.com.virarua.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.validation.constraints.*;

public final class PosVendaDto {
    private PosVendaDto() {}

    public record Acknowledgment(long id, String tipo, String status, String motivo) {}

    public record Case(long id, String tipo, String status, String motivo, String decisao, String numero,
        long pedidoId, String item, LocalDateTime solicitadoEm, Integer quantidade, BigDecimal reembolso) {}

    public record Request(@NotBlank @Pattern(regexp="CANCELAMENTO|DEVOLUCAO") String tipo,
        @NotBlank @Size(max=255) String motivo,@Positive Long itemId,@Min(1) @Max(99) Integer quantidade) {}
    public record Decision(@NotBlank @Pattern(regexp="APROVAR|RECUSAR|CONFERIR") String acao,
        @Size(max=255) String motivo,@Min(0) @Max(99) Integer unidadesVendaveis) {}
}
