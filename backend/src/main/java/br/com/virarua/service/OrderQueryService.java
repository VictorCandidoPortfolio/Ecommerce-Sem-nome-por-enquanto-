package br.com.virarua.service;

import br.com.virarua.dto.PedidoDto.*;
import br.com.virarua.entity.Pedido;
import br.com.virarua.repository.EntregaRepository;
import br.com.virarua.repository.PagamentoRepository;
import br.com.virarua.repository.PedidoItemRepository;
import br.com.virarua.repository.PedidoRepository;
import br.com.virarua.repository.PedidoStatusHistoricoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static br.com.virarua.exception.ApiException.missing;

@Service
@Transactional(readOnly = true)
class OrderQueryService {
    private final PedidoRepository orders;
    private final PedidoItemRepository items;
    private final PedidoStatusHistoricoRepository history;
    private final PagamentoRepository payments;
    private final EntregaRepository deliveries;

    OrderQueryService(PedidoRepository orders, PedidoItemRepository items, PedidoStatusHistoricoRepository history,
                      PagamentoRepository payments, EntregaRepository deliveries) {
        this.orders = orders;
        this.items = items;
        this.history = history;
        this.payments = payments;
        this.deliveries = deliveries;
    }

    public Order managementOrder(long id) {
        return details(orders.findById(id).orElseThrow(() -> missing("Registro não encontrado.")), true, null);
    }

    public List<Order> forCustomer(long customerId) {
        return orders.findTop60ByCliente_IdOrderByIdDesc(customerId).stream()
            .map(order -> details(order, false, null)).toList();
    }

    public List<Summary> forManagement() {
        return orders.findRecent().stream().map(order -> new Summary(order.getId(), order.getNumero(), order.getCanal(),
            order.getStatus(), order.getTotal(), order.getCriadoEm(),
            order.getCliente() == null ? null : order.getCliente().getUsuario().getNome())).toList();
    }

    Order details(Pedido order, boolean management, BigDecimal change) {
        long id = order.getId();
        List<OrderItem> orderItems = items.findByPedido_IdOrderByIdAsc(id).stream()
            .map(item -> new OrderItem(item.getId(), item.getVariacao().getId(), item.getSkuSnapshot(),
                item.getNomeSnapshot(), item.getQuantidade(), item.getPrecoUnitario(), item.getTotal())).toList();
        List<StatusChange> statusHistory = history.findByPedido_IdOrderByIdAsc(id).stream()
            .map(entry -> new StatusChange(entry.getNovo(), entry.getOrigem(), entry.getMotivo(), entry.getOcorridoEm())).toList();
        List<Payment> orderPayments = payments.findByPedido_IdOrderByIdAsc(id).stream()
            .map(payment -> new Payment(payment.getMetodo(), payment.getProvedor(), payment.getStatus(), payment.getValor())).toList();
        Delivery delivery = deliveries.findByPedido_Id(id)
            .map(entry -> new Delivery(entry.getStatus(), entry.getRastreio(), entry.getPrazoPrevisto())).orElse(null);
        return new Order(id, order.getNumero(), order.getCanal(), order.getStatus(), order.getSubtotal(),
            order.getDescontoTotal(), order.getFrete(), order.getTotal(), order.getCriadoEm(), order.getReservaExpiraEm(),
            orderItems, statusHistory, orderPayments, delivery, management ? order.getEnderecoSnapshot() : null,
            management ? order.getClienteSnapshot() : null, change);
    }
}
