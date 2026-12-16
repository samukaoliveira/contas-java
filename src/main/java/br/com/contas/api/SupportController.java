package br.com.contas.api;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.nio.file.*;
import java.util.Map;

@RestController
public class SupportController {
    private final String apk, version;
    private final int code;
    public SupportController(@Value("${contas.apk-path:}") String apk,
                             @Value("${contas.version-name:}") String version,
                             @Value("${contas.version-code:0}") int code) {
        this.apk=apk; this.version=version; this.code=code;
    }
    @GetMapping("/health") public Map<String,String> health() { return Map.of("status","UP"); }
    private Path file() {
        if (apk.isBlank() || !Files.isRegularFile(Path.of(apk)))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Atualização não configurada.");
        return Path.of(apk);
    }
    @GetMapping("/api/app-update")
    public Map<String,Object> update() {
        file(); return Map.of("versionCode",code,"versionName",version,"apkUrl","/api/app-update/apk");
    }
    @GetMapping("/api/app-update/apk")
    public ResponseEntity<FileSystemResource> apk() {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM)
            .header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=update.apk")
            .body(new FileSystemResource(file()));
    }
}
