package br.com.virarua.service;

import br.com.virarua.dto.PosVendaDto.*;
import br.com.virarua.entity.*;
import br.com.virarua.model.Actor;
import br.com.virarua.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;

import static br.com.virarua.exception.ApiException.*;
import static br.com.virarua.security.Access.customer;

@Service
@Transactional(readOnly = true)
public class PosVendaService {
    private static final Set<String> CANCELLABLE = Set.of("AGUARDANDO_ACEITE", "ACEITO", "EM_PREPARO");

    private final PosVendaRepository cases;
    private final PosVendaItemRepository caseItems;
    private final PedidoItemRepository orderItems;
    private final PagamentoRepository payments;
    private final ReembolsoRepository refunds;
    private final UsuarioRepository users;
    private final OrderLifecycleService lifecycle;
    private final OrderPricingService pricing;
    private final EstoqueService estoque;
    private final AuditoriaService audit;
    private final NotificacaoService notifications;

    PosVendaService(PosVendaRepository cases, PosVendaItemRepository caseItems, PedidoItemRepository orderItems,
                      PagamentoRepository payments, ReembolsoRepository refunds, UsuarioRepository users,
                      OrderLifecycleService lifecycle, OrderPricingService pricing, EstoqueService estoque,
                      AuditoriaService audit, NotificacaoService notifications) {
        this.cases = cases;
        this.caseItems = caseItems;
        this.orderItems = orderItems;
        this.payments = payments;
        this.refunds = refunds;
        this.users = users;
        this.lifecycle = lifecycle;
        this.pricing = pricing;
        this.estoque = estoque;
        this.audit = audit;
        this.notifications = notifications;
    }

    @Transactional
    public Acknowledgment request(Actor actor, long orderId, Request input) {
        Pedido order = lifecycle.lockOrder(orderId);
        long customerId = customer(actor);
        if (order.getCliente() == null || order.getCliente().getId() != customerId) {
            throw missing("Pedido não encontrado.");
        }

        PedidoItem returnedItem = null;
        if ("CANCELAMENTO".equals(input.tipo())) {
            validateCancellation(order);
        } else {
            returnedItem = validateReturn(order, input);
        }

        PosVenda request = new PosVenda();
        request.setPedido(order);
        request.setSolicitadoPor(users.getReferenceById(actor.id()));
        request.setTipo(input.tipo());
        request.setStatus("SOLICITADO");
        request.setMotivo(input.motivo());
        cases.save(request);

        if (returnedItem != null) {
            PosVendaItem item = new PosVendaItem();
            item.setPosVenda(request);
            item.setPedidoItem(returnedItem);
            item.setQuantidade(input.quantidade());
            caseItems.save(item);
        }
        audit.record(actor.id(), "SOLICITAR", "pos_venda", request.getId(), null, Map.of("tipo", input.tipo()), null);
        notifications.send(null, orderId, "Pós-venda", "Há uma solicitação para análise.");
        return new Acknowledgment(request.getId(), request.getTipo(), request.getStatus(), request.getMotivo());
    }

    private void validateCancellation(Pedido order) {
        if (!CANCELLABLE.contains(order.getStatus())) throw conflict("O pedido não pode ser cancelado nesta etapa.");
        if (lifecycle.hasPendingCancellation(order.getId())) throw conflict("Já existe um cancelamento em análise.");
    }

    private PedidoItem validateReturn(Pedido order, Request input) {
        if (!"ENTREGUE".equals(order.getStatus())) throw conflict("Solicite a devolução após o recebimento.");
        if (input.itemId() == null || input.quantidade() == null) throw bad("Escolha o item e a quantidade.");
        PedidoItem item = orderItems.findByIdAndPedido_Id(input.itemId(), order.getId())
            .orElseThrow(() -> missing("Registro não encontrado."));
        long requested = caseItems.countRequestedUnits(item.getId()) + input.quantidade();
        if (requested > item.getQuantidade()) throw bad("A quantidade ultrapassa o saldo devolvível.");
        return item;
    }

    public List<Case> forCustomer(Actor actor) {
        return requests(customer(actor));
    }

    public List<Case> forManagement() {
        return requests(null);
    }

    private List<Case> requests(Long customerId) {
        var requests = cases.findRecent(customerId);
        if (requests.isEmpty()) return List.of();
        var items = caseItems.findItemsForCases(requests.stream().map(PosVenda::getId).toList()).stream()
            .collect(Collectors.groupingBy(item -> item.getPosVenda().getId()));
        var result = new ArrayList<Case>();
        for (PosVenda request : requests) {
            var requestedItems = items.get(request.getId());
            if (requestedItems == null) {
                result.add(toDto(request, null));
            } else {
                for (PosVendaItem item : requestedItems) result.add(toDto(request, item));
            }
        }
        return result.stream().limit(150).toList();
    }

    private Case toDto(PosVenda request, PosVendaItem item) {
        Pedido order = request.getPedido();
        return new Case(request.getId(), request.getTipo(), request.getStatus(), request.getMotivo(), request.getDecisao(),
            order.getNumero(), order.getId(), item == null ? null : item.getPedidoItem().getNomeSnapshot(),
            request.getSolicitadoEm(), item == null ? null : item.getQuantidade(), item == null ? null : item.getValorReembolso());
    }

    @Transactional
    public void decide(Actor actor, long requestId, Decision input) {
        long orderId = cases.findOrderId(requestId).orElseThrow(() -> missing("Registro não encontrado."));
        Pedido order = lifecycle.lockOrder(orderId);
        PosVenda request = cases.lockById(requestId).orElseThrow(() -> missing("Registro não encontrado."));
        String before = request.getStatus();
        String next = applyDecision(actor, order, request, input);
        request.setStatus(next);
        request.setDecisao(input.motivo());
        if ("FINALIZADO".equals(next) || "RECUSADO".equals(next)) {
            request.setFinalizadoEm(LocalDateTime.now(ZoneOffset.UTC));
        } else {
            request.setFinalizadoEm(null);
        }
        audit.record(actor.id(), input.acao(), "pos_venda", requestId, Map.of("status", before), Map.of("status", next), input.motivo());
        notifications.send(request.getSolicitadoPor().getId(), orderId, "Solicitação de pós-venda atualizada", next);
    }

    private String applyDecision(Actor actor, Pedido order, PosVenda request, Decision input) {
        String state = request.getStatus();
        if ("SOLICITADO".equals(state) && "RECUSAR".equals(input.acao())) {
            if (input.motivo() == null || input.motivo().isBlank()) throw bad("Informe a justificativa da decisão.");
            return "RECUSADO";
        }
        if ("SOLICITADO".equals(state) && "APROVAR".equals(input.acao())) {
            if (!"CANCELAMENTO".equals(request.getTipo())) return "AGUARDANDO_RETORNO";
            approveCancellation(actor, order, request);
            return "FINALIZADO";
        }
        if ("AGUARDANDO_RETORNO".equals(state) && "CONFERIR".equals(input.acao())) {
            inspectReturn(actor, order, request, input.unidadesVendaveis());
            return "FINALIZADO";
        }
        throw conflict("Esta ação não é válida para o status atual.");
    }

    private void approveCancellation(Actor actor, Pedido order, PosVenda request) {
        if (!CANCELLABLE.contains(order.getStatus())) throw conflict("O pedido já avançou para expedição.");
        long orderId = order.getId();
        lifecycle.finishReservations(orderId, actor.id(), false);
        refund(order, request, order.getTotal());
        pricing.changeUsage(orderId, "LIBERADO", "DISPONIVEL");
        lifecycle.cancelDelivery(orderId);
        lifecycle.changeStatus(order, "CANCELADO", actor.id(), "GESTAO", request.getMotivo());
    }

    private void inspectReturn(Actor actor, Pedido order, PosVenda request, Integer restock) {
        var requestedItems = caseItems.findByPosVenda_Id(request.getId());
        if (requestedItems.isEmpty()) throw missing("Registro não encontrado.");
        PosVendaItem requested = requestedItems.getFirst();
        int quantity = requested.getQuantidade();
        if (restock == null || restock > quantity) throw bad("Informe quantas unidades recebidas estão aptas para revenda.");

        PedidoItem item = requested.getPedidoItem();
        var previous = caseItems.previousReturns(item.getId());
        BigDecimal amount = item.getTotal().multiply(BigDecimal.valueOf(quantity + previous.getQuantidade()))
            .divide(BigDecimal.valueOf(item.getQuantidade()), 2, RoundingMode.HALF_UP).subtract(previous.getReembolso());
        refund(order, request, amount);
        if (restock > 0) {
            Estoque stock = estoque.lockStock(item.getVariacao().getId());
            stock.setCustoMedio(estoque.weightedCost(stock, restock, item.getCustoUnitarioSnapshot()));
            estoque.move(stock, order.getId(), actor.id(), "DEVOLUCAO", restock, 0, request.getMotivo());
        }
        requested.setValorReembolso(amount);
        requested.setQuantidadeReintegrada(restock);
    }

    private void refund(Pedido order, PosVenda request, BigDecimal amount) {
        if (amount.signum() == 0) return;
        Pagamento payment = payments.lockRefundablePayment(order.getId())
            .orElseThrow(() -> missing("Registro não encontrado."));
        BigDecimal refunded = refunds.totalProcessed(payment.getId()).add(amount);
        int remaining = payment.getValor().compareTo(refunded);
        if (remaining < 0) throw conflict("O reembolso excede o valor disponível.");

        Reembolso refund = new Reembolso();
        refund.setPagamento(payment);
        refund.setPosVenda(request);
        refund.setValor(amount);
        refund.setStatus("PROCESSADO");
        refund.setMotivo(request.getMotivo());
        refund.setChaveIdempotencia(UUID.randomUUID().toString());
        refunds.save(refund);
        payment.setStatus(remaining == 0 ? "REEMBOLSADO" : "PARCIALMENTE_REEMBOLSADO");
    }
}
