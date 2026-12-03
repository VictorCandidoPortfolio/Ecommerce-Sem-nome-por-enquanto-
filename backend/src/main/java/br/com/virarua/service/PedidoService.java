package br.com.virarua.service;

import br.com.virarua.dto.PedidoDto.*;
import br.com.virarua.dto.CheckoutDto.Address;
import br.com.virarua.dto.CheckoutDto.Quote;
import br.com.virarua.entity.*;
import br.com.virarua.model.Actor;
import br.com.virarua.repository.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

import static br.com.virarua.exception.ApiException.*;
import static br.com.virarua.security.Access.customer;

@Service
@Transactional(readOnly = true)
public class PedidoService {
    private static final String PENDING_PAYMENT = "AGUARDANDO_PAGAMENTO";

    private final PedidoRepository orders;
    private final ClienteRepository customers;
    private final FuncionarioRepository employees;
    private final SessaoCaixaRepository registerSessions;
    private final CarrinhoService carts;
    private final OrderQueryService query;
    private final OrderLifecycleService lifecycle;
    private final ObjectMapper json;

    PedidoService(PedidoRepository orders,
        ClienteRepository customers,
        FuncionarioRepository employees,
        SessaoCaixaRepository registerSessions,
        CarrinhoService carts,
        OrderQueryService query,
        OrderLifecycleService lifecycle,
        ObjectMapper json) {
        this.orders = orders;
        this.customers = customers;
        this.employees = employees;
        this.registerSessions = registerSessions;
        this.carts = carts;
        this.query = query;
        this.lifecycle = lifecycle;
        this.json = json;
    }

    Optional<Pedido> existing(UUID key) {
        return orders.findByChaveIdempotencia(key.toString());
    }

    Pedido createOrder(Long customerId, Long employeeId, Long sessionId, UUID key, String channel, String mode,
                       String state, Quote quote, Map<String, String> buyer, Address address, LocalDateTime expiry) {
        Pedido order = new Pedido();
        order.setNumero("VR-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT));
        if (customerId != null) order.setCliente(customers.getReferenceById(customerId));
        if (employeeId != null) order.setFuncionario(employees.getReferenceById(employeeId));
        if (sessionId != null) order.setSessaoCaixa(registerSessions.getReferenceById(sessionId));
        order.setChaveIdempotencia(key.toString());
        order.setCanal(channel);
        order.setModalidade(mode);
        order.setStatus(state);
        order.setSubtotal(quote.subtotal());
        order.setDescontoTotal(quote.desconto());
        order.setFrete(quote.frete());
        order.setTotal(quote.total());
        if (buyer != null) order.setClienteSnapshot(json.valueToTree(buyer).toString());
        if (address != null) order.setEnderecoSnapshot(json.valueToTree(address).toString());
        order.setReservaExpiraEm(expiry);
        return orders.save(order);
    }

    boolean ownsOnlineOrder(Pedido order, long customerId) {
        return "ONLINE".equals(order.getCanal()) && order.getCliente() != null && order.getCliente().getId() == customerId;
    }

    public List<Order> forCustomer(Actor actor) {
        return query.forCustomer(customer(actor));
    }

    public List<Summary> forManagement() {
        return query.forManagement();
    }

    public Order managementOrder(long id) {
        return query.managementOrder(id);
    }

    @Transactional
    public Order resolve(Actor actor, long id, Resolution input) {
        long customerId = customer(actor);
        Carrinho cart = carts.lock(customerId);
        Pedido order = lifecycle.lockOrder(id);
        if (!ownsOnlineOrder(order, customerId)) throw missing("Pedido não encontrado.");
        if (PENDING_PAYMENT.equals(order.getStatus())) {
            lifecycle.resolvePayment(order, cart, actor.id(), input.resultado());
        }
        return query.details(order, false, null);
    }

    @Transactional
    public void expire(long id) {
        Pedido order = lifecycle.lockOrder(id);
        if (PENDING_PAYMENT.equals(order.getStatus()) && lifecycle.hasExpired(order)) {
            lifecycle.cancel(order, null, "EXPIRADO", "Reserva expirou");
        }
    }

    @Transactional
    public Order transition(Actor actor, long id, Transition input) {
        Pedido order = lifecycle.lockOrder(id);
        lifecycle.transition(order, actor.id(), input);
        return query.details(order, true, null);
    }
}
