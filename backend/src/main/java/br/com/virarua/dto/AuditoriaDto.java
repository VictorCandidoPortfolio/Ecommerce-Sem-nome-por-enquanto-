package br.com.virarua.dto;

import java.time.LocalDateTime;

public final class AuditoriaDto {
    private AuditoriaDto() {}

    public record AuditEntry(long id, String acao, String entidade, Long entidadeId, String motivo,
        LocalDateTime ocorridoEm, String nome) {}
}
