package br.com.virarua.service;

import br.com.virarua.dto.EstoqueDto.*;
import br.com.virarua.dto.ProdutoDto.Product;
import br.com.virarua.entity.*;
import br.com.virarua.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import br.com.virarua.model.Actor;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import com.fasterxml.jackson.annotation.JsonProperty;
import static br.com.virarua.exception.ApiException.*;

@Service
@Transactional(readOnly = true)
public class EstoqueService {
    private final EstoqueRepository estoques;
    private final MovimentoEstoqueRepository movimentos;
    private final PedidoRepository pedidos;
    private final UsuarioRepository usuarios;
    private final AuditoriaService audit;
    private final ProdutoService produtos;

    EstoqueService(EstoqueRepository estoques,
        MovimentoEstoqueRepository movimentos,
        PedidoRepository pedidos,
        UsuarioRepository usuarios,
        AuditoriaService audit, ProdutoService produtos) {
        this.estoques = estoques;
        this.movimentos = movimentos;
        this.pedidos = pedidos;
        this.usuarios = usuarios;
        this.audit = audit;
        this.produtos = produtos;
    }

    public List<Product> listProducts() {
        return produtos.products(true);
    }

    Estoque findByVariant(long id) {
        return estoques.findById(id).orElseThrow(() -> missing("Registro não encontrado."));
    }

    public List<StockMovement> stockLog(long variant) {
        return movimentos.findRecentByVariant(variant).stream().map(movement -> new StockMovement(movement.getTipo(),
            movement.getDeltaFisico(), movement.getDeltaReservado(), movement.getMotivo(), movement.getCriadoEm(),
            movement.getUsuario() == null ? null : movement.getUsuario().getNome())).toList();
    }

    @Transactional
    public void adjust(Actor actor, long id, StockInput input) {
        Estoque stock = lockStock(id);
        StockSnapshot before = stockSnapshot(stock);
        int delta = input.quantidade();
        int result = stock.getFisico() + delta;
        if (delta == 0 || result < stock.getReservado() || result > 999999) {
            throw bad("O ajuste deve manter o saldo físico entre o reservado e 999.999.");
        }
        if (delta > 0) {
            stock.setCustoMedio(weightedCost(stock, delta, input.custoEntrada()));
        }
        move(stock, null, actor.id(), delta > 0 ? "ENTRADA" : "AJUSTE", delta, 0, input.motivo());
        audit.record(actor.id(), "AJUSTAR", "estoque", id, before, stockSnapshot(stock), input.motivo());
    }

    BigDecimal weightedCost(Estoque stock, int incomingQuantity, BigDecimal incomingCost) {
        int physical = stock.getFisico();
        if (physical == 0) return incomingCost;
        BigDecimal currentCost = stock.getCustoMedio();
        if (currentCost == null || incomingCost == null) return null;
        return currentCost.multiply(BigDecimal.valueOf(physical))
            .add(incomingCost.multiply(BigDecimal.valueOf(incomingQuantity)))
            .divide(BigDecimal.valueOf(physical + incomingQuantity), 6, RoundingMode.HALF_UP);
    }

    private StockSnapshot stockSnapshot(Estoque stock) {
        return new StockSnapshot(stock.getFisico(), stock.getReservado(), stock.getCustoMedio());
    }

    Estoque lockStock(long variantId) {
        return estoques.lockByVariant(variantId).orElseThrow(() -> missing("Registro não encontrado."));
    }

    void move(long variantId, Long order, Long user, String type, int physical, int reserved, String reason) {
        move(lockStock(variantId), order, user, type, physical, reserved, reason);
    }

    void move(Estoque stock, Long order, Long user, String type, int physical, int reserved, String reason) {
        stock.movimentar(physical, reserved);
        MovimentoEstoque movement = new MovimentoEstoque();
        movement.setVariacao(stock.getVariacao());
        movement.setPedido(order == null ? null : pedidos.getReferenceById(order));
        movement.setUsuario(user == null ? null : usuarios.getReferenceById(user));
        movement.setTipo(type);
        movement.setDeltaFisico(physical);
        movement.setDeltaReservado(reserved);
        movement.setMotivo(reason);
        movimentos.save(movement);
    }

    private record StockSnapshot(int fisico, int reservado, @JsonProperty("custo_medio") BigDecimal custoMedio) {}
}
