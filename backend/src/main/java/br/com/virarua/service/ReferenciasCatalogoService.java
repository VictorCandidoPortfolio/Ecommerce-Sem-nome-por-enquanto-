package br.com.virarua.service;

import br.com.virarua.dto.ReferenciasCatalogoDto.*;
import br.com.virarua.entity.*;
import br.com.virarua.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import static br.com.virarua.service.VariacaoService.attribute;

@Service
@Transactional(readOnly = true)
public class ReferenciasCatalogoService {
    private final CategoriaRepository categorias;
    private final MarcaRepository marcas;
    private final ColecaoRepository colecoes;
    private final FornecedorRepository fornecedores;
    private final ValorAtributoRepository valores;

    ReferenciasCatalogoService(CategoriaRepository categorias,
        MarcaRepository marcas,
        ColecaoRepository colecoes,
        FornecedorRepository fornecedores,
        ValorAtributoRepository valores) {
        this.categorias = categorias;
        this.marcas = marcas;
        this.colecoes = colecoes;
        this.fornecedores = fornecedores;
        this.valores = valores;
    }

    public References references(boolean admin) {
        var categories = categorias.findByAtivoTrueOrderByOrdemAscIdAsc().stream()
            .map(category -> new Reference(category.getId(), category.getNome(), category.getSlug(),
                category.getPai() == null ? null : category.getPai().getId(), category.getImagem(), null)).toList();
        var brands = marcas.findAllByOrderByNomeAsc().stream()
            .map(brand -> new Reference(brand.getId(), brand.getNome(), null, null, null, null)).toList();
        var collections = colecoes.findAllByOrderByNomeAsc().stream()
            .map(collection -> new Reference(collection.getId(), collection.getNome(), collection.getSlug(), null, null, null)).toList();
        var suppliers = admin ? fornecedores.findAllByOrderByNomeAscIdAsc().stream()
            .map(supplier -> new Reference(supplier.getId(), supplier.getNome(), null, null, null, null)).toList() : null;
        var attributes = valores.findOptions().stream().map(value -> attribute(value, null)).toList();
        return new References(categories, brands, collections, suppliers, attributes);
    }
}
