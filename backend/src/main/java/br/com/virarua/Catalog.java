package br.com.virarua;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

import static br.com.virarua.Api.*;

@Service
public class Catalog {
    public record ProductInput(@NotBlank @Size(max=100) String nome,
        @NotBlank @Pattern(regexp="[a-z0-9]+(?:-[a-z0-9]+)*") @Size(max=110) String slug,
        @NotBlank @Size(max=5000) String descricao, @Positive Long marcaId, @Positive Long fornecedorId,
        @DecimalMin("0.01") @Digits(integer=10,fraction=2) BigDecimal precoBase,
        boolean ativo, boolean destaque, @NotEmpty @Size(max=20) List<@NotNull @Positive Long> categorias,
        @NotNull @Size(max=20) List<@NotNull @Positive Long> colecoes,
        @NotNull @Size(max=12) List<@NotBlank @Pattern(regexp="/media/[a-zA-Z0-9._-]+|https://[^\\s]+") @Size(max=255) String> imagens) {}
    public record VariantInput(@NotBlank @Size(max=60) String sku, @Size(max=60) String codigoBarras,
        @DecimalMin("0.01") @Digits(integer=10,fraction=2) BigDecimal preco, boolean ativo,
        @NotNull @Size(max=20) List<@NotNull @Positive Long> valores, @Min(0) @Max(999999) int limiteBaixo) {}
    public record StockInput(@Min(-999999) @Max(999999) int quantidade, @NotBlank @Size(max=255) String motivo,
        @PositiveOrZero @Digits(integer=10,fraction=6) BigDecimal custoEntrada) {}
    public record BannerInput(@NotBlank @Size(max=100) String titulo,
        @NotBlank @Pattern(regexp="/media/[a-zA-Z0-9._-]+|https://[^\\s]+") @Size(max=255) String imagem, boolean ativo) {}

    private final Api api;

    Catalog(Api api) { this.api = api; }

    Map<String, Object> references() {
        return Map.of(
            "categorias", api.rows("SELECT id,nome,slug,pai_id AS paiId FROM categoria WHERE ativo=TRUE ORDER BY ordem,id"),
            "marcas", api.rows("SELECT id,nome FROM marca ORDER BY nome"),
            "colecoes", api.rows("SELECT id,nome,slug FROM colecao ORDER BY nome"),
            "fornecedores", api.rows("SELECT id,nome FROM fornecedor ORDER BY nome"),
            "atributos", api.rows("""
                SELECT a.id AS atributoId,a.nome,v.id,v.valor FROM atributo a JOIN valor_atributo v ON v.atributo_id=a.id ORDER BY a.id,v.id
                """));
    }

    @Transactional(readOnly=true)
    List<Map<String, Object>> products(boolean admin) {
        var products = api.rows("""
            SELECT p.id,p.nome,p.slug,p.descricao,p.preco_base AS precoBase,p.ativo,p.destaque,
                p.marca_id AS marcaId,m.nome AS marca,p.fornecedor_id AS fornecedorId
            FROM produto p LEFT JOIN marca m ON m.id=p.marca_id WHERE (? OR p.ativo=TRUE) ORDER BY p.destaque DESC,p.id
            """, admin);
        var images = group(api.rows("SELECT produto_id,objeto_key FROM produto_imagem ORDER BY ordem"),"produto_id");
        var categories = group(api.rows("""
            SELECT pc.produto_id,c.id,c.nome,c.slug FROM produto_categoria pc
            JOIN categoria c ON c.id=pc.categoria_id WHERE c.ativo=TRUE ORDER BY c.ordem,c.id
            """),"produto_id");
        var collections = group(api.rows("""
            SELECT pc.produto_id,c.id,c.nome,c.slug FROM produto_colecao pc JOIN colecao c ON c.id=pc.colecao_id ORDER BY c.id
            """),"produto_id");
        var variants = group(api.rows("""
            SELECT v.produto_id,v.id,v.sku,v.codigo_barras AS codigoBarras,v.preco AS precoProprio,
                COALESCE(v.preco,p.preco_base) AS preco,v.ativo,e.fisico,e.reservado,e.fisico-e.reservado AS disponivel,
                e.custo_medio AS custo,e.limite_baixo AS limiteBaixo
            FROM variacao v JOIN produto p ON p.id=v.produto_id JOIN estoque e ON e.variacao_id=v.id
            WHERE (? OR (v.ativo=TRUE AND p.ativo=TRUE)) ORDER BY v.id
            """,admin),"produto_id");
        var attributes = group(api.rows("""
            SELECT vv.variacao_id,a.id AS atributoId,a.nome,va.id,va.valor
            FROM variacao_valor vv JOIN valor_atributo va ON va.id=vv.valor_id
            JOIN atributo a ON a.id=vv.atributo_id ORDER BY a.id
            """),"variacao_id");
        for (var product : products) {
            long id = id(product,"id");
            product.put("imagens",images.getOrDefault(id,List.of()).stream().map(row -> str(row,"objeto_key")).toList());
            product.put("categorias",categories.getOrDefault(id,List.of()));
            product.put("colecoes",collections.getOrDefault(id,List.of()));
            var options = variants.getOrDefault(id,List.of());
            for (var variant : options) {
                variant.put("atributos",attributes.getOrDefault(id(variant,"id"),List.of()));
                if (!admin) {
                    for (String field : List.of("fisico","reservado","custo","limiteBaixo","codigoBarras","precoProprio")) variant.remove(field);
                }
            }
            if (!admin) product.remove("fornecedorId");
            product.put("variacoes",options);
            var prices = options.stream().map(row -> cash(row,"preco")).filter(Objects::nonNull).toList();
            product.put("menorPreco",prices.stream().min(BigDecimal::compareTo).orElse(null));
            product.put("maiorPreco",prices.stream().max(BigDecimal::compareTo).orElse(null));
            product.put("disponivel",options.stream().mapToInt(row -> count(row,"disponivel")).sum());
        }
        return products;
    }

    Map<Long, List<Map<String, Object>>> group(List<Map<String,Object>> rows, String field) {
        Map<Long,List<Map<String,Object>>> grouped = new HashMap<>();
        for (var row : rows) grouped.computeIfAbsent(id(row,field), ignored -> new ArrayList<>()).add(row);
        return grouped;
    }

    Map<String, Object> variant(long id) {
        return api.one("""
            SELECT v.id,v.sku,p.nome,p.ativo AND v.ativo AS ativo, COALESCE(v.preco,p.preco_base) AS preco,
                e.fisico,e.reservado,e.fisico-e.reservado AS disponivel,e.custo_medio AS custo
            FROM variacao v JOIN produto p ON p.id=v.produto_id JOIN estoque e ON e.variacao_id=v.id WHERE v.id=?
            """, id);
    }

    List<Map<String, Object>> values(long variant) {
        return api.rows("""
            SELECT a.nome,va.valor FROM variacao_valor vv JOIN valor_atributo va ON va.id=vv.valor_id
            JOIN atributo a ON a.id=vv.atributo_id WHERE vv.variacao_id=? ORDER BY a.id
            """, variant);
    }

    Map<String,Object> banner() {
        return api.one("SELECT titulo,objeto_key AS imagem,ativo FROM banner WHERE id=1");
    }

    @Transactional
    void banner(Identity.Actor actor, BannerInput input) {
        var before = banner();
        api.db.update("UPDATE banner SET titulo=?,objeto_key=?,ativo=? WHERE id=1",input.titulo(),input.imagem(),input.ativo());
        api.audit(actor.id(),"EDITAR","banner",1,before,input,null);
    }

    @Transactional
    long saveProduct(Identity.Actor actor, Long productId, ProductInput input) {
        var before = productId == null ? null : api.one("SELECT id,nome,preco_base,ativo FROM produto WHERE id=? FOR UPDATE", productId);
        if (input.marcaId() != null) api.one("SELECT id FROM marca WHERE id=?",input.marcaId());
        if (input.fornecedorId() != null) api.one("SELECT id FROM fornecedor WHERE id=?",input.fornecedorId());
        for (long category : new TreeSet<>(input.categorias())) api.one("SELECT id FROM categoria WHERE id=? AND ativo=TRUE",category);
        for (long collection : new TreeSet<>(input.colecoes())) api.one("SELECT id FROM colecao WHERE id=?",collection);
        long product;
        if (productId == null) {
            if (input.ativo()) throw bad("Cadastre uma variação antes de ativar o produto.");
            product = api.insert("""
                INSERT INTO produto (nome,slug,descricao,marca_id,fornecedor_id,preco_base,ativo,destaque) VALUES (?,?,?,?,?,?,?,?)
                """, input.nome(),input.slug(),input.descricao(),input.marcaId(),input.fornecedorId(),input.precoBase(),input.ativo(),input.destaque());
        } else {
            product = productId;
            var variants = api.rows("SELECT preco FROM variacao WHERE produto_id=? AND ativo=TRUE", product);
            if (input.ativo() && variants.isEmpty()) throw bad("Cadastre uma variação ativa antes de publicar.");
            if (input.precoBase() == null && variants.stream().anyMatch(row -> row.get("preco") == null)) {
                throw bad("Informe o preço base ou preencha o preço de todas as variações ativas.");
            }
            api.db.update("""
                UPDATE produto SET nome=?,slug=?,descricao=?,marca_id=?,fornecedor_id=?,preco_base=?,ativo=?,destaque=? WHERE id=?
                """, input.nome(),input.slug(),input.descricao(),input.marcaId(),input.fornecedorId(),input.precoBase(),input.ativo(),input.destaque(),product);
        }
        api.db.update("DELETE FROM produto_categoria WHERE produto_id=?",product);
        for (long category : new TreeSet<>(input.categorias())) api.db.update("INSERT INTO produto_categoria VALUES (?,?)",product,category);
        api.db.update("DELETE FROM produto_colecao WHERE produto_id=?",product);
        for (long collection : new TreeSet<>(input.colecoes())) api.db.update("INSERT INTO produto_colecao VALUES (?,?)",product,collection);
        api.db.update("DELETE FROM produto_imagem WHERE produto_id=?",product);
        for (int i=0; i<input.imagens().size(); i++) api.db.update("INSERT INTO produto_imagem (produto_id,objeto_key,ordem) VALUES (?,?,?)",product,input.imagens().get(i),i);
        api.audit(actor.id(),before == null ? "CRIAR" : "EDITAR","produto",product,before,input,null);
        return product;
    }

    @Transactional
    long saveVariant(Identity.Actor actor, long product, Long variant, VariantInput input) {
        var p = api.one("SELECT id,ativo,preco_base FROM produto WHERE id=? FOR UPDATE",product);
        var before = variant == null ? null : api.one("SELECT id,sku,preco,ativo FROM variacao WHERE id=? AND produto_id=?",variant,product);
        if (input.ativo() && input.preco() == null && p.get("preco_base") == null) throw bad("Informe o preço desta variação.");
        if (variant != null && !input.ativo() && Boolean.TRUE.equals(p.get("ativo")) &&
            api.rows("SELECT id FROM variacao WHERE produto_id=? AND id<>? AND ativo=TRUE",product,variant).isEmpty()) {
            throw bad("Desative o produto antes de desativar a última variação.");
        }
        Map<Long,Long> attributes = new TreeMap<>();
        for (long value : input.valores()) {
            var record = api.one("SELECT atributo_id FROM valor_atributo WHERE id=?",value);
            if (attributes.putIfAbsent(id(record,"atributo_id"),value) != null) throw bad("Escolha um valor por atributo.");
        }
        for (var other : api.rows("SELECT id FROM variacao WHERE produto_id=? AND id<>?",product,variant == null ? 0 : variant)) {
            var values = api.db.queryForList("SELECT valor_id FROM variacao_valor WHERE variacao_id=? ORDER BY atributo_id",Long.class,id(other,"id"));
            if (values.equals(new ArrayList<>(attributes.values()))) throw conflict("Já existe uma variação com esta combinação.");
        }
        String barcode = input.codigoBarras() == null || input.codigoBarras().isBlank() ? null : input.codigoBarras().strip();
        long result;
        if (variant == null) {
            result = api.insert("INSERT INTO variacao (produto_id,sku,codigo_barras,preco,ativo) VALUES (?,?,?,?,?)",
                product,input.sku(),barcode,input.preco(),input.ativo());
            api.db.update("INSERT INTO estoque (variacao_id,limite_baixo) VALUES (?,?)",result,input.limiteBaixo());
        } else {
            result = variant;
            api.db.update("UPDATE variacao SET sku=?,codigo_barras=?,preco=?,ativo=? WHERE id=?",
                input.sku(),barcode,input.preco(),input.ativo(),result);
            api.db.update("UPDATE estoque SET limite_baixo=? WHERE variacao_id=?",input.limiteBaixo(),result);
        }
        api.db.update("DELETE FROM variacao_valor WHERE variacao_id=?",result);
        for (var attribute : attributes.entrySet()) api.db.update("INSERT INTO variacao_valor VALUES (?,?,?)",result,attribute.getKey(),attribute.getValue());
        api.audit(actor.id(),before == null ? "CRIAR" : "EDITAR","variacao",result,before,input,null);
        return result;
    }

    @Transactional
    void adjust(Identity.Actor actor, long id, StockInput input) {
        var before = lockStock(id);
        int physical = count(before,"fisico");
        int result = physical + input.quantidade();
        if (input.quantidade() == 0 || result < count(before,"reservado") || result > 999999) {
            throw bad("O ajuste deve manter o saldo físico entre o reservado e 999.999.");
        }
        BigDecimal cost = cash(before,"custo_medio");
        if (input.quantidade() > 0) {
            BigDecimal incoming = input.custoEntrada();
            cost = physical == 0 ? incoming : cost == null || incoming == null ? null
                : cost.multiply(BigDecimal.valueOf(physical)).add(incoming.multiply(BigDecimal.valueOf(input.quantidade())))
                    .divide(BigDecimal.valueOf(result),6,RoundingMode.HALF_UP);
        }
        api.db.update("UPDATE estoque SET custo_medio=? WHERE variacao_id=?",cost,id);
        move(id,null,actor.id(),input.quantidade() > 0 ? "ENTRADA" : "AJUSTE",input.quantidade(),0,input.motivo());
        api.audit(actor.id(),"AJUSTAR","estoque",id,before,lockStock(id),input.motivo());
    }

    Map<String,Object> lockStock(long id) {
        return api.one("SELECT fisico,reservado,custo_medio FROM estoque WHERE variacao_id=? FOR UPDATE",id);
    }

    void move(long variant, Long order, Long user, String type, int physical, int reserved, String reason) {
        api.db.update("UPDATE estoque SET fisico=fisico+?,reservado=reservado+? WHERE variacao_id=?",physical,reserved,variant);
        api.db.update("""
            INSERT INTO movimento_estoque (variacao_id,pedido_id,usuario_id,tipo,delta_fisico,delta_reservado,motivo)
            VALUES (?,?,?,?,?,?,?)
            """,variant,order,user,type,physical,reserved,reason);
    }
}

@RestController
@RequestMapping("/api/catalogo")
class CatalogController {
    private final Catalog catalog;

    CatalogController(Catalog catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/produtos")
    List<Map<String,Object>> products() { return catalog.products(false); }

    @GetMapping("/filtros")
    Map<String,Object> references() {
        var refs = new LinkedHashMap<>(catalog.references());
        refs.remove("fornecedores");
        return refs;
    }

    @GetMapping("/banner")
    Map<String,Object> banner() { return catalog.banner(); }
}
