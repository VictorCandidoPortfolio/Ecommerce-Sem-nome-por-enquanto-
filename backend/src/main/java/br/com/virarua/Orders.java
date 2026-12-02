package br.com.virarua;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.*;

import static br.com.virarua.Api.*;
import static br.com.virarua.Identity.customer;

@Service
public class Orders {
    public record Quantity(@Positive long variacaoId,@Min(1) @Max(99) int quantidade,
        @PositiveOrZero @Digits(integer=12,fraction=2) BigDecimal precoVisto) {}
    public record CartChange(@NotNull @Size(max=50) List<@NotNull @Valid Quantity> itens,boolean confirmarPrecos) {}
    public record Address(@NotBlank @Pattern(regexp="[0-9]{5}-?[0-9]{3}") String cep,
        @NotBlank @Size(max=130) String logradouro, @NotBlank @Size(max=25) String numero,
        @Size(max=80) String complemento, @NotBlank @Size(max=80) String bairro,
        @NotBlank @Size(max=80) String cidade, @NotBlank @Pattern(regexp="[A-Z]{2}") String uf,
        @NotBlank @Size(max=100) String destinatario) {}
    public record QuoteInput(@NotNull @Valid Address endereco,@Size(max=30) String cupom) {}
    public record Checkout(@NotNull @Valid Address endereco,@Size(max=30) String cupom,
        @NotBlank @Size(max=16) String cpf, @NotBlank @Pattern(regexp="PIX|CREDITO") String metodo,
        @NotNull @PositiveOrZero @Digits(integer=12,fraction=2) BigDecimal total, @NotNull UUID chave) {}
    public record Resolution(@NotBlank @Pattern(regexp="APROVAR|RECUSAR|CANCELAR") String resultado) {}
    public record Transition(@NotBlank @Pattern(regexp="ACEITO|EM_PREPARO|A_CAMINHO|ENTREGUE") String status,
        @Size(max=120) String rastreio) {}
    record Line(long variant,String name,String sku,int quantity,BigDecimal unit,BigDecimal cost) {
        BigDecimal total() { return unit.multiply(BigDecimal.valueOf(quantity)); }
    }
    record Freight(long regraId,BigDecimal frete,int prazoDias) {}
    public record Quote(BigDecimal subtotal, BigDecimal desconto, BigDecimal frete, BigDecimal total, int prazoDias) {}
    private record Coupon(long id,BigDecimal discount) {}
    private record Pricing(Quote quote,Freight freight,Coupon coupon) {}

    private final Api api;
    private final Catalog catalog;
    private final Identity identity;
    private final long reserveMinutes;

    Orders(Api api,Catalog catalog,Identity identity,@Value("${demo.reserva-minutos}") long reserveMinutes) {
        this.api=api;
        this.catalog=catalog;
        this.identity=identity;
        this.reserveMinutes=reserveMinutes;
    }

    List<Map<String,Object>> cart(Identity.Actor actor) { return cartLines(cartId(customer(actor),false)); }

    @Transactional
    public List<Map<String,Object>> changeCart(Identity.Actor actor,CartChange change,boolean merge) {
        long cart=cartId(customer(actor),true);
        var quantities=quantities(change.itens());
        var guestPrices=new HashMap<Long,BigDecimal>();
        if (merge) for (var item : change.itens()) guestPrices.put(item.variacaoId(),item.precoVisto());
        boolean hasPending=!api.rows("SELECT id FROM pedido WHERE cliente_id=? AND status='AGUARDANDO_PAGAMENTO' LIMIT 1",customer(actor)).isEmpty();
        if (hasPending && !(merge && quantities.isEmpty())) throw conflict("Resolva o pagamento pendente antes de alterar a sacola.");
        var current=new TreeMap<Long,Map<String,Object>>();
        for (var item : cartLines(cart)) current.put(id(item,"variacaoId"),item);
        if (!merge) api.db.update("DELETE FROM carrinho_item WHERE carrinho_id=?",cart);
        for (var entry : quantities.entrySet()) {
            long variant=entry.getKey();
            var previous=current.get(variant);
            var product=catalog.variant(variant);
            int available=flag(product,"ativo") ? count(product,"disponivel") : 0;
            int quantity=entry.getValue();
            if (merge) {
                int previousCount=previous == null ? 0 : count(previous,"quantidade");
                quantity=Math.min(Math.min(available,99),quantity+previousCount);
                if (quantity<=previousCount) continue;
            }
            BigDecimal last=!change.confirmarPrecos() && previous!=null ? cash(previous,"ultimoPreco") : cash(product,"preco");
            if (merge && previous==null && guestPrices.get(variant)!=null) last=guestPrices.get(variant);
            if (last==null) last=ZERO;
            api.db.update("""
                INSERT INTO carrinho_item (carrinho_id,variacao_id,quantidade,ultimo_preco) VALUES (?,?,?,?)
                ON DUPLICATE KEY UPDATE quantidade=?,ultimo_preco=?
                """,cart,variant,quantity,last,quantity,last);
        }
        api.db.update("UPDATE carrinho SET atualizado_em=UTC_TIMESTAMP(6) WHERE id=?",cart);
        return cartLines(cart);
    }

    private long cartId(long customer,boolean lock) {
        return id(api.one("SELECT id FROM carrinho WHERE cliente_id=?"+(lock ? " FOR UPDATE" : ""),customer),"id");
    }

    private List<Map<String,Object>> cartLines(long cart) {
        var items=api.rows("""
            SELECT v.id AS variacaoId,v.sku,p.nome,p.slug,ci.quantidade,ci.ultimo_preco AS ultimoPreco,
                COALESCE(v.preco,p.preco_base) AS preco,IF(v.ativo AND p.ativo,e.fisico-e.reservado,0) AS disponivel,
                (SELECT objeto_key FROM produto_imagem i WHERE i.produto_id=p.id ORDER BY ordem LIMIT 1) AS imagem
            FROM carrinho_item ci JOIN variacao v ON v.id=ci.variacao_id JOIN produto p ON p.id=v.produto_id
            JOIN estoque e ON e.variacao_id=v.id WHERE ci.carrinho_id=? ORDER BY v.id
            """,cart);
        for (var item : items) item.put("atributos",catalog.values(id(item,"variacaoId")));
        return items;
    }

    Quote quote(Identity.Actor actor,QuoteInput input) {
        long customer=customer(actor);
        var items=cartLines(cartId(customer,false));
        return pricing(customer,cartSubtotal(items),input.endereco(),input.cupom(),false).quote();
    }

    private BigDecimal cartSubtotal(List<Map<String,Object>> items) {
        if (items.isEmpty()) throw bad("Sua sacola está vazia.");
        BigDecimal subtotal=ZERO;
        for (var item : items) {
            int quantity=count(item,"quantidade");
            if (quantity>count(item,"disponivel") || item.get("preco")==null) throw conflict("Revise a quantidade de "+str(item,"nome")+".");
            if (cash(item,"preco").compareTo(cash(item,"ultimoPreco"))!=0) throw conflict("Confirme o preço atualizado na sacola.");
            subtotal=subtotal.add(cash(item,"preco").multiply(BigDecimal.valueOf(quantity)));
        }
        return subtotal;
    }

    Freight freight(String cep,String city,String uf, String district,BigDecimal subtotal) {
        if (!cep.matches("[0-9]{5}-?[0-9]{3}")) throw bad("Informe um CEP de oito dígitos.");
        String code=cep.replace("-","");
        var result=api.rows("""
            SELECT id,valor,minimo_frete_gratis,prazo_dias FROM regra_frete
            WHERE ativa=TRUE AND cidade=? AND uf=? AND (bairro IS NULL OR bairro=?)
                AND (cep_inicio IS NULL OR cep_inicio<=?) AND (cep_fim IS NULL OR cep_fim>=?)
            ORDER BY bairro IS NOT NULL DESC,cep_inicio IS NOT NULL DESC,prioridade DESC,id LIMIT 1
            """,city.strip(),uf,district==null ? "" : district.strip(),code,code);
        if (result.isEmpty()) throw bad("O endereço informado está fora da área de entrega.");
        var row=result.getFirst();
        BigDecimal threshold=cash(row,"minimo_frete_gratis");
        BigDecimal cost=threshold!=null && subtotal.compareTo(threshold)>=0 ? ZERO : cash(row,"valor");
        return new Freight(id(row,"id"),cost,count(row,"prazo_dias"));
    }

    private Pricing pricing(long customer,BigDecimal subtotal,Address address,String code,boolean lock) {
        var freight=freight(address.cep(),address.cidade(),address.uf(),address.bairro(),subtotal);
        Coupon coupon=coupon(customer,code,subtotal,lock);
        BigDecimal discount=coupon==null ? ZERO : coupon.discount();
        return new Pricing(new Quote(subtotal,discount,freight.frete(),subtotal.subtract(discount).add(freight.frete()),freight.prazoDias()),freight,coupon);
    }

    private Coupon coupon(long customer,String code,BigDecimal subtotal,boolean lock) {
        if (code==null || code.isBlank()) return null;
        var campaigns=api.rows("""
            SELECT * FROM campanha_cupom WHERE codigo=? AND ativa=TRUE
                AND UTC_TIMESTAMP(6) BETWEEN inicio_em AND fim_em
            """+(lock ? " FOR UPDATE" : ""),code.strip().toUpperCase(Locale.ROOT));
        if (campaigns.isEmpty()) throw bad("Cupom inválido ou expirado.");
        var campaign=campaigns.getFirst();
        if (subtotal.compareTo(cash(campaign,"minimo_compra"))<0) throw bad("O subtotal ainda não atingiu o valor mínimo do cupom.");
        long campaignId=id(campaign,"id");
        var coupons=api.rows("SELECT id,status FROM cupom_cliente WHERE campanha_id=? AND cliente_id=?"+(lock ? " FOR UPDATE" : ""),campaignId,customer);
        long couponId=0;
        if (coupons.isEmpty()) {
            Long distributed=api.db.queryForObject("SELECT COUNT(*) FROM cupom_cliente WHERE campanha_id=?",Long.class,campaignId);
            if (distributed!=null && distributed>=count(campaign,"limite_distribuicao")) throw bad("Cupom esgotado.");
            if (lock) couponId=api.insert("INSERT INTO cupom_cliente (campanha_id,cliente_id,status) VALUES (?,?,'DISPONIVEL')",campaignId,customer);
        } else {
            var personal=coupons.getFirst();
            if (!str(personal,"status").equals("DISPONIVEL")) throw conflict("Este cupom já foi usado ou está reservado.");
            couponId=id(personal,"id");
        }
        BigDecimal value=cash(campaign,"valor");
        BigDecimal discount=str(campaign,"tipo_desconto").equals("PERCENTUAL") ? money(subtotal.multiply(value).movePointLeft(2)) : value;
        BigDecimal ceiling=cash(campaign,"max_desconto");
        if (ceiling!=null) discount=discount.min(ceiling);
        return new Coupon(couponId,discount.min(subtotal));
    }

    @Transactional
    public Map<String,Object> checkout(Identity.Actor actor,Checkout input) {
        long customer=customer(actor);
        long cart=cartId(customer,true);
        var prior=existing(input.chave());
        if (!prior.isEmpty()) {
            var order=prior.getFirst();
            if (!Objects.equals(order.get("cliente_id"),customer) || !str(order,"canal").equals("ONLINE")) throw conflict("Chave de compra em uso.");
            return order(id(order,"id"));
        }
        if (!api.rows("SELECT id FROM pedido WHERE cliente_id=? AND status='AGUARDANDO_PAGAMENTO' LIMIT 1",customer).isEmpty()) {
            throw conflict("Você já tem um pagamento pendente. Abra Meus pedidos para continuar.");
        }
        var items=cartLines(cart);
        if (items.isEmpty()) throw bad("Sua sacola está vazia.");
        var quantities=new TreeMap<Long,Integer>();
        for (var item : items) quantities.put(id(item,"variacaoId"),count(item,"quantidade"));
        var lines=lockLines(quantities);
        var confirmedPrices=new HashMap<Long,BigDecimal>();
        for (var item : items) confirmedPrices.put(id(item,"variacaoId"),cash(item,"ultimoPreco"));
        for (var line : lines) {
            if (line.unit().compareTo(confirmedPrices.get(line.variant()))!=0) throw conflict("Um preço mudou. Volte à sacola e confirme o novo valor.");
        }
        var pricing=pricing(customer,subtotal(lines),input.endereco(),input.cupom(),true);
        var quote=pricing.quote();
        if (quote.total().compareTo(input.total())!=0) throw conflict("Os valores mudaram. Calcule o total novamente.");
        api.db.update("UPDATE cliente SET cpf_indice=? WHERE id=?",identity.cpfIndex(input.cpf()),customer);
        Address address=input.endereco();
        var stored=api.rows("""
            SELECT id FROM endereco WHERE cliente_id=? AND cep=? AND logradouro=? AND numero=?
                AND complemento <=> ? AND bairro=? AND cidade=? AND uf=? AND destinatario=? LIMIT 1
            """,customer,address.cep().replace("-",""),address.logradouro(),address.numero(),address.complemento(),
            address.bairro(),address.cidade(),address.uf(),address.destinatario());
        if (stored.isEmpty()) api.db.update("""
            INSERT INTO endereco (cliente_id,cep,logradouro,numero,complemento,bairro,cidade,uf,destinatario)
            VALUES (?,?,?,?,?,?,?,?,?)
            """,customer,address.cep().replace("-",""),address.logradouro(),address.numero(),address.complemento(),
            address.bairro(),address.cidade(),address.uf(),address.destinatario());
        var expires=LocalDateTime.now(ZoneOffset.UTC).plusMinutes(reserveMinutes);
        long order=createOrder(customer,null,null,input.chave(),"ONLINE","ENTREGA","AGUARDANDO_PAGAMENTO",quote,
            api.json(Map.of("nome",actor.nome(),"email",actor.email())),api.json(address),expires);
        history(order,null,"AGUARDANDO_PAGAMENTO",actor.id(),"CLIENTE",null);
        long payment=api.insert("""
            INSERT INTO pagamento (pedido_id,provedor,metodo,status,valor,chave_idempotencia,expira_em)
            VALUES (?,'DEMO',?,'PENDENTE',?,?,?)
            """,order,input.metodo(),quote.total(),key(),expires);
        api.db.update("""
            INSERT INTO entrega (pedido_id,regra_frete_id,status,prazo_previsto) VALUES (?,?,'PENDENTE',?)
            """,order,pricing.freight().regraId(),LocalDate.now(ZoneId.of("America/Sao_Paulo")).plusDays(quote.prazoDias()));
        for (var line : saveLines(order,lines,quote.desconto(),false).entrySet()) {
            var item=line.getKey();
            api.db.update("INSERT INTO reserva_estoque (pedido_item_id,quantidade,status,expira_em) VALUES (?,?,'ATIVA',?)",line.getValue(),item.quantity(),expires);
            catalog.move(item.variant(),order,actor.id(),"RESERVA",0,item.quantity(),null);
        }
        if (pricing.coupon()!=null) {
            api.db.update("UPDATE cupom_cliente SET status='RESERVADO' WHERE id=?",pricing.coupon().id());
            api.db.update("INSERT INTO uso_cupom (cupom_id,pedido_id,status,desconto) VALUES (?,?,'RESERVADO',?)",
                pricing.coupon().id(),order,quote.desconto());
        }
        api.audit(actor.id(),"CRIAR","pedido",order,null,Map.of("total",quote.total(),"pagamentoId",payment),null);
        return order(order);
    }

    List<Map<String,Object>> existing(UUID key) {
        return api.rows("SELECT id,cliente_id,funcionario_id,canal FROM pedido WHERE chave_idempotencia=?",key.toString());
    }

    TreeMap<Long,Integer> quantities(List<Quantity> input) {
        var result=new TreeMap<Long,Integer>();
        for (var item : input) if (result.putIfAbsent(item.variacaoId(),item.quantidade())!=null) throw bad("Envie cada variação apenas uma vez.");
        return result;
    }

    List<Line> lockLines(SortedMap<Long,Integer> quantities) {
        if (quantities.isEmpty()) throw bad("Adicione pelo menos um produto.");
        var productIds=new TreeSet<Long>();
        for (long variant : quantities.keySet()) productIds.add(id(api.one("SELECT produto_id FROM variacao WHERE id=?",variant),"produto_id"));
        for (long product : productIds) api.one("SELECT id FROM produto WHERE id=? FOR UPDATE",product);
        var lines=new ArrayList<Line>();
        for (var entry : quantities.entrySet()) {
            long variant=entry.getKey();
            catalog.lockStock(variant);
            var row=catalog.variant(variant);
            var name=str(row,"nome");
            if (!flag(row,"ativo") || cash(row,"preco")==null || entry.getValue()>count(row,"disponivel")) {
                throw conflict("Estoque insuficiente para "+name+" ("+str(row,"sku")+").");
            }
            lines.add(new Line(variant,name,str(row,"sku"),entry.getValue(),cash(row,"preco"),cash(row,"custo")));
        }
        return lines;
    }

    BigDecimal subtotal(List<Line> lines) { return lines.stream().map(Line::total).reduce(ZERO,BigDecimal::add); }

    long createOrder(Long customer,Long staff,Long session,UUID key,String channel,String mode,String state,Quote quote,
                     String buyer,String address,LocalDateTime expires) {
        String number="VR-"+UUID.randomUUID().toString().replace("-","").substring(0,12).toUpperCase(Locale.ROOT);
        return api.insert("""
            INSERT INTO pedido (numero,cliente_id,funcionario_id,sessao_caixa_id,chave_idempotencia,canal,modalidade,status,
                subtotal,desconto_total,frete,total,cliente_snapshot,endereco_snapshot,reserva_expira_em)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
            """,number,customer,staff,session,key.toString(),channel,mode,state,quote.subtotal(),quote.desconto(),
            quote.frete(),quote.total(),buyer,address,expires);
    }

    Map<Line,Long> saveLines(long order,List<Line> lines,BigDecimal discount,boolean finalCost) {
        var result=new LinkedHashMap<Line,Long>();
        BigDecimal subtotal=subtotal(lines);
        BigDecimal cumulative=ZERO;
        BigDecimal allocated=ZERO;
        for (var line : lines) {
            cumulative=cumulative.add(line.total());
            BigDecimal target=subtotal.signum()==0 ? ZERO : cumulative.multiply(discount).divide(subtotal,2,RoundingMode.HALF_UP);
            BigDecimal share=target.subtract(allocated);
            allocated=target;
            long item=api.insert("""
                INSERT INTO pedido_item (pedido_id,variacao_id,sku_snapshot,nome_snapshot,atributos_snapshot,quantidade,
                    preco_unitario,desconto_rateado,total,custo_unitario_snapshot) VALUES (?,?,?,?,?,?,?,?,?,?)
                """,order,line.variant(),line.sku(),line.name(),api.json(catalog.values(line.variant())),line.quantity(),
                line.unit(),share,line.total().subtract(share),finalCost ? line.cost() : null);
            result.put(line,item);
        }
        return result;
    }

    Map<String,Object> lockOrder(long id) {
        return api.one("SELECT id,cliente_id,canal,status,reserva_expira_em<=UTC_TIMESTAMP(6) AS expirou FROM pedido WHERE id=? FOR UPDATE",id);
    }

    Map<String,Object> order(long id) {
        var order=api.one("""
            SELECT id,numero,canal,status,subtotal,desconto_total AS desconto,frete,total,
                criado_em AS criadoEm,reserva_expira_em AS expiraEm FROM pedido WHERE id=?
            """,id);
        order.put("itens",api.rows("""
            SELECT id,variacao_id AS variacaoId,sku_snapshot AS sku,nome_snapshot AS nome,quantidade,preco_unitario AS preco,total
            FROM pedido_item WHERE pedido_id=? ORDER BY id
            """,id));
        order.put("historico",api.rows("""
            SELECT novo AS status,origem,motivo,ocorrido_em AS ocorridoEm FROM pedido_status_historico WHERE pedido_id=? ORDER BY id
            """,id));
        order.put("pagamentos",api.rows("SELECT metodo,provedor,status,valor FROM pagamento WHERE pedido_id=? ORDER BY id",id));
        order.put("entrega",api.rows("SELECT status,rastreio,prazo_previsto AS prazoPrevisto FROM entrega WHERE pedido_id=?",id).stream().findFirst().orElse(null));
        return order;
    }

    List<Map<String,Object>> forCustomer(Identity.Actor actor) {
        return api.rows("SELECT id FROM pedido WHERE cliente_id=? ORDER BY id DESC LIMIT 60",customer(actor))
            .stream().map(row -> order(id(row,"id"))).toList();
    }

    List<Map<String,Object>> forManagement() {
        return api.rows("""
            SELECT p.id,p.numero,p.canal,p.status,p.total,p.criado_em AS criadoEm,u.nome AS cliente
            FROM pedido p LEFT JOIN cliente c ON c.id=p.cliente_id LEFT JOIN usuario u ON u.id=c.usuario_id
            ORDER BY p.id DESC LIMIT 150
            """);
    }

    Map<String,Object> managementOrder(long id) {
        var result=order(id);
        var snapshot=api.one("SELECT endereco_snapshot AS endereco,cliente_snapshot AS cliente FROM pedido WHERE id=?",id);
        result.putAll(snapshot);
        return result;
    }

    @Transactional
    public Map<String,Object> resolve(Identity.Actor actor,long id,Resolution input) {
        long customer=customer(actor);
        long cart=cartId(customer,true);
        var row=lockOrder(id);
        if (!Objects.equals(row.get("cliente_id"),customer) || !str(row,"canal").equals("ONLINE")) throw missing("Pedido não encontrado.");
        if (!str(row,"status").equals("AGUARDANDO_PAGAMENTO")) return order(id);
        if (flag(row,"expirou")) {
            cancel(row,actor.id(),"EXPIRADO","Reserva expirou");
            return order(id);
        }
        if (!input.resultado().equals("APROVAR")) {
            cancel(row,actor.id(),input.resultado().equals("RECUSAR") ? "RECUSADO" : "CANCELADO","Simulação de pagamento");
            return order(id);
        }
        api.db.update("UPDATE pagamento SET status='APROVADO',aprovado_em=UTC_TIMESTAMP(6) WHERE pedido_id=? AND status='PENDENTE'",id);
        api.db.update("""
            UPDATE reserva_estoque r JOIN pedido_item i ON i.id=r.pedido_item_id SET r.expira_em=NULL
            WHERE i.pedido_id=? AND r.status='ATIVA'
            """,id);
        api.db.update("UPDATE pedido SET pago_em=UTC_TIMESTAMP(6),reserva_expira_em=NULL WHERE id=?",id);
        couponState(id,"CONSUMIDO","CONSUMIDO");
        for (var item : api.rows("SELECT variacao_id,quantidade FROM pedido_item WHERE pedido_id=? ORDER BY variacao_id",id)) {
            api.db.update("DELETE FROM carrinho_item WHERE carrinho_id=? AND variacao_id=? AND quantidade<=?",cart,id(item,"variacao_id"),count(item,"quantidade"));
            api.db.update("UPDATE carrinho_item SET quantidade=quantidade-? WHERE carrinho_id=? AND variacao_id=?",count(item,"quantidade"),cart,id(item,"variacao_id"));
        }
        setState(row,"AGUARDANDO_ACEITE",actor.id(),"DEMO",null);
        api.db.update("INSERT INTO notificacao (pedido_id,titulo,mensagem) VALUES (?,'Pedido pago','Um pedido online está aguardando aceite.')",id);
        return order(id);
    }

    @Transactional
    public void expire(long id) {
        var row=lockOrder(id);
        if (str(row,"status").equals("AGUARDANDO_PAGAMENTO") && flag(row,"expirou")) cancel(row,null,"EXPIRADO","Reserva expirou");
    }

    void cancel(Map<String,Object> row,Long actor,String paymentState,String reason) {
        long order=id(row,"id");
        reservationChanges(order,actor,false);
        api.db.update("UPDATE pagamento SET status=? WHERE pedido_id=? AND status='PENDENTE'",paymentState,order);
        api.db.update("UPDATE entrega SET status='CANCELADA' WHERE pedido_id=?",order);
        api.db.update("UPDATE pedido SET reserva_expira_em=NULL WHERE id=?",order);
        couponState(order,"LIBERADO","DISPONIVEL");
        setState(row,"CANCELADO",actor,"SISTEMA",reason);
    }

    void couponState(long order,String use,String coupon) {
        api.db.update("""
            UPDATE uso_cupom uc JOIN cupom_cliente c ON uc.cupom_id=c.id
            SET uc.status=?,c.status=? WHERE uc.pedido_id=?
            """,use,coupon,order);
    }

    void reservationChanges(long order,Long actor,boolean dispatch) {
        var reservations=api.rows("""
            SELECT r.id,i.id AS itemId,i.variacao_id,r.quantidade FROM reserva_estoque r JOIN pedido_item i ON i.id=r.pedido_item_id
            WHERE i.pedido_id=? AND r.status='ATIVA' ORDER BY i.variacao_id
            """,order);
        for (var row : reservations) {
            long variant=id(row,"variacao_id");
            var stock=catalog.lockStock(variant);
            int quantity=count(row,"quantidade");
            if (dispatch) api.db.update("UPDATE pedido_item SET custo_unitario_snapshot=? WHERE id=?",cash(stock,"custo_medio"),id(row,"itemId"));
            catalog.move(variant,order,actor,dispatch ? "SAIDA" : "LIBERACAO",dispatch ? -quantity : 0,-quantity,null);
            api.db.update("UPDATE reserva_estoque SET status=?,expira_em=NULL WHERE id=?",dispatch ? "CONSUMIDA" : "LIBERADA",id(row,"id"));
        }
    }

    @Transactional
    public Map<String,Object> transition(Identity.Actor actor,long id,Transition input) {
        var row=lockOrder(id);
        String current=str(row,"status");
        String next=input.status();
        if (!str(row,"canal").equals("ONLINE")) throw bad("O pedido não é de entrega online.");
        if (current.equals(next)) return managementOrder(id);
        var allowed=Map.of("AGUARDANDO_ACEITE","ACEITO","ACEITO","EM_PREPARO","EM_PREPARO","A_CAMINHO","A_CAMINHO","ENTREGUE");
        if (!next.equals(allowed.get(current))) throw conflict("Esta mudança de status não é permitida.");
        if (!api.rows("SELECT id FROM pos_venda WHERE pedido_id=? AND tipo='CANCELAMENTO' AND status='SOLICITADO'",id).isEmpty()) {
            throw conflict("Resolva primeiro a solicitação de cancelamento.");
        }
        if (next.equals("A_CAMINHO")) {
            reservationChanges(id,actor.id(),true);
            api.db.update("UPDATE entrega SET status=?,despachado_em=UTC_TIMESTAMP(6),rastreio=? WHERE pedido_id=?",next,input.rastreio(),id);
        }
        if (next.equals("ENTREGUE")) {
            api.db.update("UPDATE entrega SET status=?,entregue_em=UTC_TIMESTAMP(6) WHERE pedido_id=?",next,id);
            api.db.update("UPDATE pedido SET concluido_em=UTC_TIMESTAMP(6) WHERE id=?",id);
        }
        setState(row,next,actor.id(),"GESTAO",null);
        return managementOrder(id);
    }

    void history(long order,String before,String after,Long user,String source,String reason) {
        api.db.update("""
            INSERT INTO pedido_status_historico (pedido_id,anterior,novo,usuario_id,origem,motivo) VALUES (?,?,?,?,?,?)
            """,order,before,after,user,source,reason);
    }

    void setState(Map<String,Object> row,String next,Long user,String source,String reason) {
        long order=id(row,"id");
        String before=str(row,"status");
        api.db.update("UPDATE pedido SET status=? WHERE id=?",next,order);
        history(order,before,next,user,source,reason);
        api.audit(user,"STATUS","pedido",order,Map.of("status",before),Map.of("status",next),reason);
        if (row.get("cliente_id")!=null) api.db.update("""
            INSERT INTO notificacao (usuario_id,pedido_id,titulo,mensagem)
            SELECT usuario_id,?,'Pedido atualizado',? FROM cliente WHERE id=?
            """,order,next,row.get("cliente_id"));
    }
}

@Component
class ReservationExpiry {
    private final Api api;
    private final Orders orders;

    ReservationExpiry(Api api, Orders orders) {
        this.api = api;
        this.orders = orders;
    }

    @Scheduled(fixedDelay=15000)
    void release() {
        for (var row : api.rows("""
            SELECT id FROM pedido WHERE status='AGUARDANDO_PAGAMENTO' AND reserva_expira_em<=UTC_TIMESTAMP(6)
            ORDER BY reserva_expira_em LIMIT 100
            """)) orders.expire(id(row,"id"));
    }
}
