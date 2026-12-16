package br.com.contas.api;
import br.com.contas.security.WorkspaceRegistry.Identity;
import org.springframework.web.bind.annotation.*;

@RestController
public class WorkspaceController {
    @GetMapping("/api/me") public Identity me(@RequestAttribute("contas.identity") Identity identity) { return identity; }
}
