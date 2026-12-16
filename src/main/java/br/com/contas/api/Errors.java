package br.com.contas.api;

import org.springframework.http.*;
import org.springframework.web.bind.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import java.util.*;

@RestControllerAdvice
public class Errors {
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String,Object>> status(ResponseStatusException ex) {
        return ResponseEntity.status(ex.getStatusCode()).body(Map.of("message",Objects.toString(ex.getReason(),"Erro")));
    }
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String,Object>> validation(MethodArgumentNotValidException ex) {
        var fields=ex.getBindingResult().getFieldErrors().stream()
            .map(e->e.getField()+" "+e.getDefaultMessage()).toList();
        return ResponseEntity.badRequest().body(Map.of("message","Dados inválidos.","fields",fields));
    }
    @ExceptionHandler({IllegalArgumentException.class,HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class,MissingServletRequestParameterException.class})
    public ResponseEntity<Map<String,Object>> bad(Exception ex) {
        String message=ex instanceof IllegalArgumentException && !(ex instanceof MethodArgumentTypeMismatchException)
            ? ex.getMessage() : "Parâmetro ou JSON inválido.";
        return ResponseEntity.badRequest().body(Map.of("message",Objects.toString(message,"Dados inválidos.")));
    }
}
