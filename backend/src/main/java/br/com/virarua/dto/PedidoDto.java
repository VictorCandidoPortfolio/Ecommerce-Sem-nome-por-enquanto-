package br.com.virarua.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.List;

public final class PedidoDto {
    private PedidoDto() {}

    public record OrderItem(long id, long variacaoId, String sku, String nome, int quantidade, BigDecimal preco,
        BigDecimal total) {}

    public record StatusChange(String status, String origem, String motivo, LocalDateTime ocorridoEm) {}

    public record Payment(String metodo, String provedor, String status, BigDecimal valor) {}

    public record Delivery(String status, String rastreio, LocalDate prazoPrevisto) {}

    public record Summary(long id, String numero, String canal, String status, BigDecimal total,
        LocalDateTime criadoEm, String cliente) {}

    public record Order(long id, String numero, String canal, String status, BigDecimal subtotal, BigDecimal desconto,
        BigDecimal frete, BigDecimal total, LocalDateTime criadoEm, LocalDateTime expiraEm, List<OrderItem> itens,
        List<StatusChange> historico, List<Payment> pagamentos, Delivery entrega, String endereco,
        String cliente, BigDecimal troco) {}

    public record Resolution(@NotBlank @Pattern(regexp="APROVAR|RECUSAR|CANCELAR") String resultado) {}
    public record Transition(@NotBlank @Pattern(regexp="ACEITO|EM_PREPARO|A_CAMINHO|ENTREGUE") String status,
        @Size(max=120) String rastreio) {}

}
