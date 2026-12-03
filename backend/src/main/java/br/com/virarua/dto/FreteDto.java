package br.com.virarua.dto;

import java.math.BigDecimal;

public final class FreteDto {
    private FreteDto() {}

    public record Freight(long regraId,BigDecimal frete,int prazoDias) {}
}
