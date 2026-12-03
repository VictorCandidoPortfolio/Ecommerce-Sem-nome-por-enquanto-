package br.com.virarua.service;

import br.com.virarua.dto.VariacaoDto.*;
import br.com.virarua.dto.ReferenciasCatalogoDto.Attribute;
import br.com.virarua.entity.*;
import br.com.virarua.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import br.com.virarua.model.Actor;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;
import static br.com.virarua.exception.ApiException.*;

@Service
@Transactional(readOnly = true)
public class VariacaoService {
    private final VariacaoRepository variacoes;
    private final ValorAtributoRepository valores;
    private final VariacaoValorRepository opcoes;
    private final EstoqueRepository estoques;
    private final ProdutoService produtos;
    private final EstoqueService estoque;
    private final AuditoriaService audit;

    VariacaoService(VariacaoRepository variacoes,
        ValorAtributoRepository valores,
        VariacaoValorRepository opcoes,
        EstoqueRepository estoques,
        ProdutoService produtos,
        EstoqueService estoque,
        AuditoriaService audit) {
        this.variacoes = variacoes;
        this.valores = valores;
        this.opcoes = opcoes;
        this.estoques = estoques;
        this.produtos = produtos;
        this.estoque = estoque;
        this.audit = audit;
    }

    static Attribute attribute(ValorAtributo value, Long variantId) {
        return new Attribute(value.getId(), value.getAtributo().getId(), value.getAtributo().getNome(), value.getValor(), variantId);
    }

    List<AttributeValue> values(long variant) {
        return opcoes.findOptions(List.of(variant)).stream()
            .map(option -> new AttributeValue(option.getAtributo().getNome(), option.getValor().getValor())).toList();
    }

    @Transactional
    public long saveVariant(Actor actor, long productId, Long variantId, VariantInput input) {
        Produto product = produtos.lockProduct(productId);
        Variacao variant = variantId == null ? new Variacao() : variacoes.findByIdAndProduto_Id(variantId, productId)
            .orElseThrow(() -> missing("Registro não encontrado."));
        VariantSnapshot before = variantId == null ? null
            : new VariantSnapshot(variantId, variant.getSku(), variant.getPreco(), variant.isAtivo());
        validateVariant(product, variantId, input);
        var selectedValues = selectedValues(input.valores());
        validateCombination(productId, variantId, selectedValues);

        variant.setProduto(product);
        variant.setSku(input.sku());
        variant.setCodigoBarras(input.codigoBarras() == null || input.codigoBarras().isBlank() ? null : input.codigoBarras().strip());
        variant.setPreco(input.preco());
        variant.setAtivo(input.ativo());

        if (variantId == null) {
            variacoes.save(variant);
            Estoque stock = new Estoque();
            stock.setVariacao(variant);
            stock.setLimiteBaixo(input.limiteBaixo());
            estoques.save(stock);
        } else {
            estoque.lockStock(variantId).setLimiteBaixo(input.limiteBaixo());
        }
        replaceOptions(variant, selectedValues.values());
        audit.record(actor.id(), before == null ? "CRIAR" : "EDITAR", "variacao", variant.getId(), before, input, null);
        return variant.getId();
    }

    private void validateVariant(Produto product, Long variantId, VariantInput input) {
        if (input.ativo() && input.preco() == null && product.getPrecoBase() == null) {
            throw bad("Informe o preço desta variação.");
        }
        if (variantId != null && !input.ativo() && product.isAtivo()
                && !variacoes.existsByProduto_IdAndIdNotAndAtivoTrue(product.getId(), variantId)) {
            throw bad("Desative o produto antes de desativar a última variação.");
        }
    }

    private Map<Long, ValorAtributo> selectedValues(List<Long> ids) {
        var selected = new TreeMap<Long, ValorAtributo>();
        for (long id : ids) {
            ValorAtributo value = valores.findById(id).orElseThrow(() -> missing("Registro não encontrado."));
            if (selected.putIfAbsent(value.getAtributo().getId(), value) != null) {
                throw bad("Escolha um valor por atributo.");
            }
        }
        return selected;
    }

    private void validateCombination(long productId, Long variantId, Map<Long, ValorAtributo> selectedValues) {
        var others = variacoes.findByProduto_IdAndIdNot(productId, variantId == null ? 0L : variantId);
        if (others.isEmpty()) return;
        var currentValues = opcoes.findOptions(others.stream().map(Variacao::getId).toList()).stream()
            .collect(Collectors.groupingBy(option -> option.getVariacao().getId(),
                Collectors.mapping(option -> option.getValor().getId(), Collectors.toList())));
        var selectedIds = selectedValues.values().stream().map(ValorAtributo::getId).toList();
        for (Variacao other : others) {
            if (currentValues.getOrDefault(other.getId(), List.of()).equals(selectedIds)) {
                throw conflict("Já existe uma variação com esta combinação.");
            }
        }
    }

    private void replaceOptions(Variacao variant, Collection<ValorAtributo> selectedValues) {
        opcoes.deleteVariantValues(variant.getId());
        for (ValorAtributo value : selectedValues) {
            opcoes.save(new VariacaoValor(variant, value));
        }
    }

    private record VariantSnapshot(long id, String sku, BigDecimal preco, boolean ativo) {}
}
