package br.com.contas.service;
import br.com.contas.domain.AuditEvent;
import br.com.contas.repo.AuditRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import java.time.Instant;

@Service
public class AuditService {
    private final AuditRepository repo;
    private final ObjectMapper json;
    public AuditService(AuditRepository repo,ObjectMapper json) { this.repo=repo; this.json=json; }
    private String encode(Object value) {
        if (value==null) return null;
        try {
            String result=json.writeValueAsString(value);
            if (result.length()>16000) throw new IllegalArgumentException("Registro de auditoria muito grande.");
            return result;
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) { throw new IllegalStateException(e); }
    }
    public void record(String action,String detail) { record(action,detail,null,null); }
    // Called within the same transaction as the mutation.
    public void record(String action,String detail,Object before,Object after) {
        var auth=SecurityContextHolder.getContext().getAuthentication();
        AuditEvent e=new AuditEvent(); e.time=Instant.now();
        e.actor=auth==null?"system":auth.getName(); e.action=action; e.detail=detail;
        e.beforeState=encode(before); e.afterState=encode(after); repo.save(e);
    }
}
