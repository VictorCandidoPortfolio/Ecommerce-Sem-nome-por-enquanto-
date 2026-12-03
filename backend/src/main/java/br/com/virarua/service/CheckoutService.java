package br.com.virarua.service;

import br.com.virarua.dto.CarrinhoDto.CartItem;
import br.com.virarua.dto.CheckoutDto.*;
import br.com.virarua.dto.PedidoDto.Order;
import br.com.virarua.dto.VariacaoDto.Quantity;
import br.com.virarua.entity.*;
import br.com.virarua.model.Actor;
import br.com.virarua.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.*;

import static br.com.virarua.exception.ApiException.*;
import static br.com.virarua.security.Access.customer;
import static br.com.virarua.service.OrderAmounts.ZERO;

@Service
@Transactional(readOnly = true)
public class CheckoutService {
    private static final ZoneId BRASIL = ZoneId.of("America/Sao_Paulo");
    private static final String PENDING_PAYMENT = "AGUARDANDO_PAGAMENTO";

    private final PedidoRepository orders;
    private final ClienteRepository customers;
    private final EnderecoRepository addresses;
    private final PagamentoRepository payments;
    private final EntregaRepository deliveries;
    private final RegraFreteRepository freightRules;
    private final ReservaEstoqueRepository reservations;
    private final CarrinhoService carts;
    private final OrderPricingService pricing;
    private final OrderItemsService orderItems;
    private final OrderQueryService query;
    private final OrderLifecycleService lifecycle;
    private final EstoqueService estoque;
    private final AuditoriaService audit;
    private final CpfService cpf;
    private final long reserveMinutes;
    private final PedidoService orderService;

    CheckoutService(PedidoRepository orders,
        ClienteRepository customers,
        EnderecoRepository addresses,
        PagamentoRepository payments,
        EntregaRepository deliveries,
        RegraFreteRepository freightRules,
        ReservaEstoqueRepository reservations,
        CarrinhoService carts,
        OrderPricingService pricing,
        OrderItemsService orderItems,
        OrderQueryService query,
        OrderLifecycleService lifecycle,
        EstoqueService estoque,
        AuditoriaService audit,
        CpfService cpf,
        @Value("${demo.reserva-minutos}") long reserveMinutes,
        PedidoService orderService) {
        this.orders = orders;
        this.customers = customers;
        this.addresses = addresses;
        this.payments = payments;
        this.deliveries = deliveries;
        this.freightRules = freightRules;
        this.reservations = reservations;
        this.carts = carts;
        this.pricing = pricing;
        this.orderItems = orderItems;
        this.query = query;
        this.lifecycle = lifecycle;
        this.estoque = estoque;
        this.audit = audit;
        this.cpf = cpf;
        this.reserveMinutes = reserveMinutes;
        this.orderService = orderService;
    }

    public Quote quote(Actor actor, QuoteInput input) {
        long customerId = customer(actor);
        List<CartItem> items = carts.lines(carts.find(customerId));
        return pricing.calculate(customerId, cartSubtotal(items), input.endereco(), input.cupom(), false).quote();
    }

    private BigDecimal cartSubtotal(List<CartItem> items) {
        if (items.isEmpty()) throw bad("Sua sacola está vazia.");
        BigDecimal subtotal = ZERO;
        for (CartItem item : items) {
            if (item.quantidade() > item.disponivel() || item.preco() == null) {
                throw conflict("Revise a quantidade de " + item.nome() + ".");
            }
            if (item.preco().compareTo(item.ultimoPreco()) != 0) {
                throw conflict("Confirme o preço atualizado na sacola.");
            }
            subtotal = subtotal.add(item.preco().multiply(BigDecimal.valueOf(item.quantidade())));
        }
        return subtotal;
    }

    @Transactional
    public Order checkout(Actor actor, Checkout input) {
        long customerId = customer(actor);
        Carrinho cart = carts.lock(customerId);
        Optional<Pedido> existing = orderService.existing(input.chave());
        if (existing.isPresent()) {
            Pedido order = existing.get();
            if (!orderService.ownsOnlineOrder(order, customerId)) throw conflict("Chave de compra em uso.");
            return query.details(order, false, null);
        }
        if (orders.existsByCliente_IdAndStatus(customerId, PENDING_PAYMENT)) {
            throw conflict("Você já tem um pagamento pendente. Abra Meus pedidos para continuar.");
        }

        var lines = lockCheckoutLines(cart);
        var calculated = pricing.calculate(customerId, orderItems.subtotal(lines), input.endereco(), input.cupom(), true);
        Quote quote = calculated.quote();
        if (quote.total().compareTo(input.total()) != 0) throw conflict("Os valores mudaram. Calcule o total novamente.");

        Cliente customer = customers.findById(customerId).orElseThrow(() -> missing("Registro não encontrado."));
        customer.setCpfIndice(cpf.index(input.cpf()));
        saveAddress(customer, input.endereco());

        LocalDateTime expiry = LocalDateTime.now(ZoneOffset.UTC).plusMinutes(reserveMinutes);
        Pedido order = orderService.createOrder(customerId, null, null, input.chave(), "ONLINE", "ENTREGA", PENDING_PAYMENT, quote,
            Map.of("nome", actor.nome(), "email", actor.email()), input.endereco(), expiry);
        lifecycle.history(order, null, PENDING_PAYMENT, actor.id(), "CLIENTE", null);
        Pagamento payment = createPendingPayment(order, input.metodo(), expiry);
        createDelivery(order, calculated.freight().regraId(), quote.prazoDias());
        reserveItems(order, orderItems.saveLines(order, lines, false), actor.id(), expiry);
        pricing.reserve(order, calculated.coupon());
        audit.record(actor.id(), "CRIAR", "pedido", order.getId(), null,
            Map.of("total", quote.total(), "pagamentoId", payment.getId()), null);
        return query.details(order, false, null);
    }

    private List<OrderItemsService.Line> lockCheckoutLines(Carrinho cart) {
        List<Quantity> items = carts.confirmedQuantities(cart);
        if (items.isEmpty()) throw bad("Sua sacola está vazia.");
        var prices = new HashMap<Long, BigDecimal>();
        for (Quantity item : items) prices.put(item.variacaoId(), item.precoVisto());

        var lines = orderItems.lockLines(items);
        for (var line : lines) {
            var previousPrice = prices.get(line.stock().getVariacao().getId());
            if (previousPrice == null || line.price().compareTo(previousPrice) != 0) {
                throw conflict("Um preço mudou. Volte à sacola e confirme o novo valor.");
            }
        }
        return lines;
    }

    private void saveAddress(Cliente customer, Address address) {
        String cep = address.cep().replace("-", "");
        var matching = addresses.findMatchingId(customer.getId(), cep, address.logradouro(), address.numero(),
            address.complemento(), address.bairro(), address.cidade(), address.uf(), address.destinatario());
        if (matching.isPresent()) return;

        Endereco entry = new Endereco();
        entry.setCliente(customer);
        entry.setCep(cep);
        entry.setLogradouro(address.logradouro());
        entry.setNumero(address.numero());
        entry.setComplemento(address.complemento());
        entry.setBairro(address.bairro());
        entry.setCidade(address.cidade());
        entry.setUf(address.uf());
        entry.setDestinatario(address.destinatario());
        addresses.save(entry);
    }

    private Pagamento createPendingPayment(Pedido order, String method, LocalDateTime expiry) {
        Pagamento payment = new Pagamento();
        payment.setPedido(order);
        payment.setProvedor("DEMO");
        payment.setMetodo(method);
        payment.setStatus("PENDENTE");
        payment.setValor(order.getTotal());
        payment.setChaveIdempotencia(UUID.randomUUID().toString());
        payment.setExpiraEm(expiry);
        return payments.save(payment);
    }

    private void createDelivery(Pedido order, long freightRuleId, int days) {
        Entrega delivery = new Entrega();
        delivery.setPedido(order);
        delivery.setRegraFrete(freightRules.getReferenceById(freightRuleId));
        delivery.setStatus("PENDENTE");
        delivery.setPrazoPrevisto(LocalDate.now(BRASIL).plusDays(days));
        deliveries.save(delivery);
    }

    private void reserveItems(Pedido order, List<PedidoItem> items, long actorId, LocalDateTime expiry) {
        for (PedidoItem item : items) {
            ReservaEstoque reservation = new ReservaEstoque();
            reservation.setPedidoItem(item);
            reservation.setQuantidade(item.getQuantidade());
            reservation.setStatus("ATIVA");
            reservation.setExpiraEm(expiry);
            reservations.save(reservation);
            estoque.move(item.getVariacao().getId(), order.getId(), actorId, "RESERVA", 0, item.getQuantidade(), null);
        }
    }
}
