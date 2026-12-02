package br.com.virarua;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
class StoreController {
    private final Orders orders;
    private final AfterSales afterSales;
    private final Api api;

    StoreController(Orders orders, AfterSales afterSales, Api api) {
        this.orders = orders;
        this.afterSales = afterSales;
        this.api = api;
    }

    @GetMapping("/frete")
    Orders.Freight freight(@RequestParam @Size(max=9) String cep,
        @RequestParam(defaultValue="São Paulo") @Size(max=80) String cidade,@RequestParam(defaultValue="SP") @Size(max=2) String uf,
        @RequestParam(defaultValue="") @Size(max=80) String bairro,
        @RequestParam(defaultValue="0") @PositiveOrZero @Digits(integer=12,fraction=2) BigDecimal subtotal) {
        return orders.freight(cep,cidade,uf,bairro,subtotal);
    }

    @GetMapping("/carrinho")
    List<Map<String,Object>> cart(@AuthenticationPrincipal Identity.Actor actor) { return orders.cart(actor); }

    @PutMapping("/carrinho")
    List<Map<String,Object>> update(@AuthenticationPrincipal Identity.Actor actor,@Valid @RequestBody Orders.CartChange input) {
        return orders.changeCart(actor,input,false);
    }

    @PostMapping("/carrinho/mesclar")
    List<Map<String,Object>> merge(@AuthenticationPrincipal Identity.Actor actor,@Valid @RequestBody Orders.CartChange input) {
        return orders.changeCart(actor,input,true);
    }

    @PostMapping("/checkout/cotacao")
    Orders.Quote quote(@AuthenticationPrincipal Identity.Actor actor,@Valid @RequestBody Orders.QuoteInput input) {
        return orders.quote(actor,input);
    }

    @PostMapping("/checkout")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String,Object> checkout(@AuthenticationPrincipal Identity.Actor actor,@Valid @RequestBody Orders.Checkout input) {
        return orders.checkout(actor,input);
    }

    @GetMapping("/pedidos")
    List<Map<String,Object>> orders(@AuthenticationPrincipal Identity.Actor actor) { return orders.forCustomer(actor); }

    @PostMapping("/pedidos/{id}/pagamento-demo")
    Map<String,Object> payment(@AuthenticationPrincipal Identity.Actor actor,@PathVariable long id,@Valid @RequestBody Orders.Resolution input) {
        return orders.resolve(actor,id,input);
    }

    @GetMapping("/pos-venda")
    List<Map<String,Object>> requests(@AuthenticationPrincipal Identity.Actor actor) { return afterSales.requests(actor); }

    @PostMapping("/pedidos/{id}/pos-venda")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String,Object> request(@AuthenticationPrincipal Identity.Actor actor,@PathVariable long id,@Valid @RequestBody AfterSales.Request input) {
        return afterSales.request(actor,id,input);
    }

    @GetMapping("/notificacoes")
    List<Map<String,Object>> notifications(@AuthenticationPrincipal Identity.Actor actor) {
        return api.rows("""
            SELECT id,pedido_id AS pedidoId,titulo,mensagem,lida_em AS lidaEm,criado_em AS criadoEm
            FROM notificacao WHERE usuario_id=? ORDER BY id DESC LIMIT 50
            """,actor.id());
    }

    @PostMapping("/notificacoes/{id}/ler")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void read(@AuthenticationPrincipal Identity.Actor actor,@PathVariable long id) {
        api.db.update("UPDATE notificacao SET lida_em=COALESCE(lida_em,UTC_TIMESTAMP(6)) WHERE id=? AND usuario_id=?",id,actor.id());
    }
}
