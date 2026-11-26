package org.cursillo.cursillomsfeaturea.services;

import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.cursillo.commons.dto.ExamenDTO;
import org.cursillo.commons.entities.Enums.EstadoExamen;
import org.cursillo.commons.entities.Examenes.Examen;
import org.cursillo.commons.entities.Materias.Materia;
import org.cursillo.cursillomsfeaturea.exceptions.BadRequestException;
import org.cursillo.cursillomsfeaturea.repositories.NotaRepository;
import org.cursillo.cursillomsfeaturea.security.UsuarioActual;
import org.cursillo.cursillomsfeaturea.mapper.ExamenMapper;
import org.cursillo.cursillomsfeaturea.repositories.ExamenRepository;
import org.cursillo.cursillomsfeaturea.repositories.MateriaRepository;
import org.cursillo.cursillomsfeaturea.repositories.ProfesorRepository;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.time.ZoneId;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Slf4j
public class ExamenService {

    private final ExamenRepository examenRepository;
    private final MateriaRepository materiaRepository;
    private final ProfesorRepository profesorRepository;
    private final NotaRepository notaRepository;
    private final UsuarioActual usuarioActual;
    private final ExamenMapper examenMapper;

    // Inyectamos el CacheManager para procesar las listas paginadas manualmente
    private final CacheManager cacheManager;

    private static final ZoneId ZONA = ZoneId.of("America/Asuncion");
    // Límites: titulo varchar(100); puntos razonables para un examen
    private static final int LARGO_MAXIMO_TITULO = 100;
    private static final int PUNTOS_MAXIMOS = 1000;

    @Transactional
    @CachePut(value = "notas:examen", key = "#result.idExamen")
    public ExamenDTO crear(ExamenDTO dto) {
        log.info("Iniciando creación de examen: {}", dto.getTitulo());

        Materia materia = materiaPropia(dto.getIdMateria());
        validar(dto);
        LocalDate hoy = LocalDate.now(ZONA);
        if (LocalDateTime.of(dto.getFecha(), horaDe(dto)).isBefore(LocalDateTime.now(ZONA)) && !dto.getFecha().isAfter(hoy))
            throw new BadRequestException("La fecha y hora del examen no pueden ser pasadas.");

        Examen examen = examenMapper.toEntity(dto);
        examen.setTitulo(dto.getTitulo().trim());
        examen.setHora(horaDe(dto));
        examen.setMateria(materia);
        // El profesor es el que dicta la materia: el del token si es profesor, o el de la materia si crea secretaría
        examen.setProfesor(materia.getProfesor());
        // El estado lo define el backend, no el cliente
        examen.setEstado(EstadoExamen.PENDIENTE);
        examen.setActivo(true);
        examen = examenRepository.save(examen);

        ExamenDTO dtoCreado = examenMapper.toDto(examen);
        log.info("Examen creado exitosamente con ID: {}", examen.getIdExamen());
        log.info("[CACHE] PUT -> notas:examen:{}", dtoCreado.getIdExamen());

        return dtoCreado;
    }

    @Transactional
    @CachePut(value = "notas:examen", key = "#id")
    public ExamenDTO actualizar(Integer id, ExamenDTO dto) {
        log.info("Actualizando examen ID: {}", id);

        Examen examen = examenRepository.findByIdExamenAndActivoTrue(id)
                .orElseThrow(() -> new EntityNotFoundException("Examen no encontrado con ID: " + id));

        verificarDuenho(examen.getMateria(), "Examen no encontrado con ID: " + id);
        validar(dto);
        if (dto.getIdMateria() != null && !dto.getIdMateria().equals(examen.getMateria().getIdMateria()))
            throw new BadRequestException("No se puede cambiar la materia de un examen.");
        // Las calificaciones se calcularon con el total anterior: cambiarlo las dejaría inconsistentes
        if (!Objects.equals(dto.getTotalPuntos(), examen.getTotalPuntos())
                && notaRepository.existsByExamen_IdExamenAndActivoTrue(id))
            throw new BadRequestException("No se pueden cambiar los puntos totales de un examen que ya tiene notas.");

        // Solo cambian estos datos: la materia, el profesor y el estado se mantienen
        examen.setTitulo(dto.getTitulo().trim());
        examen.setFecha(dto.getFecha());
        examen.setHora(horaDe(dto));
        examen.setTotalPuntos(dto.getTotalPuntos());

        ExamenDTO dtoActualizado = examenMapper.toDto(examenRepository.save(examen));
        log.info("[CACHE] PUT -> notas:examen:{} (Actualización)", id);

        return dtoActualizado;
    }

    @Transactional(readOnly = true)
    @Cacheable(value = "notas:examen", key = "#id")
    public ExamenDTO buscarPorId(Integer id) {
        // Si entra a este método, significa que no estaba en Redis (MISS).
        log.info("[CACHE] MISS -> Buscando examen ID: {} en BD", id);
        return examenRepository.findByIdExamenAndActivoTrue(id)
                .map(examenMapper::toDto)
                .orElseThrow(() -> new EntityNotFoundException("Examen no encontrado o inactivo con ID: " + id));
    }

    @Transactional(readOnly = true)
    public Page<ExamenDTO> listarTodos(Pageable pageable) {
        log.info("Listando exámenes activos (Paginado)");
        Page<ExamenDTO> pagina = examenRepository.findByActivoTrue(pageable).map(examenMapper::toDto);
        cachearPaginaIndividualmente(pagina);
        return pagina;
    }

    @Transactional(readOnly = true)
    public Page<ExamenDTO> buscarPorTitulo(String titulo, Pageable pageable) {
        log.info("Buscando exámenes por título: {}", titulo);
        Page<ExamenDTO> pagina = examenRepository.findByTituloContainingIgnoreCaseAndActivoTrue(titulo, pageable)
                .map(examenMapper::toDto);
        cachearPaginaIndividualmente(pagina);
        return pagina;
    }

    @Transactional(readOnly = true)
    public Page<ExamenDTO> buscarPorMateria(Integer idMateria, Pageable pageable) {
        log.info("Buscando exámenes activos para la materia ID: {}", idMateria);
        Page<ExamenDTO> pagina = examenRepository.findByMateria_IdMateriaAndActivoTrue(idMateria, pageable)
                .map(examenMapper::toDto);
        cachearPaginaIndividualmente(pagina);
        return pagina;
    }

    @Transactional
    @CacheEvict(value = "notas:examen", key = "#id")
    public void eliminarLogico(Integer id) {
        log.info("Ejecutando borrado lógico para el examen ID: {}", id);
        Examen examen = examenRepository.findByIdExamenAndActivoTrue(id)
                .orElseThrow(() -> new EntityNotFoundException("Examen no encontrado con ID: " + id));
        // Un profesor solo elimina exámenes de sus materias, y solo si todavía no tienen notas
        if (!usuarioActual.tieneRol("SECRETARIA")) {
            verificarDuenho(examen.getMateria(), "Examen no encontrado con ID: " + id);
            if (notaRepository.existsByExamen_IdExamenAndActivoTrue(id))
                throw new BadRequestException("No se puede eliminar un examen que ya tiene notas.");
        }

        examen.setActivo(false);
        log.info("Examen ID: {} marcado inactivo. [CACHE] EVICT -> eliminando de notas:examen", id);
    }

    // Materia activa del profesor logueado (secretaría puede usar cualquiera)
    private Materia materiaPropia(Integer idMateria) {
        if (idMateria == null) throw new BadRequestException("La materia es obligatoria.");
        Materia materia = materiaRepository.findByIdMateriaAndActivoTrue(idMateria)
                .orElseThrow(() -> new EntityNotFoundException("Materia no encontrada con ID: " + idMateria));
        verificarDuenho(materia, "Materia no encontrada con ID: " + idMateria);
        return materia;
    }

    // Con 404 no se revela que la materia o el examen ajeno existen
    private void verificarDuenho(Materia materia, String mensaje) {
        if (usuarioActual.tieneRol("SECRETARIA")) return;
        Integer idProfesor = materia != null && materia.getProfesor() != null ? materia.getProfesor().getIdUsuario() : null;
        if (idProfesor == null || !idProfesor.equals(usuarioActual.id())) throw new EntityNotFoundException(mensaje);
    }

    // "18:00" o "18:00:00"
    private LocalTime horaDe(ExamenDTO dto) {
        try {
            return LocalTime.parse(dto.getHora().trim());
        } catch (DateTimeParseException e) {
            throw new BadRequestException("La hora del examen no es válida.");
        }
    }

    private void validar(ExamenDTO dto) {
        if (dto.getTitulo() == null || dto.getTitulo().isBlank())
            throw new BadRequestException("El título del examen es obligatorio.");
        if (dto.getTitulo().trim().length() > LARGO_MAXIMO_TITULO)
            throw new BadRequestException("El título no puede tener más de " + LARGO_MAXIMO_TITULO + " caracteres.");
        if (dto.getFecha() == null) throw new BadRequestException("La fecha del examen es obligatoria.");
        if (dto.getHora() == null || dto.getHora().isBlank()) throw new BadRequestException("La hora del examen es obligatoria.");
        horaDe(dto);
        if (dto.getTotalPuntos() == null || dto.getTotalPuntos() < 1 || dto.getTotalPuntos() > PUNTOS_MAXIMOS)
            throw new BadRequestException("Los puntos totales deben ser un número entre 1 y " + PUNTOS_MAXIMOS + ".");
    }

    /**
     * Método auxiliar para cumplir la regla: "No cachear el resultado completo paginado".
     * Extrae cada DTO de la página y lo guarda en Redis de forma individual.
     */
    private void cachearPaginaIndividualmente(Page<ExamenDTO> pagina) {
        Cache cache = cacheManager.getCache("notas:examen");
        if (cache != null && pagina.hasContent()) {
            pagina.getContent().forEach(dto -> cache.put(dto.getIdExamen(), dto));
            log.info("[CACHE] PUT MASIVO -> {} exámenes cacheados individualmente", pagina.getNumberOfElements());
        }
    }
}