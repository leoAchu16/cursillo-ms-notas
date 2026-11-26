package org.cursillo.cursillomsfeaturea.exceptions;

import jakarta.persistence.EntityNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

// ResponseEntityExceptionHandler responde 400, 404, 405, etc. a los errores propios de Spring MVC
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNotFound(EntityNotFoundException ex) {
        log.warn("Recurso no encontrado: {}", ex.getMessage());
        return armarRespuesta(HttpStatus.NOT_FOUND, "No encontrado", ex.getMessage());
    }

    // Reglas del negocio que no se cumplen (validaciones del service)
    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<Map<String, Object>> handleBadRequest(BadRequestException ex) {
        log.warn("Petición rechazada: {}", ex.getMessage());
        return armarRespuesta(HttpStatus.BAD_REQUEST, "Petición inválida", ex.getMessage());
    }

    // Rechazos de @PreAuthorize
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> handleAccessDenied(AccessDeniedException ex) {
        log.warn("Acceso denegado por rol: {}", ex.getMessage());
        return armarRespuesta(HttpStatus.FORBIDDEN, "Acceso denegado", "No tenés permisos para realizar esta acción.");
    }

    // Datos que la base rechaza: campos obligatorios vacíos, textos muy largos o referencias inexistentes
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> handleDataIntegrity(DataIntegrityViolationException ex) {
        log.warn("Datos rechazados por la base: {}", ex.getMessage());
        return armarRespuesta(HttpStatus.BAD_REQUEST, "Petición inválida", "Los datos enviados no son válidos.");
    }

    //Ocultamiento de fallos
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGenericException(Exception ex) {
        // registramos el error técnico
        log.error("Error crítico interno del servidor: ", ex);
        return armarRespuesta(HttpStatus.INTERNAL_SERVER_ERROR, "Error Interno",
                "Ha ocurrido un error inesperado en el sistema. Por favor, contacte al administrador.");
    }

    private ResponseEntity<Map<String, Object>> armarRespuesta(HttpStatus status, String error, String mensaje) {
        Map<String, Object> response = new HashMap<>();
        response.put("timestamp", LocalDateTime.now());
        response.put("error", error);
        response.put("mensaje", mensaje);
        response.put("status", status.value());
        return new ResponseEntity<>(response, status);
    }
}
