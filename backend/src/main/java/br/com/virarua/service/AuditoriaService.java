package br.com.virarua.service;

import br.com.virarua.dto.AuditoriaDto.AuditEntry;
import br.com.virarua.entity.Auditoria;
import br.com.virarua.repository.AuditoriaRepository;
import br.com.virarua.repository.UsuarioRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AuditoriaService {
    private final AuditoriaRepository auditoria;
    private final UsuarioRepository usuarios;
    private final ObjectMapper json;

    AuditoriaService(AuditoriaRepository auditoria, UsuarioRepository usuarios, ObjectMapper json) {
        this.auditoria = auditoria;
        this.usuarios = usuarios;
        this.json = json;
    }

    @Transactional
    public void record(Long userId, String action, String entity, long entityId, Object before, Object after, String reason) {
        Auditoria registro = new Auditoria();
        if (userId != null) {
            registro.setUsuario(usuarios.getReferenceById(userId));
        }
        registro.setAcao(action);
        registro.setEntidade(entity);
        registro.setEntidadeId(entityId);
        registro.setAnterior(serialize(before));
        registro.setPosterior(serialize(after));
        registro.setMotivo(reason);
        auditoria.save(registro);
    }

    @Transactional(readOnly = true)
    public List<AuditEntry> list() {
        return auditoria.findRecent().stream().map(entry -> new AuditEntry(entry.getId(), entry.getAcao(), entry.getEntidade(),
            entry.getEntidadeId(), entry.getMotivo(), entry.getOcorridoEm(),
            entry.getUsuario() == null ? null : entry.getUsuario().getNome())).toList();
    }

    private String serialize(Object value) {
        if (value == null) return null;
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Não foi possível serializar o registro de auditoria.", exception);
        }
    }
}
