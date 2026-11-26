package org.cursillo.cursillomsfeaturea.controllers;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.cursillo.commons.dto.ExamenDTO;
import org.cursillo.commons.dto.NotaDTO;
import org.cursillo.cursillomsfeaturea.dto.CargaNotaDTO;
import org.cursillo.cursillomsfeaturea.services.ExamenService;
import org.cursillo.cursillomsfeaturea.services.NotaService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/examenes")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Exámenes", description = "API para la gestión de evaluaciones")
public class ExamenController {

    private final ExamenService examenService;
    private final NotaService notaService;

    @PostMapping
    @PreAuthorize("hasAnyRole('PROFESOR', 'SECRETARIA')")
    @Operation(summary = "Programar un nuevo examen")
    public ResponseEntity<ExamenDTO> crearExamen(@RequestBody ExamenDTO dto) {
        log.info("Endpoint POST /api/examenes llamado");
        return new ResponseEntity<>(examenService.crear(dto), HttpStatus.CREATED);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('PROFESOR', 'SECRETARIA')")
    @Operation(summary = "Modificar los datos de un examen")
    public ResponseEntity<ExamenDTO> actualizarExamen(@PathVariable Integer id, @RequestBody ExamenDTO dto) {
        log.info("Endpoint PUT /api/examenes/{} llamado", id);
        return ResponseEntity.ok(examenService.actualizar(id, dto));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ALUMNO', 'PROFESOR', 'SECRETARIA')")
    @Operation(summary = "Ver detalles de un examen por ID")
    public ResponseEntity<ExamenDTO> obtenerExamen(@PathVariable Integer id) {
        log.info("Endpoint GET /api/examenes/{} llamado", id);
        return ResponseEntity.ok(examenService.buscarPorId(id));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ALUMNO', 'PROFESOR', 'SECRETARIA')")
    @Operation(summary = "Listar todos los exámenes (paginado)")
    public ResponseEntity<Page<ExamenDTO>> listarExamenes(Pageable pageable) {
        log.info("Endpoint GET /api/examenes llamado");
        return ResponseEntity.ok(examenService.listarTodos(pageable));
    }

    @GetMapping("/buscar")
    @PreAuthorize("hasAnyRole('ALUMNO', 'PROFESOR', 'SECRETARIA')")
    @Operation(summary = "Filtrar exámenes por título (paginado)")
    public ResponseEntity<Page<ExamenDTO>> buscarExamenes(@RequestParam String titulo, Pageable pageable) {
        log.info("Endpoint GET /api/examenes/buscar llamado con titulo: {}", titulo);
        return ResponseEntity.ok(examenService.buscarPorTitulo(titulo, pageable));
    }

    @PutMapping("/{id}/notas")
    @PreAuthorize("hasAnyRole('PROFESOR', 'SECRETARIA')")
    @Operation(summary = "Guardar las notas de un examen (crea o actualiza; todo o nada)")
    public ResponseEntity<java.util.List<NotaDTO>> cargarNotas(@PathVariable Integer id, @RequestBody java.util.List<CargaNotaDTO> cargas) {
        log.info("Endpoint PUT /api/examenes/{}/notas llamado ({} notas)", id, cargas == null ? 0 : cargas.size());
        return ResponseEntity.ok(notaService.cargarNotasDeExamen(id, cargas));
    }

    @DeleteMapping("/{id}")
    // El profesor solo elimina exámenes de sus materias y sin notas (lo controla el service)
    @PreAuthorize("hasAnyRole('PROFESOR', 'SECRETARIA')")
    @Operation(summary = "Cancelar/Eliminar lógicamente un examen")
    public ResponseEntity<Void> eliminarExamen(@PathVariable Integer id) {
        log.info("Endpoint DELETE /api/examenes/{} llamado", id);
        examenService.eliminarLogico(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/materia/{idMateria}")
    @PreAuthorize("hasAnyRole('ALUMNO', 'PROFESOR', 'SECRETARIA')")
    @Operation(summary = "Listar todos los exámenes de una materia específica (paginado)")
    public ResponseEntity<Page<ExamenDTO>> buscarExamenesPorMateria(
            @PathVariable Integer idMateria,
            Pageable pageable) {
        log.info("Endpoint GET /api/examenes/materia/{} llamado", idMateria);
        return ResponseEntity.ok(examenService.buscarPorMateria(idMateria, pageable));
    }
}