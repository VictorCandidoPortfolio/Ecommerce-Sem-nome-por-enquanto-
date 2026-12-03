package br.com.virarua.service;

import br.com.virarua.model.Actor;
import org.springframework.transaction.annotation.Transactional;
import br.com.virarua.dto.CarrinhoDto.CartChange;
import br.com.virarua.dto.CarrinhoDto.CartItem;
import br.com.virarua.dto.VariacaoDto.Quantity;
import br.com.virarua.entity.Carrinho;
import br.com.virarua.entity.CarrinhoItem;
import br.com.virarua.entity.Estoque;
import br.com.virarua.entity.PedidoItem;
import br.com.virarua.entity.ProdutoImagem;
import br.com.virarua.repository.CarrinhoItemRepository;
import br.com.virarua.repository.CarrinhoRepository;
import br.com.virarua.repository.EstoqueRepository;
import br.com.virarua.repository.PedidoRepository;
import br.com.virarua.repository.ProdutoImagemRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

import static br.com.virarua.exception.ApiException.*;
import static br.com.virarua.service.OrderAmounts.ZERO;
import static br.com.virarua.security.Access.customer;

@Service
public class CarrinhoService {
    private final CarrinhoRepository carts;
    private final CarrinhoItemRepository items;
    private final EstoqueRepository stock;
    private final PedidoRepository orders;
    private final ProdutoImagemRepository images;
    private final EstoqueService estoque;
    private final VariacaoService variacoes;

    CarrinhoService(CarrinhoRepository carts, CarrinhoItemRepository items, EstoqueRepository stock,
                PedidoRepository orders, ProdutoImagemRepository images, EstoqueService estoque, VariacaoService variacoes) {
        this.carts = carts;
        this.items = items;
        this.stock = stock;
        this.orders = orders;
        this.images = images;
        this.estoque = estoque;
        this.variacoes = variacoes;
    }

    @Transactional(readOnly = true)
    public List<CartItem> cart(Actor actor) {
        return lines(find(customer(actor)));
    }

    @Transactional
    public List<CartItem> changeCart(Actor actor, CartChange change, boolean merge) {
        return change(customer(actor), change, merge);
    }

    Carrinho find(long customerId) {
        return carts.findByCliente_Id(customerId).orElseThrow(() -> missing("Registro não encontrado."));
    }

    Carrinho lock(long customerId) {
        return carts.lockByCustomer(customerId).orElseThrow(() -> missing("Registro não encontrado."));
    }

    List<Quantity> confirmedQuantities(Carrinho cart) {
        return items.findByCarrinho_Id(cart.getId()).stream()
            .map(item -> new Quantity(item.getVariacao().getId(), item.getQuantidade(), item.getUltimoPreco())).toList();
    }

    List<CartItem> lines(Carrinho cart) {
        List<CarrinhoItem> cartItems = items.findItems(cart.getId());
        if (cartItems.isEmpty()) return List.of();

        var stockByVariant = stock.findAllById(cartItems.stream().map(item -> item.getVariacao().getId()).toList()).stream()
            .collect(Collectors.toMap(item -> item.getVariacao().getId(), Function.identity()));
        var productIds = cartItems.stream().map(item -> item.getVariacao().getProduto().getId()).distinct().toList();
        var firstImages = new HashMap<Long, String>();
        for (ProdutoImagem image : images.findByProduto_IdInOrderByProduto_IdAscOrdemAsc(productIds)) {
            firstImages.putIfAbsent(image.getProduto().getId(), image.getObjetoKey());
        }

        var result = new ArrayList<CartItem>();
        for (CarrinhoItem item : cartItems) {
            var variation = item.getVariacao();
            Estoque inventory = stockByVariant.get(variation.getId());
            if (inventory == null) continue;
            var product = variation.getProduto();
            int available = variation.estaDisponivelParaVenda() ? inventory.getDisponivel() : 0;
            result.add(new CartItem(variation.getId(), variation.getSku(), product.getNome(), product.getSlug(),
                item.getQuantidade(), item.getUltimoPreco(), variation.precoEfetivo(), available,
                firstImages.get(product.getId()), variacoes.values(variation.getId())));
        }
        return result;
    }

    List<CartItem> change(long customerId, CartChange change, boolean merge) {
        Carrinho cart = lock(customerId);
        var requested = new TreeMap<Long, Quantity>();
        for (Quantity item : change.itens()) {
            if (requested.putIfAbsent(item.variacaoId(), item) != null) {
                throw bad("Envie cada variação apenas uma vez.");
            }
        }
        if (orders.existsByCliente_IdAndStatus(customerId, "AGUARDANDO_PAGAMENTO") && !(merge && requested.isEmpty())) {
            throw conflict("Resolva o pagamento pendente antes de alterar a sacola.");
        }

        List<CarrinhoItem> currentItems = items.findItems(cart.getId());
        var existing = currentItems.stream().collect(Collectors.toMap(item -> item.getVariacao().getId(), Function.identity()));
        if (!merge) {
            for (CarrinhoItem item : currentItems) {
                if (!requested.containsKey(item.getVariacao().getId())) items.delete(item);
            }
        }
        for (Quantity input : requested.values()) {
            applyQuantity(cart, existing.get(input.variacaoId()), input, change.confirmarPrecos(), merge);
        }
        cart.setAtualizadoEm(LocalDateTime.now(ZoneOffset.UTC));
        return lines(cart);
    }

    private void applyQuantity(Carrinho cart, CarrinhoItem previous, Quantity input, boolean confirmPrice, boolean merge) {
        Estoque inventory = estoque.findByVariant(input.variacaoId());
        var variation = inventory.getVariacao();
        int quantity = input.quantidade();
        if (merge) {
            int previousQuantity = previous == null ? 0 : previous.getQuantidade();
            int available = variation.estaDisponivelParaVenda() ? inventory.getDisponivel() : 0;
            quantity = Math.min(Math.min(available, 99), quantity + previousQuantity);
            if (quantity <= previousQuantity) return;
        }
        BigDecimal price = !confirmPrice && previous != null ? previous.getUltimoPreco() : variation.precoEfetivo();
        if (merge && previous == null && input.precoVisto() != null) price = input.precoVisto();

        CarrinhoItem item = previous == null ? new CarrinhoItem() : previous;
        item.setCarrinho(cart);
        item.setVariacao(variation);
        item.setQuantidade(quantity);
        item.setUltimoPreco(price == null ? ZERO : price);
        if (previous == null) items.save(item);
    }

    void removePurchasedItems(Carrinho cart, List<PedidoItem> purchasedItems) {
        for (PedidoItem purchased : purchasedItems) {
            items.findById(new CarrinhoItem.Chave(cart.getId(), purchased.getVariacao().getId())).ifPresent(item -> {
                int remaining = item.getQuantidade() - purchased.getQuantidade();
                if (remaining <= 0) {
                    items.delete(item);
                } else {
                    item.setQuantidade(remaining);
                }
            });
        }
    }
}
