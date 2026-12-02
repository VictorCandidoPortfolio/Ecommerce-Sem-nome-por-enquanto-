package br.com.virarua;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

import br.com.virarua.Orders.Quantity;

import static br.com.virarua.Api.*;

@Service
public class Register {
    static final List<String> METHODS=List.of("DINHEIRO","PIX","CREDITO","DEBITO");
    public record Open(@NotNull @PositiveOrZero @Digits(integer=10,fraction=2) BigDecimal saldoInicial) {}
    public record Movement(@NotBlank @Pattern(regexp="SUPRIMENTO|SANGRIA") String tipo,
        @NotNull @Positive @Digits(integer=10,fraction=2) BigDecimal valor,@NotBlank @Size(max=255) String motivo) {}
    public record Close(@NotNull @PositiveOrZero @Digits(integer=10,fraction=2) BigDecimal dinheiro,
        @NotNull @PositiveOrZero @Digits(integer=10,fraction=2) BigDecimal pix,
        @NotNull @PositiveOrZero @Digits(integer=10,fraction=2) BigDecimal credito,
        @NotNull @PositiveOrZero @Digits(integer=10,fraction=2) BigDecimal debito,@Size(max=255) String motivo) {}
    public record Pay(@NotBlank @Pattern(regexp="DINHEIRO|PIX|CREDITO|DEBITO") String metodo,
        @NotNull @Positive @Digits(integer=12,fraction=2) BigDecimal valor) {}
    public record Sale(@NotEmpty @Size(max=50) List<@NotNull @Valid Quantity> itens,
        @NotEmpty @Size(max=4) List<@NotNull @Valid Pay> pagamentos,
        @NotNull @PositiveOrZero @Digits(integer=12,fraction=2) BigDecimal desconto,
        @NotNull UUID chave) {}

    private final Api api;
    private final Orders orders;
    private final Catalog catalog;

    Register(Api api,Orders orders,Catalog catalog) {
        this.api=api;
        this.orders=orders;
        this.catalog=catalog;
    }

    Map<String,Object> session() {
        var result=api.rows("""
            SELECT s.id,s.funcionario_id AS operador,s.saldo_inicial AS saldoInicial,s.aberto_em AS abertoEm,
                u.nome FROM sessao_caixa s JOIN funcionario f ON f.id=s.funcionario_id JOIN usuario u ON u.id=f.usuario_id
            WHERE s.caixa_id=1 AND s.status='ABERTO'
            """);
        if (result.isEmpty()) {
            var last=api.rows("SELECT id FROM sessao_caixa WHERE caixa_id=1 AND status='FECHADO' ORDER BY id DESC LIMIT 1");
            return Map.of("aberto",false,"conferencia",last.isEmpty() ? List.of() : api.rows("""
                SELECT metodo,esperado,informado,divergencia,justificativa FROM conferencia_caixa WHERE sessao_id=? ORDER BY metodo
                """,id(last.getFirst(),"id")));
        }
        var row=result.getFirst();
        row.put("aberto",true);
        row.put("esperado", expected(id(row,"id"),cash(row,"saldoInicial")));
        row.put("movimentos",api.rows("""
            SELECT tipo,metodo,valor,motivo,ocorrido_em AS ocorridoEm FROM movimento_caixa WHERE sessao_id=? ORDER BY id DESC LIMIT 20
            """,id(row,"id")));
        return row;
    }

    @Transactional
    public Map<String,Object> open(Identity.Actor actor,Open input) {
        api.one("SELECT id FROM caixa WHERE id=1 AND ativo=TRUE FOR UPDATE");
        if (!api.rows("SELECT id FROM sessao_caixa WHERE caixa_id=1 AND status='ABERTO'").isEmpty()) throw conflict("Já existe uma sessão aberta.");
        long id=api.insert("INSERT INTO sessao_caixa (caixa_id,funcionario_id,status,saldo_inicial) VALUES (1,?,'ABERTO',?)",
            actor.funcionarioId(),input.saldoInicial());
        api.audit(actor.id(),"ABRIR","sessao_caixa",id,null,input,null);
        return session();
    }

    private Map<String,Object> lock(Identity.Actor actor) {
        var rows=api.rows("SELECT id,funcionario_id,saldo_inicial FROM sessao_caixa WHERE caixa_id=1 AND status='ABERTO' FOR UPDATE");
        if (rows.isEmpty()) throw conflict("Abra o caixa para continuar.");
        var row=rows.getFirst();
        if (!Objects.equals(row.get("funcionario_id"),actor.funcionarioId())) throw forbidden("A operação pertence ao responsável pelo caixa.");
        return row;
    }

    private Map<String,BigDecimal> expected(long session,BigDecimal balance) {
        var expected=new LinkedHashMap<String,BigDecimal>();
        for (String method : METHODS) expected.put(method,method.equals("DINHEIRO") ? balance : ZERO);
        for (var row : api.rows("""
            SELECT metodo,SUM(CASE WHEN tipo='SANGRIA' THEN -valor ELSE valor END) AS saldo
            FROM movimento_caixa WHERE sessao_id=? GROUP BY metodo
            """,session)) expected.merge(str(row,"metodo"),cash(row,"saldo"),BigDecimal::add);
        return expected;
    }

    @Transactional
    public Map<String,Object> movement(Identity.Actor actor,Movement input) {
        var row=lock(actor);
        long session=id(row,"id");
        if (input.tipo().equals("SANGRIA") && input.valor().compareTo(expected(session,cash(row,"saldo_inicial")).get("DINHEIRO"))>0) {
            throw bad("O saldo em dinheiro é insuficiente para a sangria.");
        }
        long id=api.insert("""
            INSERT INTO movimento_caixa (sessao_id,funcionario_id,tipo,metodo,valor,motivo) VALUES (?,?,?,'DINHEIRO',?,?)
            """,session,actor.funcionarioId(),input.tipo(),input.valor(),input.motivo());
        api.audit(actor.id(),input.tipo(),"movimento_caixa",id,null,input,input.motivo());
        return session();
    }

    @Transactional
    public Map<String,Object> close(Identity.Actor actor,Close input) {
        var row=lock(actor);
        long session=id(row,"id");
        var amounts=Map.of("DINHEIRO",input.dinheiro(),"PIX",input.pix(),"CREDITO",input.credito(),"DEBITO",input.debito());
        for (var entry : expected(session,cash(row,"saldo_inicial")).entrySet()) {
            var actual=amounts.get(entry.getKey());
            var delta=actual.subtract(entry.getValue());
            if (delta.signum()!=0 && (input.motivo()==null || input.motivo().isBlank())) throw bad("Informe o motivo da divergência.");
            api.db.update("""
                INSERT INTO conferencia_caixa (sessao_id,metodo,esperado,informado,divergencia,justificativa) VALUES (?,?,?,?,?,?)
                """,session,entry.getKey(),entry.getValue(),actual,delta,delta.signum()==0 ? null : input.motivo());
        }
        api.db.update("UPDATE sessao_caixa SET status='FECHADO',fechado_em=UTC_TIMESTAMP(6),observacao=? WHERE id=?",input.motivo(),session);
        api.audit(actor.id(),"FECHAR","sessao_caixa",session,null,input,input.motivo());
        return session();
    }

    @Transactional
    public Map<String,Object> sell(Identity.Actor actor,Sale input) {
        api.one("SELECT id FROM caixa WHERE id=1 AND ativo=TRUE FOR UPDATE");
        var existing=orders.existing(input.chave());
        if (!existing.isEmpty()) {
            var order=existing.getFirst();
            if (!Objects.equals(order.get("funcionario_id"),actor.funcionarioId()) || !str(order,"canal").equals("PDV")) throw conflict("Chave de venda em uso.");
            return receipt(id(order,"id"));
        }
        var session=lock(actor);
        long id=id(session,"id");
        var items=orders.lockLines(orders.quantities(input.itens()));
        var subtotal=orders.subtotal(items);
        if (input.desconto().signum()!=0) Identity.require(actor,"GESTAO");
        if (input.desconto().compareTo(subtotal)>=0) throw bad("O desconto deve ser inferior ao subtotal.");
        var total=subtotal.subtract(input.desconto());
        var payments=new LinkedHashMap<String,BigDecimal>();
        for (Pay pay : input.pagamentos()) if (payments.putIfAbsent(pay.metodo(),pay.valor())!=null) throw bad("Repita cada meio de pagamento apenas uma vez.");
        BigDecimal tender=payments.values().stream().reduce(ZERO,BigDecimal::add);
        BigDecimal change=tender.subtract(total);
        BigDecimal cash=payments.getOrDefault("DINHEIRO",ZERO);
        if (change.signum()<0 || change.compareTo(cash)>0) throw bad("Os pagamentos devem cobrir a venda e só dinheiro pode gerar troco.");
        long order=orders.createOrder(null,actor.funcionarioId(),id,input.chave(),"PDV","IMEDIATA","CONCLUIDO",
            new Orders.Quote(subtotal,input.desconto(),ZERO,total,0),null,null,null);
        orders.history(order,null,"AGUARDANDO_PAGAMENTO",actor.id(),"PDV",null);
        orders.history(order,"AGUARDANDO_PAGAMENTO","CONCLUIDO",actor.id(),"PDV",null);
        orders.saveLines(order,items,input.desconto(),true);
        for (var line : items) catalog.move(line.variant(),order,actor.id(),"SAIDA",-line.quantity(),0,null);
        for (var pay : payments.entrySet()) {
            BigDecimal received=pay.getKey().equals("DINHEIRO") ? pay.getValue().subtract(change) : pay.getValue();
            if (received.signum()==0) continue;
            long payment=api.insert("""
                INSERT INTO pagamento (pedido_id,provedor,metodo,status,valor,chave_idempotencia,aprovado_em)
                VALUES (?,'MANUAL',?,'APROVADO',?,?,UTC_TIMESTAMP(6))
                """,order,pay.getKey(),received,key());
            api.db.update("""
                INSERT INTO movimento_caixa (sessao_id,funcionario_id,pagamento_id,tipo,metodo,valor) VALUES (?,?,?,'VENDA',?,?)
                """,id,actor.funcionarioId(),payment,pay.getKey(),received);
        }
        api.db.update("UPDATE pedido SET pago_em=UTC_TIMESTAMP(6),concluido_em=UTC_TIMESTAMP(6) WHERE id=?",order);
        api.audit(actor.id(),"VENDER","pedido",order,null,Map.of("total",total,"troco",change),null);
        return receipt(order);
    }

    private Map<String,Object> receipt(long order) {
        var result=orders.order(order);
        var audit=api.one("""
            SELECT CAST(JSON_UNQUOTE(JSON_EXTRACT(posterior,'$.troco')) AS DECIMAL(15,2)) AS troco
            FROM auditoria WHERE entidade='pedido' AND entidade_id=? AND acao='VENDER' LIMIT 1
            """,order);
        result.put("troco",cash(audit,"troco"));
        return result;
    }
}
