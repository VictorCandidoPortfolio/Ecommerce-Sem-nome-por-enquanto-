package br.com.virarua.service;

import br.com.virarua.dto.FornecedorDto.*;
import br.com.virarua.entity.*;
import br.com.virarua.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import br.com.virarua.model.Actor;
import java.util.*;
import static br.com.virarua.exception.ApiException.*;

@Service
@Transactional(readOnly = true)
public class FornecedorService {
    private final FornecedorRepository fornecedores;
    private final AuditoriaService audit;

    FornecedorService(FornecedorRepository fornecedores,
        AuditoriaService audit) {
        this.fornecedores = fornecedores;
        this.audit = audit;
    }

    public List<SupplierEntry> suppliers() {
        return fornecedores.findAllByOrderByNomeAscIdAsc().stream().map(this::supplierEntry).toList();
    }

    private SupplierEntry supplierEntry(Fornecedor supplier) {
        return new SupplierEntry(supplier.getId(), supplier.getNome(), supplier.getEmail());
    }

    @Transactional
    public long createSupplier(Supplier input) {
        Fornecedor supplier = new Fornecedor();
        supplier.setNome(input.nome());
        supplier.setEmail(input.email());
        return fornecedores.save(supplier).getId();
    }

    @Transactional
    public long updateSupplier(Actor actor, long supplierId, Supplier input) {
        Fornecedor supplier = fornecedores.lockById(supplierId).orElseThrow(() -> missing("Registro não encontrado."));
        var before = supplierEntry(supplier);
        supplier.setNome(input.nome());
        supplier.setEmail(input.email());
        audit.record(actor.id(), "EDITAR", "fornecedor", supplierId, before, supplierEntry(supplier), null);
        return supplierId;
    }
}
