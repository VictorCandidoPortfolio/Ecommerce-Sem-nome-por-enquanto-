package br.com.virarua;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.*;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static br.com.virarua.Api.*;
import static br.com.virarua.Identity.require;

@RestController
@RequestMapping("/api/gestao")
class AdminController {
    private static final ZoneId BRASIL=ZoneId.of("America/Sao_Paulo");
    private final Catalog catalog;
    private final Orders orders;
    private final Register register;
    private final AfterSales afterSales;
    private final Api api;

    AdminController(Catalog catalog, Orders orders, Register register, AfterSales afterSales, Api api) {
        this.catalog = catalog;
        this.orders = orders;
        this.register = register;
        this.afterSales = afterSales;
        this.api = api;
    }

    record Named(@NotBlank @Size(max=100) String nome,@NotBlank @Size(max=100) @Pattern(regexp="[a-z0-9]+(?:-[a-z0-9]+)*") String slug,
        @Positive Long paiId) {}
    record Supplier(@NotBlank @Size(max=100) String nome,@Email @Size(max=254) String email) {}

    @GetMapping("/referencias")
    Map<String,Object> refs(@AuthenticationPrincipal Identity.Actor actor) {
        require(actor,"CATALOGO");
        return catalog.references();
    }

    @GetMapping("/produtos")
    List<Map<String,Object>> products(@AuthenticationPrincipal Identity.Actor actor) {
        require(actor,"CATALOGO");
        return catalog.products(true);
    }

    @PostMapping("/produtos")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String,Long> create(@AuthenticationPrincipal Identity.Actor actor,@Valid @RequestBody Catalog.ProductInput input) {
        require(actor,"CATALOGO");
        return Map.of("id",catalog.saveProduct(actor,null,input));
    }

    @PutMapping("/produtos/{id}")
    Map<String,Long> update(@AuthenticationPrincipal Identity.Actor actor,@PathVariable long id,@Valid @RequestBody Catalog.ProductInput input) {
        require(actor,"CATALOGO");
        return Map.of("id",catalog.saveProduct(actor,id,input));
    }

    @PostMapping("/produtos/{id}/variacoes")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String,Long> variant(@AuthenticationPrincipal Identity.Actor actor,@PathVariable long id,@Valid @RequestBody Catalog.VariantInput input) {
        require(actor,"CATALOGO");
        return Map.of("id",catalog.saveVariant(actor,id,null,input));
    }

    @PutMapping("/produtos/{id}/variacoes/{variant}")
    Map<String,Long> variantUpdate(@AuthenticationPrincipal Identity.Actor actor,@PathVariable long id,@PathVariable long variant,
        @Valid @RequestBody Catalog.VariantInput input) {
        require(actor,"CATALOGO");
        return Map.of("id",catalog.saveVariant(actor,id,variant,input));
    }

    @PostMapping("/categorias")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String,Long> category(@AuthenticationPrincipal Identity.Actor actor,@Valid @RequestBody Named input) {
        require(actor,"CATALOGO");
        if (input.paiId()!=null) api.one("SELECT id FROM categoria WHERE id=? AND ativo=TRUE",input.paiId());
        return Map.of("id",api.insert("INSERT INTO categoria (nome,slug,pai_id) VALUES (?,?,?)",input.nome(),input.slug(),input.paiId()));
    }

    @PostMapping("/fornecedores")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String,Long> supplier(@AuthenticationPrincipal Identity.Actor actor,@Valid @RequestBody Supplier input) {
        require(actor,"CATALOGO");
        return Map.of("id",api.insert("INSERT INTO fornecedor (nome,email) VALUES (?,?)",input.nome(),input.email()));
    }

    @PostMapping("/estoque/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void adjust(@AuthenticationPrincipal Identity.Actor actor,@PathVariable long id,@Valid @RequestBody Catalog.StockInput input) {
        require(actor,"ESTOQUE");
        catalog.adjust(actor,id,input);
    }

    @GetMapping("/estoque")
    List<Map<String,Object>> stock(@AuthenticationPrincipal Identity.Actor actor) {
        require(actor,"ESTOQUE");
        return catalog.products(true);
    }

    @GetMapping("/estoque/{id}/movimentos")
    List<Map<String,Object>> stockLog(@AuthenticationPrincipal Identity.Actor actor,@PathVariable long id) {
        require(actor,"ESTOQUE");
        return api.rows("""
            SELECT me.tipo,me.delta_fisico AS fisico,me.delta_reservado AS reservado,me.motivo,
                me.created_at AS criadoEm,u.nome AS responsavel
            FROM movimento_estoque me LEFT JOIN usuario u ON u.id=me.usuario_id
            WHERE me.variacao_id=? ORDER BY me.id DESC LIMIT 100
            """,id);
    }

    @PutMapping("/banner")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void banner(@AuthenticationPrincipal Identity.Actor actor,@Valid @RequestBody Catalog.BannerInput input) {
        require(actor,"CATALOGO");
        catalog.banner(actor,input);
    }

    @GetMapping("/pedidos")
    List<Map<String,Object>> orders(@AuthenticationPrincipal Identity.Actor actor) {
        require(actor,"PEDIDOS");
        return orders.forManagement();
    }

    @GetMapping("/pedidos/{id}")
    Map<String,Object> order(@AuthenticationPrincipal Identity.Actor actor,@PathVariable long id) {
        require(actor,"PEDIDOS");
        return orders.managementOrder(id);
    }

    @PostMapping("/pedidos/{id}/status")
    Map<String,Object> transition(@AuthenticationPrincipal Identity.Actor actor,@PathVariable long id,@Valid @RequestBody Orders.Transition input) {
        require(actor,"PEDIDOS");
        return orders.transition(actor,id,input);
    }

    @GetMapping("/pos-venda")
    List<Map<String,Object>> requests(@AuthenticationPrincipal Identity.Actor actor) {
        require(actor,"PEDIDOS");
        return afterSales.requests(null);
    }

    @PostMapping("/pos-venda/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decide(@AuthenticationPrincipal Identity.Actor actor,@PathVariable long id,@Valid @RequestBody AfterSales.Decision input) {
        require(actor,"PEDIDOS");
        afterSales.decide(actor,id,input);
    }

    @GetMapping("/caixa")
    Map<String,Object> register(@AuthenticationPrincipal Identity.Actor actor) {
        require(actor,"CAIXA");
        return register.session();
    }

    @GetMapping("/pdv/catalogo")
    List<Map<String,Object>> posCatalog(@AuthenticationPrincipal Identity.Actor actor) {
        require(actor,"CAIXA");
        var products=catalog.products(true);
        return products.stream().filter(p -> flag(p,"ativo")).toList();
    }

    @PostMapping("/caixa/abrir")
    Map<String,Object> open(@AuthenticationPrincipal Identity.Actor actor,@Valid @RequestBody Register.Open input) {
        require(actor,"CAIXA");
        return register.open(actor,input);
    }

    @PostMapping("/caixa/movimento")
    Map<String,Object> movement(@AuthenticationPrincipal Identity.Actor actor,@Valid @RequestBody Register.Movement input) {
        require(actor,"CAIXA");
        return register.movement(actor,input);
    }

    @PostMapping("/caixa/fechar")
    Map<String,Object> close(@AuthenticationPrincipal Identity.Actor actor,@Valid @RequestBody Register.Close input) {
        require(actor,"CAIXA");
        return register.close(actor,input);
    }

    @PostMapping("/pdv/vendas")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String,Object> sell(@AuthenticationPrincipal Identity.Actor actor,@Valid @RequestBody Register.Sale input) {
        require(actor,"CAIXA");
        return register.sell(actor,input);
    }

    @GetMapping("/dashboard")
    Map<String,Object> dashboard(@RequestParam(defaultValue="30") @Min(1) @Max(365) int dias) {
        LocalDate today=LocalDate.now(BRASIL);
        var start=utcStart(today.minusDays(dias-1L));
        var end=utcStart(today.plusDays(1));
        return Map.of("hoje",sales(utcStart(today),end),"periodo",sales(start,end),
            "canais",api.rows("""
                SELECT canal,COUNT(*) AS pedidos,COALESCE(SUM(total),0) AS valor FROM pedido
                WHERE pago_em>=? AND pago_em<? GROUP BY canal
                """,start,end),
            "destaques",api.rows("""
                SELECT i.nome_snapshot AS nome,SUM(i.quantidade) AS unidades FROM pedido_item i JOIN pedido p ON p.id=i.pedido_id
                WHERE p.pago_em>=? AND p.pago_em<? AND p.status<>'CANCELADO' GROUP BY i.nome_snapshot ORDER BY unidades DESC LIMIT 8
                """,start,end),
            "baixoEstoque",api.rows("""
                SELECT p.nome,v.sku,e.fisico-e.reservado AS disponivel FROM estoque e
                JOIN variacao v ON v.id=e.variacao_id JOIN produto p ON p.id=v.produto_id
                WHERE p.ativo=TRUE AND v.ativo=TRUE AND e.fisico-e.reservado<=e.limite_baixo ORDER BY disponivel,v.sku LIMIT 20
                """),
            "aguardandoAceite",id(api.one("SELECT COUNT(*) AS total FROM pedido WHERE status='AGUARDANDO_ACEITE'"),"total"));
    }

    private LocalDateTime utcStart(LocalDate day) {
        return LocalDateTime.ofInstant(day.atStartOfDay(BRASIL).toInstant(),ZoneOffset.UTC);
    }

    private Map<String,Object> sales(LocalDateTime start,LocalDateTime end) {
        var totals=api.one("""
            SELECT COUNT(*) AS pedidos,COALESCE(SUM(subtotal),0.00) AS bruto,
                COALESCE(SUM(desconto_total),0.00) AS descontos,COALESCE(SUM(frete),0.00) AS frete,COALESCE(SUM(total),0.00) AS pago
            FROM pedido WHERE pago_em>=? AND pago_em<?
            """,start,end);
        totals.putAll(api.one("""
            SELECT COALESCE(SUM(r.valor),0.00) AS reembolsos FROM reembolso r
            WHERE r.status='PROCESSADO' AND r.criado_em>=? AND r.criado_em<?
            """,start,end));
        totals.putAll(api.one("""
            SELECT COALESCE(SUM(i.quantidade*i.custo_unitario_snapshot),0.00) AS custoConhecido,
                COALESCE(SUM(IF(i.custo_unitario_snapshot IS NULL,i.quantidade,0)),0) AS unidadesSemCusto
            FROM pedido_item i JOIN pedido p ON p.id=i.pedido_id WHERE p.concluido_em>=? AND p.concluido_em<?
            """,start,end));
        return totals;
    }

    @GetMapping(value="/vendas.csv",produces="text/csv;charset=UTF-8")
    ResponseEntity<String> csv(@RequestParam(defaultValue="30") @Min(1) @Max(365) int dias,
        @RequestParam(defaultValue="TODOS") @Pattern(regexp="TODOS|ONLINE|PDV") String canal) {
        LocalDate today=LocalDate.now(BRASIL);
        var rows=api.rows("""
            SELECT numero,canal,status,subtotal,desconto_total,frete,total,pago_em FROM pedido
            WHERE pago_em>=? AND pago_em<? AND (?='TODOS' OR canal=?) ORDER BY pago_em DESC
            """,utcStart(today.minusDays(dias-1L)),utcStart(today.plusDays(1)),canal,canal);
        var fields=List.of("numero","canal","status","subtotal","desconto_total","frete","total","pago_em");
        String body=String.join(";",fields)+"\r\n"+rows.stream()
            .map(row -> fields.stream().map(field -> str(row,field)).collect(Collectors.joining(";")))
            .collect(Collectors.joining("\r\n"));
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
            .header("Content-Disposition","attachment; filename=vendas-vira-rua.csv").body(body);
    }

    @GetMapping("/auditoria")
    List<Map<String,Object>> audit() {
        return api.rows("""
            SELECT a.id,a.acao,a.entidade,a.entidade_id AS entidadeId,a.motivo,a.ocorrido_em AS ocorridoEm,u.nome
            FROM auditoria a LEFT JOIN usuario u ON u.id=a.usuario_id ORDER BY a.id DESC LIMIT 100
            """);
    }
}
