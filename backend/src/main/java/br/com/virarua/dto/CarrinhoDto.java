package br.com.virarua.dto;

import java.math.BigDecimal;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import br.com.virarua.dto.VariacaoDto.AttributeValue;
import br.com.virarua.dto.VariacaoDto.Quantity;

public final class CarrinhoDto {
    private CarrinhoDto() {}

    public record CartItem(long variacaoId, String sku, String nome, String slug, int quantidade,
        BigDecimal ultimoPreco, BigDecimal preco, int disponivel, String imagem, List<AttributeValue> atributos) {}

    public record CartChange(@NotNull @Size(max=50) List<@NotNull @Valid Quantity> itens,boolean confirmarPrecos) {}
}
