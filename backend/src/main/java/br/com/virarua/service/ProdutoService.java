package br.com.virarua.service;

import br.com.virarua.dto.ProdutoDto.*;
import br.com.virarua.dto.VariacaoDto.Variant;
import br.com.virarua.dto.ReferenciasCatalogoDto.*;
import br.com.virarua.entity.*;
import br.com.virarua.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import br.com.virarua.model.Actor;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;
import com.fasterxml.jackson.annotation.JsonProperty;
import static br.com.virarua.exception.ApiException.*;
import static br.com.virarua.service.VariacaoService.attribute;

@Service
@Transactional(readOnly = true)
public class ProdutoService {
    private final ProdutoRepository produtos;
    private final ProdutoImagemRepository imagens;
    private final EstoqueRepository estoques;
    private final VariacaoRepository variacoes;
    private final CategoriaRepository categorias;
    private final ColecaoRepository colecoes;
    private final MarcaRepository marcas;
    private final FornecedorRepository fornecedores;
    private final VariacaoValorRepository opcoes;
    private final AuditoriaService audit;

    ProdutoService(ProdutoRepository produtos,
        ProdutoImagemRepository imagens,
        EstoqueRepository estoques,
        VariacaoRepository variacoes,
        CategoriaRepository categorias,
        ColecaoRepository colecoes,
        MarcaRepository marcas,
        FornecedorRepository fornecedores,
        VariacaoValorRepository opcoes,
        AuditoriaService audit) {
        this.produtos = produtos;
        this.imagens = imagens;
        this.estoques = estoques;
        this.variacoes = variacoes;
        this.categorias = categorias;
        this.colecoes = colecoes;
        this.marcas = marcas;
        this.fornecedores = fornecedores;
        this.opcoes = opcoes;
        this.audit = audit;
    }

    public List<Product> products(boolean admin) {
        List<Produto> catalog = produtos.findCatalog(admin);
        if (catalog.isEmpty()) return List.of();

        var productIds = catalog.stream().map(Produto::getId).toList();
        var imagesByProduct = imagens.findByProduto_IdInOrderByProduto_IdAscOrdemAsc(productIds).stream()
            .collect(Collectors.groupingBy(image -> image.getProduto().getId(),
                Collectors.mapping(ProdutoImagem::getObjetoKey, Collectors.toList())));
        var stock = estoques.findCatalogStock(productIds, admin);
        var attributes = optionsByVariant(stock.stream().map(item -> item.getVariacao().getId()).toList());
        var variantsByProduct = stock.stream().collect(Collectors.groupingBy(item -> item.getVariacao().getProduto().getId(),
            Collectors.mapping(item -> variantDto(item, attributes.getOrDefault(item.getVariacao().getId(), List.of()), admin),
                Collectors.toList())));
        return catalog.stream().map(product -> productDto(product,
            imagesByProduct.getOrDefault(product.getId(), List.of()),
            variantsByProduct.getOrDefault(product.getId(), List.of()), admin)).toList();
    }

    private Map<Long, List<Attribute>> optionsByVariant(List<Long> variantIds) {
        if (variantIds.isEmpty()) return Map.of();
        return opcoes.findOptions(variantIds).stream().collect(Collectors.groupingBy(option -> option.getVariacao().getId(),
            Collectors.mapping(option -> attribute(option.getValor(), option.getVariacao().getId()), Collectors.toList())));
    }

    public List<Product> posProducts() {
        return products(true).stream().filter(Product::ativo).toList();
    }

    private Product productDto(Produto product, List<String> images, List<Variant> variants, boolean admin) {
        long id = product.getId();
        List<Reference> categories = product.getCategorias().stream().filter(Categoria::isAtivo)
            .map(category -> new Reference(category.getId(), category.getNome(), category.getSlug(), null, null, id)).toList();
        List<Reference> collections = product.getColecoes().stream()
            .map(collection -> new Reference(collection.getId(), collection.getNome(), collection.getSlug(), null, null, id)).toList();
        var prices = variants.stream().map(Variant::preco).filter(Objects::nonNull).toList();
        Marca brand = product.getMarca();
        Fornecedor supplier = product.getFornecedor();
        return new Product(id, product.getNome(), product.getSlug(), product.getDescricao(), product.getPrecoBase(),
            product.isAtivo(), product.isDestaque(), brand == null ? null : brand.getId(), brand == null ? null : brand.getNome(),
            admin && supplier != null ? supplier.getId() : null, images, categories, collections, variants,
            prices.stream().min(BigDecimal::compareTo).orElse(null), prices.stream().max(BigDecimal::compareTo).orElse(null),
            variants.stream().mapToInt(Variant::disponivel).sum());
    }

    private Variant variantDto(Estoque stock, List<Attribute> attributes, boolean admin) {
        Variacao variant = stock.getVariacao();
        return new Variant(variant.getId(), variant.getSku(), admin ? variant.getCodigoBarras() : null,
            admin ? variant.getPreco() : null, variant.precoEfetivo(), variant.isAtivo(),
            admin ? stock.getFisico() : null, admin ? stock.getReservado() : null, stock.getDisponivel(),
            admin ? stock.getCustoMedio() : null, admin ? stock.getLimiteBaixo() : null, variant.getProduto().getId(), attributes);
    }

    @Transactional
    public long saveProduct(Actor actor, Long productId, ProductInput input) {
        Produto product = productId == null ? new Produto() : lockProduct(productId);
        ProductSnapshot before = productId == null ? null
            : new ProductSnapshot(productId, product.getNome(), product.getPrecoBase(), product.isAtivo());

        Marca brand = input.marcaId() == null ? null
            : marcas.findById(input.marcaId()).orElseThrow(() -> missing("Registro não encontrado."));
        Fornecedor supplier = input.fornecedorId() == null ? null
            : fornecedores.findById(input.fornecedorId()).orElseThrow(() -> missing("Registro não encontrado."));
        List<Categoria> categories = new TreeSet<>(input.categorias()).stream().map(id -> categorias.findByIdAndAtivoTrue(id)
            .orElseThrow(() -> missing("Registro não encontrado."))).toList();
        List<Colecao> collections = new TreeSet<>(input.colecoes()).stream()
            .map(id -> colecoes.findById(id).orElseThrow(() -> missing("Registro não encontrado."))).toList();
        validateProduct(productId, input);

        product.setNome(input.nome());
        product.setSlug(input.slug());
        product.setDescricao(input.descricao());
        product.setMarca(brand);
        product.setFornecedor(supplier);
        product.setPrecoBase(input.precoBase());
        product.setAtivo(input.ativo());
        product.setDestaque(input.destaque());
        product.getCategorias().clear();
        product.getCategorias().addAll(categories);
        product.getColecoes().clear();
        product.getColecoes().addAll(collections);
        if (productId == null) produtos.save(product);

        replaceImages(product, input.imagens());
        audit.record(actor.id(), before == null ? "CRIAR" : "EDITAR", "produto", product.getId(), before, input, null);
        return product.getId();
    }

    private void validateProduct(Long productId, ProductInput input) {
        if (productId == null) {
            if (input.ativo()) throw bad("Cadastre uma variação antes de ativar o produto.");
            return;
        }
        List<Variacao> activeVariants = variacoes.findByProduto_IdAndAtivoTrue(productId);
        if (input.ativo() && activeVariants.isEmpty()) throw bad("Cadastre uma variação ativa antes de publicar.");
        if (input.precoBase() == null && activeVariants.stream().anyMatch(variant -> variant.getPreco() == null)) {
            throw bad("Informe o preço base ou preencha o preço de todas as variações ativas.");
        }
    }

    private void replaceImages(Produto product, List<String> imageUrls) {
        imagens.deleteProductImages(product.getId());
        for (int index = 0; index < imageUrls.size(); index++) {
            ProdutoImagem image = new ProdutoImagem();
            image.setProduto(product);
            image.setObjetoKey(imageUrls.get(index));
            image.setOrdem(index);
            imagens.save(image);
        }
    }

    Produto lockProduct(long id) {
        return produtos.lockById(id).orElseThrow(() -> missing("Registro não encontrado."));
    }

    private record ProductSnapshot(long id, String nome, @JsonProperty("preco_base") BigDecimal precoBase, boolean ativo) {}
}
