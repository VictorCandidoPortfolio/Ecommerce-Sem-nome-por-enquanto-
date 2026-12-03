package br.com.virarua.service;

import br.com.virarua.dto.PedidoDto.Order;
import br.com.virarua.dto.CheckoutDto.Quote;
import br.com.virarua.dto.VendaDto.*;
import br.com.virarua.entity.*;
import br.com.virarua.model.Actor;
import br.com.virarua.repository.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;

import static br.com.virarua.exception.ApiException.*;
import static br.com.virarua.security.Access.require;
import static br.com.virarua.service.OrderAmounts.ZERO;

@Service
public class VendaService {
    private final CaixaService register;
    private final PagamentoRepository payments;
    private final AuditoriaRepository auditEntries;
    private final PedidoService orders;
    private final OrderLifecycleService lifecycle;
    private final OrderItemsService orderItems;
    private final OrderQueryService orderQuery;
    private final EstoqueService estoque;
    private final AuditoriaService audit;
    private final ObjectMapper json;

    VendaService(CaixaService register,
        PagamentoRepository payments,
        AuditoriaRepository auditEntries,
        PedidoService orders,
        OrderLifecycleService lifecycle,
        OrderItemsService orderItems,
        OrderQueryService orderQuery,
        EstoqueService estoque,
        AuditoriaService audit,
        ObjectMapper json) {
        this.register = register;
        this.payments = payments;
        this.auditEntries = auditEntries;
        this.orders = orders;
        this.lifecycle = lifecycle;
        this.orderItems = orderItems;
        this.orderQuery = orderQuery;
        this.estoque = estoque;
        this.audit = audit;
        this.json = json;
    }

    @Transactional
    public Order sell(Actor actor, Sale input) {
        register.lockRegister();
        var existing = orders.existing(input.chave());
        if (existing.isPresent()) return existingReceipt(actor, existing.get());

        SessaoCaixa session = register.lockOwnedSession(actor);
        var lines = orderItems.lockLines(input.itens());
        BigDecimal subtotal = orderItems.subtotal(lines);
        if (input.desconto().signum() != 0) require(actor, "GESTAO");
        if (input.desconto().compareTo(subtotal) >= 0) throw bad("O desconto deve ser inferior ao subtotal.");

        BigDecimal total = subtotal.subtract(input.desconto());
        var tendered = paymentsByMethod(input.pagamentos());
        BigDecimal change = calculateChange(tendered, total);

        Pedido order = orders.createOrder(null, actor.funcionarioId(), session.getId(), input.chave(),
            "PDV", "IMEDIATA", "CONCLUIDO", new Quote(subtotal, input.desconto(), ZERO, total, 0), null, null, null);
        lifecycle.history(order, null, "AGUARDANDO_PAGAMENTO", actor.id(), "PDV", null);
        lifecycle.history(order, "AGUARDANDO_PAGAMENTO", "CONCLUIDO", actor.id(), "PDV", null);
        orderItems.saveLines(order, lines, true);
        for (var line : lines) {
            estoque.move(line.stock(), order.getId(), actor.id(), "SAIDA", -line.quantity(), 0, null);
        }
        recordSalePayments(order, session, tendered, change);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        order.setPagoEm(now);
        order.setConcluidoEm(now);
        audit.record(actor.id(), "VENDER", "pedido", order.getId(), null, Map.of("total", total, "troco", change), null);
        return orderQuery.details(order, false, change);
    }

    private Order existingReceipt(Actor actor, Pedido order) {
        if (!"PDV".equals(order.getCanal()) || order.getFuncionario() == null
                || !Objects.equals(order.getFuncionario().getId(), actor.funcionarioId())) {
            throw conflict("Chave de venda em uso.");
        }
        Auditoria entry = auditEntries.findFirstByEntidadeAndEntidadeIdAndAcao("pedido", order.getId(), "VENDER")
            .orElseThrow(() -> missing("Registro não encontrado."));
        try {
            BigDecimal change = json.readTree(entry.getPosterior()).get("troco").decimalValue();
            return orderQuery.details(order, false, change.setScale(2));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Não foi possível ler o troco da venda.", exception);
        }
    }

    private Map<String, BigDecimal> paymentsByMethod(List<Pay> inputs) {
        var amounts = new LinkedHashMap<String, BigDecimal>();
        for (Pay payment : inputs) {
            if (amounts.putIfAbsent(payment.metodo(), payment.valor()) != null) {
                throw bad("Repita cada meio de pagamento apenas uma vez.");
            }
        }
        return amounts;
    }

    private BigDecimal calculateChange(Map<String, BigDecimal> tendered, BigDecimal total) {
        BigDecimal change = tendered.values().stream().reduce(ZERO, BigDecimal::add).subtract(total);
        if (change.signum() < 0 || change.compareTo(tendered.getOrDefault("DINHEIRO", ZERO)) > 0) {
            throw bad("Os pagamentos devem cobrir a venda e só dinheiro pode gerar troco.");
        }
        return change;
    }

    private void recordSalePayments(Pedido order, SessaoCaixa session, Map<String, BigDecimal> amounts, BigDecimal change) {
        for (var amount : amounts.entrySet()) {
            String method = amount.getKey();
            BigDecimal received = "DINHEIRO".equals(method) ? amount.getValue().subtract(change) : amount.getValue();
            if (received.signum() == 0) continue;

            Pagamento payment = new Pagamento();
            payment.setPedido(order);
            payment.setProvedor("MANUAL");
            payment.setMetodo(method);
            payment.setStatus("APROVADO");
            payment.setValor(received);
            payment.setChaveIdempotencia(UUID.randomUUID().toString());
            payment.setAprovadoEm(LocalDateTime.now(ZoneOffset.UTC));
            payments.save(payment);
            register.recordMovement(session, payment, "VENDA", method, received, null);
        }
    }
}
