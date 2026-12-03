package br.com.virarua.service;

import br.com.virarua.dto.CaixaDto.*;
import br.com.virarua.entity.*;
import br.com.virarua.model.Actor;
import br.com.virarua.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;

import static br.com.virarua.exception.ApiException.*;
import static br.com.virarua.service.OrderAmounts.ZERO;

@Service
@Transactional(readOnly = true)
public class CaixaService {
    private static final long REGISTER_ID = 1L;
    private static final List<String> METHODS = List.of("DINHEIRO", "PIX", "CREDITO", "DEBITO");

    private final CaixaRepository registers;
    private final SessaoCaixaRepository sessions;
    private final ConferenciaCaixaRepository reconciliations;
    private final MovimentoCaixaRepository movements;
    private final FuncionarioRepository employees;
    private final AuditoriaService audit;

    CaixaService(CaixaRepository registers,
        SessaoCaixaRepository sessions,
        ConferenciaCaixaRepository reconciliations,
        MovimentoCaixaRepository movements,
        FuncionarioRepository employees,
        AuditoriaService audit) {
        this.registers = registers;
        this.sessions = sessions;
        this.reconciliations = reconciliations;
        this.movements = movements;
        this.employees = employees;
        this.audit = audit;
    }

    public Session session() {
        var open = sessions.findByCaixa_IdAndStatus(REGISTER_ID, "ABERTO");
        if (open.isEmpty()) return closedSession();

        SessaoCaixa session = open.get();
        var entries = movements.findTop20BySessao_IdOrderByIdDesc(session.getId()).stream()
            .map(entry -> new Entry(entry.getTipo(), entry.getMetodo(), entry.getValor(), entry.getMotivo(), entry.getOcorridoEm()))
            .toList();
        var employee = session.getFuncionario();
        return new Session(true, session.getId(), employee.getId(), session.getSaldoInicial(), session.getAbertoEm(),
            employee.getUsuario().getNome(), expected(session), entries, null);
    }

    private Session closedSession() {
        List<Reconciliation> reconciliation = sessions.findFirstByCaixa_IdAndStatusOrderByIdDesc(REGISTER_ID, "FECHADO")
            .map(session -> reconciliations.findBySessao_IdOrderByMetodoAsc(session.getId()).stream()
                .map(entry -> new Reconciliation(entry.getMetodo(), entry.getEsperado(), entry.getInformado(),
                    entry.getDivergencia(), entry.getJustificativa())).toList()).orElse(List.of());
        return new Session(false, null, null, null, null, null, null, null, reconciliation);
    }

    @Transactional
    public Session open(Actor actor, Open input) {
        Caixa register = lockRegister();
        if (sessions.findByCaixa_IdAndStatus(REGISTER_ID, "ABERTO").isPresent()) {
            throw conflict("Já existe uma sessão aberta.");
        }

        SessaoCaixa session = new SessaoCaixa();
        session.setCaixa(register);
        session.setFuncionario(employees.getReferenceById(actor.funcionarioId()));
        session.setStatus("ABERTO");
        session.setSaldoInicial(input.saldoInicial());
        sessions.save(session);
        audit.record(actor.id(), "ABRIR", "sessao_caixa", session.getId(), null, input, null);
        return session();
    }

    Caixa lockRegister() {
        return registers.lockActiveById(REGISTER_ID).orElseThrow(() -> missing("Registro não encontrado."));
    }

    SessaoCaixa lockOwnedSession(Actor actor) {
        SessaoCaixa session = sessions.lockOpenSession(REGISTER_ID)
            .orElseThrow(() -> conflict("Abra o caixa para continuar."));
        if (!Objects.equals(session.getFuncionario().getId(), actor.funcionarioId())) {
            throw forbidden("A operação pertence ao responsável pelo caixa.");
        }
        return session;
    }

    private Map<String, BigDecimal> expected(SessaoCaixa session) {
        var expected = new LinkedHashMap<String, BigDecimal>();
        for (String method : METHODS) {
            expected.put(method, "DINHEIRO".equals(method) ? session.getSaldoInicial() : ZERO);
        }
        for (var balance : movements.findBalances(session.getId())) {
            expected.merge(balance.getMetodo(), balance.getSaldo(), BigDecimal::add);
        }
        return expected;
    }

    @Transactional
    public Session movement(Actor actor, Movement input) {
        SessaoCaixa session = lockOwnedSession(actor);
        if ("SANGRIA".equals(input.tipo()) && input.valor().compareTo(expected(session).get("DINHEIRO")) > 0) {
            throw bad("O saldo em dinheiro é insuficiente para a sangria.");
        }
        MovimentoCaixa movement = recordMovement(session, null, input.tipo(), "DINHEIRO", input.valor(), input.motivo());
        audit.record(actor.id(), input.tipo(), "movimento_caixa", movement.getId(), null, input, input.motivo());
        return session();
    }

    @Transactional
    public Session close(Actor actor, Close input) {
        SessaoCaixa session = lockOwnedSession(actor);
        var recorded = Map.of("DINHEIRO", input.dinheiro(), "PIX", input.pix(), "CREDITO", input.credito(), "DEBITO", input.debito());
        for (var balance : expected(session).entrySet()) {
            BigDecimal actual = recorded.get(balance.getKey());
            BigDecimal difference = actual.subtract(balance.getValue());
            boolean divergent = difference.signum() != 0;
            if (divergent && (input.motivo() == null || input.motivo().isBlank())) {
                throw bad("Informe o motivo da divergência.");
            }

            ConferenciaCaixa entry = new ConferenciaCaixa();
            entry.setSessao(session);
            entry.setMetodo(balance.getKey());
            entry.setEsperado(balance.getValue());
            entry.setInformado(actual);
            entry.setDivergencia(difference);
            entry.setJustificativa(divergent ? input.motivo() : null);
            reconciliations.save(entry);
        }
        session.setStatus("FECHADO");
        session.setFechadoEm(LocalDateTime.now(ZoneOffset.UTC));
        session.setObservacao(input.motivo());
        audit.record(actor.id(), "FECHAR", "sessao_caixa", session.getId(), null, input, input.motivo());
        return session();
    }

    MovimentoCaixa recordMovement(SessaoCaixa session, Pagamento payment, String type, String method,
                                          BigDecimal amount, String reason) {
        MovimentoCaixa movement = new MovimentoCaixa();
        movement.setSessao(session);
        movement.setFuncionario(session.getFuncionario());
        movement.setPagamento(payment);
        movement.setTipo(type);
        movement.setMetodo(method);
        movement.setValor(amount);
        movement.setMotivo(reason);
        return movements.save(movement);
    }
}
