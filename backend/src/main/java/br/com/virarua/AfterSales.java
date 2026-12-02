package br.com.virarua;

import jakarta.validation.constraints.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

import static br.com.virarua.Api.*;
import static br.com.virarua.Identity.customer;

@Service
public class AfterSales {
    public record Request(@NotBlank @Pattern(regexp="CANCELAMENTO|DEVOLUCAO") String tipo,
        @NotBlank @Size(max=255) String motivo,@Positive Long itemId,@Min(1) @Max(99) Integer quantidade) {}
    public record Decision(@NotBlank @Pattern(regexp="APROVAR|RECUSAR|CONFERIR") String acao,
        @Size(max=255) String motivo,@Min(0) @Max(99) Integer unidadesVendaveis) {}

    private final Api api;
    private final Orders orders;
    private final Catalog catalog;

    AfterSales(Api api,Orders orders,Catalog catalog) {
        this.api=api;
        this.orders=orders;
        this.catalog=catalog;
    }

    @Transactional
    public Map<String,Object> request(Identity.Actor actor,long order,Request input) {
        var sale=orders.lockOrder(order);
        if (!Objects.equals(sale.get("cliente_id"),customer(actor))) throw missing("Pedido não encontrado.");
        String current=str(sale,"status");
        if (input.tipo().equals("CANCELAMENTO")) {
            if (!Set.of("AGUARDANDO_ACEITE","ACEITO","EM_PREPARO").contains(current)) throw conflict("O pedido não pode ser cancelado nesta etapa.");
            if (!api.rows("SELECT id FROM pos_venda WHERE pedido_id=? AND tipo='CANCELAMENTO' AND status='SOLICITADO'",order).isEmpty()) {
                throw conflict("Já existe um cancelamento em análise.");
            }
        } else {
            if (!current.equals("ENTREGUE")) throw conflict("Solicite a devolução após o recebimento.");
            if (input.itemId()==null || input.quantidade()==null) throw bad("Escolha o item e a quantidade.");
            var item=api.one("SELECT quantidade FROM pedido_item WHERE id=? AND pedido_id=?",input.itemId(),order);
            var used=api.one("""
                SELECT COALESCE(SUM(pi.quantidade),0) AS quantidade FROM pos_venda_item pi JOIN pos_venda pv ON pv.id=pi.pos_venda_id
                WHERE pi.pedido_item_id=? AND pv.status<>'RECUSADO'
                """,input.itemId());
            if (count(used,"quantidade")+input.quantidade()>count(item,"quantidade")) throw bad("A quantidade ultrapassa o saldo devolvível.");
        }
        long id=api.insert("""
            INSERT INTO pos_venda (pedido_id,solicitado_por_id,tipo,status,motivo) VALUES (?,?,?,'SOLICITADO',?)
            """,order,actor.id(),input.tipo(),input.motivo());
        if (input.tipo().equals("DEVOLUCAO")) api.db.update("""
            INSERT INTO pos_venda_item (pos_venda_id,pedido_item_id,quantidade) VALUES (?,?,?)
            """,id,input.itemId(),input.quantidade());
        api.audit(actor.id(),"SOLICITAR","pos_venda",id,null,Map.of("tipo",input.tipo()),null);
        api.db.update("INSERT INTO notificacao (pedido_id,titulo,mensagem) VALUES (?,'Pós-venda','Há uma solicitação para análise.')",order);
        return api.one("SELECT id,tipo,status,motivo FROM pos_venda WHERE id=?",id);
    }

    List<Map<String,Object>> requests(Identity.Actor actor) {
        return api.rows("""
            SELECT pv.id,pv.tipo,pv.status,pv.motivo,pv.decisao,p.numero,pv.pedido_id AS pedidoId,i.nome_snapshot AS item,
                pv.solicitado_em AS solicitadoEm,pi.quantidade,pi.valor_reembolso AS reembolso
            FROM pos_venda pv JOIN pedido p ON p.id=pv.pedido_id LEFT JOIN pos_venda_item pi ON pi.pos_venda_id=pv.id
            LEFT JOIN pedido_item i ON i.id=pi.pedido_item_id
            """+(actor==null ? "" : " WHERE p.cliente_id=?")+" ORDER BY pv.id DESC LIMIT 150",actor==null ? new Object[0] : new Object[]{customer(actor)});
    }

    @Transactional
    public void decide(Identity.Actor actor,long request,Decision input) {
        long order=id(api.one("SELECT pedido_id FROM pos_venda WHERE id=?",request),"pedido_id");
        var sale=orders.lockOrder(order);
        var row=api.one("SELECT tipo,status,motivo FROM pos_venda WHERE id=? FOR UPDATE",request);
        String state=str(row,"status");
        String decision=input.acao();
        String next;
        if (state.equals("SOLICITADO") && decision.equals("RECUSAR")) {
            if (input.motivo()==null || input.motivo().isBlank()) throw bad("Informe a justificativa da decisão.");
            next="RECUSADO";
        } else if (state.equals("SOLICITADO") && decision.equals("APROVAR")) {
            if (str(row,"tipo").equals("CANCELAMENTO")) {
                if (!Set.of("AGUARDANDO_ACEITE","ACEITO","EM_PREPARO").contains(str(sale,"status"))) throw conflict("O pedido já avançou para expedição.");
                orders.reservationChanges(order,actor.id(),false);
                var amount=cash(api.one("SELECT total FROM pedido WHERE id=?",order),"total");
                refund(order,request,amount,str(row,"motivo"));
                orders.couponState(order,"LIBERADO","DISPONIVEL");
                api.db.update("UPDATE entrega SET status='CANCELADA' WHERE pedido_id=?",order);
                orders.setState(sale,"CANCELADO",actor.id(),"GESTAO",str(row,"motivo"));
                next="FINALIZADO";
            } else next="AGUARDANDO_RETORNO";
        } else if (state.equals("AGUARDANDO_RETORNO") && decision.equals("CONFERIR")) {
            inspect(actor,request,order,input.unidadesVendaveis(),str(row,"motivo"));
            next="FINALIZADO";
        } else throw conflict("Esta ação não é válida para o status atual.");
        api.db.update("""
            UPDATE pos_venda SET status=?,decisao=?,finalizado_em=IF(? IN ('FINALIZADO','RECUSADO'),UTC_TIMESTAMP(6),NULL) WHERE id=?
            """,next,input.motivo(),next,request);
        api.audit(actor.id(),decision,"pos_venda",request,Map.of("status",state),Map.of("status",next),input.motivo());
        api.db.update("""
            INSERT INTO notificacao (usuario_id,pedido_id,titulo,mensagem)
            SELECT solicitado_por_id,pedido_id,'Solicitação de pós-venda atualizada',? FROM pos_venda WHERE id=?
            """,next,request);
    }

    private void inspect(Identity.Actor actor,long request,long order,Integer restock,String reason) {
        var item=api.one("""
            SELECT p.pedido_item_id,p.quantidade,i.variacao_id,i.total,i.quantidade AS vendida,i.custo_unitario_snapshot AS custo
            FROM pos_venda_item p JOIN pedido_item i ON i.id=p.pedido_item_id WHERE p.pos_venda_id=?
            """,request);
        int quantity=count(item,"quantidade");
        if (restock==null || restock>quantity) throw bad("Informe quantas unidades recebidas estão aptas para revenda.");
        var previous=api.one("""
            SELECT COALESCE(SUM(pi.quantidade),0) AS soma,COALESCE(SUM(pi.valor_reembolso),0.00) AS reembolso
            FROM pos_venda_item pi JOIN pos_venda pv ON pv.id=pi.pos_venda_id WHERE pi.pedido_item_id=? AND pv.status='FINALIZADO'
            """,id(item,"pedido_item_id"));
        var amount=cash(item,"total").multiply(BigDecimal.valueOf(quantity+count(previous,"soma")))
            .divide(BigDecimal.valueOf(count(item,"vendida")),2,RoundingMode.HALF_UP).subtract(cash(previous,"reembolso"));
        refund(order,request,amount,reason);
        if (restock>0) {
            long variant=id(item,"variacao_id");
            var stock=catalog.lockStock(variant);
            var previousCost=cash(stock,"custo_medio");
            var returnCost=cash(item,"custo");
            int physical=count(stock,"fisico");
            BigDecimal cost=physical==0 ? returnCost : previousCost==null || returnCost==null ? null :
                previousCost.multiply(BigDecimal.valueOf(physical)).add(returnCost.multiply(BigDecimal.valueOf(restock)))
                    .divide(BigDecimal.valueOf(physical+restock),6,RoundingMode.HALF_UP);
            api.db.update("UPDATE estoque SET custo_medio=? WHERE variacao_id=?",cost,variant);
            catalog.move(variant,order,actor.id(),"DEVOLUCAO",restock,0,reason);
        }
        api.db.update("UPDATE pos_venda_item SET valor_reembolso=?,quantidade_reintegrada=? WHERE pos_venda_id=?",amount,restock,request);
    }

    private void refund(long order,long request,BigDecimal amount,String reason) {
        if (amount.signum()==0) return;
        var payment=api.one("""
            SELECT id,valor FROM pagamento WHERE pedido_id=? AND provedor='DEMO' AND status IN ('APROVADO','PARCIALMENTE_REEMBOLSADO') FOR UPDATE
            """,order);
        long paymentId=id(payment,"id");
        var total=cash(api.one("SELECT COALESCE(SUM(valor),0.00) AS total FROM reembolso WHERE pagamento_id=? AND status='PROCESSADO'",paymentId),"total").add(amount);
        int remaining=cash(payment,"valor").compareTo(total);
        if (remaining<0) throw conflict("O reembolso excede o valor disponível.");
        api.db.update("""
            INSERT INTO reembolso (pagamento_id,pos_venda_id,valor,status,motivo,chave_idempotencia) VALUES (?,?,?,'PROCESSADO',?,?)
            """,paymentId,request,amount,reason,key());
        api.db.update("UPDATE pagamento SET status=? WHERE id=?",remaining==0 ? "REEMBOLSADO" : "PARCIALMENTE_REEMBOLSADO",paymentId);
    }
}
