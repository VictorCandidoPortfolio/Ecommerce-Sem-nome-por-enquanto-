package br.com.virarua.service;

import br.com.virarua.dto.CategoriaDto.*;
import br.com.virarua.entity.*;
import br.com.virarua.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import br.com.virarua.model.Actor;
import java.util.*;
import java.util.stream.Collectors;
import static br.com.virarua.exception.ApiException.*;

@Service
@Transactional(readOnly = true)
public class CategoriaService {
    private final CategoriaRepository categorias;
    private final AuditoriaService audit;

    CategoriaService(CategoriaRepository categorias,
        AuditoriaService audit) {
        this.categorias = categorias;
        this.audit = audit;
    }

    public List<CategoryEntry> categories() {
        return categorias.findAllByOrderByNomeAscIdAsc().stream().map(this::categoryEntry).toList();
    }

    private CategoryEntry categoryEntry(Categoria category) {
        return new CategoryEntry(category.getId(), category.getNome(), category.getSlug(), parentId(category),
            category.isAtivo(), category.getImagem());
    }

    private Long parentId(Categoria category) {
        return category.getPai() == null ? null : category.getPai().getId();
    }

    @Transactional
    public long createCategory(CategoryInput input) {
        Categoria category = new Categoria();
        category.setNome(input.nome());
        category.setSlug(input.slug());
        if (input.paiId() != null) category.setPai(activeCategory(input.paiId()));
        category.setImagem(input.removerImagem() ? null : input.imagem());
        return categorias.save(category).getId();
    }

    @Transactional
    public long updateCategory(Actor actor, long categoryId, CategoryInput input) {
        var hierarchy = categorias.lockHierarchy().stream().collect(Collectors.toMap(Categoria::getId, category -> category));
        Categoria category = hierarchy.get(categoryId);
        if (category == null) throw missing("Categoria não encontrada.");
        CategoryEntry before = categoryEntry(category);

        Categoria parent = hierarchy.get(input.paiId());
        if (input.paiId() != null && !Objects.equals(input.paiId(), before.paiId())) {
            validateParent(categoryId, parent, hierarchy);
        }
        category.setPai(parent);
        category.setNome(input.nome());
        category.setSlug(input.slug());
        if (input.removerImagem()) {
            category.setImagem(null);
        } else if (input.imagem() != null) {
            category.setImagem(input.imagem());
        }

        audit.record(actor.id(), "EDITAR", "categoria", categoryId, before, categoryEntry(category), null);
        return categoryId;
    }

    private void validateParent(long categoryId, Categoria parent, Map<Long, Categoria> hierarchy) {
        if (parent == null || !parent.isAtivo()) throw bad("Selecione uma categoria superior ativa.");
        var visited = new HashSet<Long>();
        while (parent != null) {
            if (parent.getId() == categoryId || !visited.add(parent.getId())) {
                throw bad("Selecione uma categoria superior fora da hierarquia desta categoria.");
            }
            parent = hierarchy.get(parentId(parent));
        }
    }

    private Categoria activeCategory(long id) {
        return categorias.findByIdAndAtivoTrue(id).orElseThrow(() -> missing("Registro não encontrado."));
    }
}
