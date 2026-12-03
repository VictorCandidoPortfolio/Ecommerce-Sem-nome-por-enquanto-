package br.com.virarua.service;

import br.com.virarua.dto.PedidoDto.Transition;
import br.com.virarua.entity.*;
import br.com.virarua.repository.*;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;

import static br.com.virarua.exception.ApiException.*;

@Service
class OrderLifecycleService {
    private static final Map<String, String> NEXT_STATUS = Map.of(
        "AGUARDANDO_ACEITE", "ACEITO", "ACEITO", "EM_PREPARO", "EM_PREPARO", "A_CAMINHO", "A_CAMINHO", "ENTREGUE");

    private final PedidoRepository orders;
    private final PedidoItemRepository items;
    private final PedidoStatusHistoricoRepository history;
    private final PagamentoRepository payments;
    private final EntregaRepository deliveries;
    private final ReservaEstoqueRepository reservations;
    private final UsuarioRepository users;
    private final PosVendaRepository afterSales;
    private final EstoqueService estoque;
    private final CarrinhoService carts;
    private final OrderPricingService pricing;
    private final AuditoriaService audit;
    private final NotificacaoService notifications;

    OrderLifecycleService(PedidoRepository orders, PedidoItemRepository items, PedidoStatusHistoricoRepository history,
                          PagamentoRepository payments, EntregaRepository deliveries, ReservaEstoqueRepository reservations,
                          UsuarioRepository users, PosVendaRepository afterSales, EstoqueService estoque, CarrinhoService carts,
                          OrderPricingService pricing, AuditoriaService audit, NotificacaoService notifications) {
        this.orders = orders;
        this.items = items;
        this.history = history;
        this.payments = payments;
        this.deliveries = deliveries;
        this.reservations = reservations;
        this.users = users;
        this.afterSales = afterSales;
        this.estoque = estoque;
        this.carts = carts;
        this.pricing = pricing;
        this.audit = audit;
        this.notifications = notifications;
    }

    Pedido lockOrder(long id) {
        return orders.lockById(id).orElseThrow(() -> missing("Registro não encontrado."));
    }

    boolean hasExpired(Pedido order) {
        return order.getReservaExpiraEm() != null && !order.getReservaExpiraEm().isAfter(LocalDateTime.now(ZoneOffset.UTC));
    }

    void resolvePayment(Pedido order, Carrinho cart, long actorId, String result) {
        if (hasExpired(order)) {
            cancel(order, actorId, "EXPIRADO", "Reserva expirou");
        } else if (!"APROVAR".equals(result)) {
            cancel(order, actorId, "RECUSAR".equals(result) ? "RECUSADO" : "CANCELADO", "Simulação de pagamento");
        } else {
            approvePayment(order, cart, actorId);
        }
    }

    private void approvePayment(Pedido order, Carrinho cart, long actorId) {
        long orderId = order.getId();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        for (Pagamento payment : payments.findByPedido_IdAndStatus(orderId, "PENDENTE")) {
            payment.setStatus("APROVADO");
            payment.setAprovadoEm(now);
        }
        for (ReservaEstoque reservation : reservations.findActiveByOrder(orderId)) {
            reservation.setExpiraEm(null);
        }
        order.setPagoEm(now);
        order.setReservaExpiraEm(null);
        pricing.changeUsage(orderId, "CONSUMIDO", "CONSUMIDO");
        carts.removePurchasedItems(cart, items.findByPedido_IdOrderByVariacao_IdAsc(orderId));
        changeStatus(order, "AGUARDANDO_ACEITE", actorId, "DEMO", null);
        notifications.send(null, orderId, "Pedido pago", "Um pedido online está aguardando aceite.");
    }

    void cancel(Pedido order, Long actorId, String paymentStatus, String reason) {
        long orderId = order.getId();
        finishReservations(orderId, actorId, false);
        for (Pagamento payment : payments.findByPedido_IdAndStatus(orderId, "PENDENTE")) {
            payment.setStatus(paymentStatus);
        }
        cancelDelivery(orderId);
        order.setReservaExpiraEm(null);
        pricing.changeUsage(orderId, "LIBERADO", "DISPONIVEL");
        changeStatus(order, "CANCELADO", actorId, "SISTEMA", reason);
    }

    boolean hasPendingCancellation(long orderId) {
        return afterSales.existsByPedido_IdAndTipoAndStatus(orderId, "CANCELAMENTO", "SOLICITADO");
    }

    void cancelDelivery(long orderId) {
        deliveries.findByPedido_Id(orderId).ifPresent(delivery -> delivery.setStatus("CANCELADA"));
    }

    void finishReservations(long orderId, Long actorId, boolean dispatch) {
        for (ReservaEstoque reservation : reservations.findActiveByOrder(orderId)) {
            PedidoItem item = reservation.getPedidoItem();
            Estoque stock = estoque.lockStock(item.getVariacao().getId());
            int quantity = reservation.getQuantidade();
            if (dispatch) item.setCustoUnitarioSnapshot(stock.getCustoMedio());
            estoque.move(stock, orderId, actorId, dispatch ? "SAIDA" : "LIBERACAO",
                dispatch ? -quantity : 0, -quantity, null);
            reservation.setStatus(dispatch ? "CONSUMIDA" : "LIBERADA");
            reservation.setExpiraEm(null);
        }
    }

    void transition(Pedido order, long actorId, Transition input) {
        if (!"ONLINE".equals(order.getCanal())) throw bad("O pedido não é de entrega online.");
        String current = order.getStatus();
        String next = input.status();
        if (current.equals(next)) return;
        if (!next.equals(NEXT_STATUS.get(current))) throw conflict("Esta mudança de status não é permitida.");
        if (hasPendingCancellation(order.getId())) throw conflict("Resolva primeiro a solicitação de cancelamento.");

        if ("A_CAMINHO".equals(next)) {
            finishReservations(order.getId(), actorId, true);
            deliveries.findByPedido_Id(order.getId()).ifPresent(delivery -> {
                delivery.setStatus(next);
                delivery.setDespachadoEm(LocalDateTime.now(ZoneOffset.UTC));
                delivery.setRastreio(input.rastreio());
            });
        }
        if ("ENTREGUE".equals(next)) {
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            deliveries.findByPedido_Id(order.getId()).ifPresent(delivery -> {
                delivery.setStatus(next);
                delivery.setEntregueEm(now);
            });
            order.setConcluidoEm(now);
        }
        changeStatus(order, next, actorId, "GESTAO", null);
    }

    void history(Pedido order, String before, String after, Long userId, String source, String reason) {
        PedidoStatusHistorico entry = new PedidoStatusHistorico();
        entry.setPedido(order);
        entry.setAnterior(before);
        entry.setNovo(after);
        if (userId != null) entry.setUsuario(users.getReferenceById(userId));
        entry.setOrigem(source);
        entry.setMotivo(reason);
        history.save(entry);
    }

    void changeStatus(Pedido order, String next, Long userId, String source, String reason) {
        String before = order.getStatus();
        order.setStatus(next);
        history(order, before, next, userId, source, reason);
        audit.record(userId, "STATUS", "pedido", order.getId(), Map.of("status", before), Map.of("status", next), reason);
        if (order.getCliente() != null) {
            notifications.send(order.getCliente().getUsuario().getId(), order.getId(), "Pedido atualizado", next);
        }
    }
}
