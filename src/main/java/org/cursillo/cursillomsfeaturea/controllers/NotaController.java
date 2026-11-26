package org.cursillo.cursillomsfeaturea.controllers;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.cursillo.commons.dto.NotaDTO;
import org.cursillo.cursillomsfeaturea.security.UsuarioActual;
import org.cursillo.cursillomsfeaturea.services.NotaService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/notas")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Notas", description = "API para la gestión de las calificaciones de los alumnos")
public class NotaController {

    private final NotaService notaService;
    private final UsuarioActual usuarioActual;

    @PostMapping
    @PreAuthorize("hasAnyRole('PROFESOR', 'SECRETARIA')")
    @Operation(summary = "Registrar una nueva nota para un alumno en un examen")
    public ResponseEntity<NotaDTO> crearNota(@RequestBody NotaDTO dto) {
        log.info("Endpoint POST /api/notas llamado");
        return new ResponseEntity<>(notaService.crear(dto), HttpStatus.CREATED);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('PROFESOR', 'SECRETARIA')")
    @Operation(summary = "Modificar una nota existente")
    public ResponseEntity<NotaDTO> actualizarNota(@PathVariable Integer id, @RequestBody NotaDTO dto) {
        log.info("Endpoint PUT /api/notas/{} llamado", id);
        return ResponseEntity.ok(notaService.actualizar(id, dto));
    }

    @PutMapping("/batch")
    @PreAuthorize("hasAnyRole('PROFESOR', 'SECRETARIA')")
    @Operation(summary = "Actualizar múltiples notas simultáneamente")
    public ResponseEntity<List<NotaDTO>> actualizarNotasMasivas(@RequestBody List<NotaDTO> dtos) {
        log.info("Endpoint PUT /api/notas/batch llamado para {} registros", dtos.size());
        return ResponseEntity.ok(notaService.actualizarMasivo(dtos));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ALUMNO', 'PROFESOR', 'SECRETARIA')")
    @Operation(summary = "Obtener los detalles de una nota específica")
    public ResponseEntity<NotaDTO> obtenerNota(@PathVariable Integer id) {
        log.info("Endpoint GET /api/notas/{} llamado", id);
        NotaDTO nota = notaService.buscarPorId(id);
        // El chequeo va acá y no en el service porque buscarPorId está cacheado (@Cacheable):
        // la caché es compartida entre usuarios. Se responde 404 para no revelar que existe.
        if (usuarioActual.esSoloAlumno() && !usuarioActual.esDuenho(nota.getIdAlumno())) {
            throw new EntityNotFoundException("Nota no encontrada o inactiva");
        }
        return ResponseEntity.ok(nota);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ALUMNO', 'PROFESOR', 'SECRETARIA')")
    @Operation(summary = "Listar todas las notas (paginado)")
    public ResponseEntity<Page<NotaDTO>> listarNotas(Pageable pageable) {
        log.info("Endpoint GET /api/notas llamado");
        return ResponseEntity.ok(notaService.listarTodos(pageable));
    }

    @GetMapping("/mias")
    @PreAuthorize("hasRole('ALUMNO')")
    @Operation(summary = "Listar las notas del alumno logueado (paginado)")
    public ResponseEntity<Page<NotaDTO>> listarMisNotas(Pageable pageable) {
        log.info("Endpoint GET /api/notas/mias llamado");
        return ResponseEntity.ok(notaService.listarMias(pageable));
    }

    @GetMapping("/buscar")
    @PreAuthorize("hasAnyRole('ALUMNO', 'PROFESOR', 'SECRETARIA')")
    @Operation(summary = "Filtrar notas por ID de Examen (y opcionalmente por nombre de alumno)")
    public ResponseEntity<Page<NotaDTO>> buscarNotasPorExamen(
            @RequestParam Integer idExamen,
            @RequestParam(required = false) String nombre,
            Pageable pageable) {
        log.info("Endpoint GET /api/notas/buscar llamado con idExamen: {} y nombre: {}", idExamen, nombre);
        return ResponseEntity.ok(notaService.buscarPorExamen(idExamen, nombre, pageable));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('SECRETARIA')")
    @Operation(summary = "Eliminar (borrado lógico) una nota")
    public ResponseEntity<Void> eliminarNota(@PathVariable Integer id) {
        log.info("Endpoint DELETE /api/notas/{} llamado", id);
        notaService.eliminarLogico(id);
        return ResponseEntity.noContent().build();
    }
}