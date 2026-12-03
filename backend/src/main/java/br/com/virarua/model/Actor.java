package br.com.virarua.model;

import java.util.List;

public record Actor(long id, String nome, String email, Long clienteId, Long funcionarioId, List<String> permissoes) {}
