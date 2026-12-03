package br.com.virarua.service;

import br.com.virarua.dto.VariacaoDto.Quantity;
import br.com.virarua.entity.Estoque;
import br.com.virarua.entity.Pedido;
import br.com.virarua.entity.PedidoItem;
import br.com.virarua.entity.Variacao;
import br.com.virarua.repository.PedidoItemRepository;
import br.com.virarua.repository.VariacaoRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.TreeSet;

import static br.com.virarua.exception.ApiException.*;
import static br.com.virarua.service.OrderAmounts.ZERO;

@Service
class OrderItemsService {
    record Line(Estoque stock, int quantity, BigDecimal price) {
        BigDecimal total() {
            return price.multiply(BigDecimal.valueOf(quantity));
        }
    }

    private final VariacaoRepository variants;
    private final PedidoItemRepository items;
    private final ProdutoService produtos;
    private final EstoqueService estoque;
    private final VariacaoService variacoes;
    private final ObjectMapper json;

    OrderItemsService(VariacaoRepository variants, PedidoItemRepository items, ProdutoService produtos, EstoqueService estoque, VariacaoService variacoes, ObjectMapper json) {
        this.variants = variants;
        this.items = items;
        this.produtos = produtos;
        this.estoque = estoque;
        this.variacoes = variacoes;
        this.json = json;
    }

    List<Line> lockLines(List<Quantity> requested) {
        if (requested.isEmpty()) throw bad("Adicione pelo menos um produto.");

        var quantities = new TreeMap<Long, Integer>();
        for (Quantity item : requested) {
            if (quantities.putIfAbsent(item.variacaoId(), item.quantidade()) != null) {
                throw bad("Envie cada variação apenas uma vez.");
            }
        }

        // Lock products before inventory, in ascending order, to serialize prices and stock.
        var productIds = new TreeSet<Long>();
        for (long variantId : quantities.keySet()) {
            productIds.add(variants.findProductId(variantId).orElseThrow(() -> missing("Registro não encontrado.")));
        }
        for (long productId : productIds) produtos.lockProduct(productId);

        var lines = new ArrayList<Line>();
        for (var entry : quantities.entrySet()) {
            Estoque stock = estoque.lockStock(entry.getKey());
            Variacao variant = variants.lockById(entry.getKey()).orElseThrow(() -> missing("Registro não encontrado."));
            BigDecimal price = variant.precoEfetivo();
            int quantity = entry.getValue();
            if (!variant.estaDisponivelParaVenda() || price == null || quantity > stock.getDisponivel()) {
                throw conflict("Estoque insuficiente para " + variant.getProduto().getNome() + " (" + variant.getSku() + ").");
            }
            lines.add(new Line(stock, quantity, price));
        }
        return lines;
    }

    BigDecimal subtotal(List<Line> lines) {
        return lines.stream().map(Line::total).reduce(ZERO, BigDecimal::add);
    }

    List<PedidoItem> saveLines(Pedido order, List<Line> lines, boolean captureCost) {
        var savedItems = new ArrayList<PedidoItem>();
        BigDecimal cumulative = ZERO;
        BigDecimal allocated = ZERO;
        for (Line line : lines) {
            cumulative = cumulative.add(line.total());
            BigDecimal target = order.getSubtotal().signum() == 0 ? ZERO
                : cumulative.multiply(order.getDescontoTotal()).divide(order.getSubtotal(), 2, RoundingMode.HALF_UP);
            BigDecimal share = target.subtract(allocated);
            allocated = target;

            Variacao variant = line.stock().getVariacao();
            PedidoItem item = new PedidoItem();
            item.setPedido(order);
            item.setVariacao(variant);
            item.setSkuSnapshot(variant.getSku());
            item.setNomeSnapshot(variant.getProduto().getNome());
            item.setAtributosSnapshot(json.valueToTree(variacoes.values(variant.getId())).toString());
            item.setQuantidade(line.quantity());
            item.setPrecoUnitario(line.price());
            item.setDescontoRateado(share);
            item.setTotal(line.total().subtract(share));
            if (captureCost) item.setCustoUnitarioSnapshot(line.stock().getCustoMedio());
            savedItems.add(items.save(item));
        }
        return savedItems;
    }
}
