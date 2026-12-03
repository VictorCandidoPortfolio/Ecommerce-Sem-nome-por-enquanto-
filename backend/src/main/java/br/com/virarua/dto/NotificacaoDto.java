package br.com.virarua.dto;

import java.time.LocalDateTime;

public record NotificacaoDto(long id, Long pedidoId, String titulo, String mensagem, LocalDateTime lidaEm,
    LocalDateTime criadoEm) {}
