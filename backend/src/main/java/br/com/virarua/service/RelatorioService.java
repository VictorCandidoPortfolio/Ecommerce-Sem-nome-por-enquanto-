package br.com.virarua.service;

import br.com.virarua.dto.RelatorioDto.*;
import br.com.virarua.entity.Pedido;
import br.com.virarua.repository.RelatorioRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class RelatorioService {
    private static final ZoneId BRASIL = ZoneId.of("America/Sao_Paulo");
    private static final String CSV_HEADER = "numero;canal;status;subtotal;desconto_total;frete;total;pago_em";
    private final RelatorioRepository reports;

    RelatorioService(RelatorioRepository reports) {
        this.reports = reports;
    }

    public Dashboard dashboard(int days) {
        LocalDate today = LocalDate.now(BRASIL);
        LocalDateTime start = utcStart(today.minusDays(days - 1L));
        LocalDateTime end = utcStart(today.plusDays(1));
        var channels = reports.salesChannels(start, end).stream()
            .map(row -> new Channel(row.getCanal(), row.getPedidos(), row.getValor())).toList();
        var highlights = reports.productHighlights(start, end).stream()
            .map(row -> new Highlight(row.getNome(), row.getUnidades())).toList();
        var lowStock = reports.lowStock().stream()
            .map(row -> new LowStock(row.getNome(), row.getSku(), row.getDisponivel())).toList();
        return new Dashboard(sales(utcStart(today), end), sales(start, end),
            channels, highlights, lowStock, reports.countByStatus("AGUARDANDO_ACEITE"));
    }

    private LocalDateTime utcStart(LocalDate day) {
        return LocalDateTime.ofInstant(day.atStartOfDay(BRASIL).toInstant(), ZoneOffset.UTC);
    }

    private Sales sales(LocalDateTime start, LocalDateTime end) {
        var totals = reports.salesTotals(start, end);
        var refunds = reports.refundTotals(start, end);
        var costs = reports.knownCostTotals(start, end);
        return new Sales(totals.getPedidos(), totals.getBruto(), totals.getDescontos(), totals.getFrete(),
            totals.getPago(), refunds, costs.getCustoConhecido(), costs.getUnidadesSemCusto());
    }

    public String csv(int days, String channel) {
        LocalDate today = LocalDate.now(BRASIL);
        var rows = reports.csvOrders(utcStart(today.minusDays(days - 1L)), utcStart(today.plusDays(1)), channel);
        return CSV_HEADER + "\r\n" + rows.stream().map(this::csvRow).collect(Collectors.joining("\r\n"));
    }

    private String csvRow(Pedido order) {
        return String.join(";", order.getNumero(), order.getCanal(), order.getStatus(), order.getSubtotal().toString(),
            order.getDescontoTotal().toString(), order.getFrete().toString(), order.getTotal().toString(),
            order.getPagoEm().toString());
    }

}
