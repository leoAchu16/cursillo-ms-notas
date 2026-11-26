package org.cursillo.cursillomsfeaturea.services;

import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.cursillo.commons.dto.NotaDTO;
import org.cursillo.commons.entities.Enums.EstadoNota;
import org.cursillo.commons.entities.Examenes.Examen;
import org.cursillo.cursillomsfeaturea.dto.CargaNotaDTO;
import org.cursillo.cursillomsfeaturea.exceptions.BadRequestException;
import org.cursillo.commons.entities.Notas.Nota;
import org.cursillo.cursillomsfeaturea.mapper.NotaMapper;
import org.cursillo.cursillomsfeaturea.repositories.AlumnoRepository;
import org.cursillo.cursillomsfeaturea.repositories.ExamenRepository;
import org.cursillo.cursillomsfeaturea.repositories.NotaRepository;
import org.cursillo.cursillomsfeaturea.security.UsuarioActual;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotaService {

    private final NotaRepository notaRepository;
    private final ExamenRepository examenRepository;
    private final AlumnoRepository alumnoRepository;
    private final NotaMapper notaMapper;
    private final UsuarioActual usuarioActual;

    // Inyectamos el CacheManager para el manejo de listas y actualizaciones internas
    private final CacheManager cacheManager;

    private static final ZoneId ZONA = ZoneId.of("America/Asuncion");

    @Transactional
    @CachePut(value = "notas:nota", key = "#result.idNota")
    public NotaDTO crear(NotaDTO dto) {
        log.info("Iniciando registro de nota para el alumno ID: {}", dto.getIdAlumno());

        Examen examen = examenCalificable(dto.getIdExamen());
        validarAlumno(examen, dto.getIdAlumno());
        if (notaRepository.findFirstByExamen_IdExamenAndAlumno_IdUsuarioAndActivoTrue(examen.getIdExamen(), dto.getIdAlumno()).isPresent())
            throw new BadRequestException("El alumno ya tiene una nota en este examen: editala en lugar de crear otra.");
        // Puntos vacíos = ausente
        validarPuntos(examen, dto.getPuntosCorrectos());

        Nota nota = notaMapper.toEntity(dto);
        nota.setExamen(examen);
        nota.setAlumno(alumnoRepository.getReferenceById(dto.getIdAlumno()));
        nota.setActivo(true);

        calcularCalificacionYEstado(nota);

        NotaDTO dtoCreado = notaMapper.toDto(notaRepository.save(nota));
        log.info("[CACHE] PUT -> notas:nota:{}", dtoCreado.getIdNota());
        return dtoCreado;
    }

    @Transactional
    @CachePut(value = "notas:nota", key = "#id")
    public NotaDTO actualizar(Integer id, NotaDTO dto) {
        log.info("Actualizando nota ID: {}", id);

        Nota nota = notaRepository.findByIdNotaAndActivoTrue(id)
                .orElseThrow(() -> new EntityNotFoundException("Nota no encontrada con ID: " + id));
        Examen examen = examenCalificable(nota.getExamen().getIdExamen());
        // Una nota es de un alumno en un examen: eso no se cambia
        if ((dto.getIdExamen() != null && !dto.getIdExamen().equals(examen.getIdExamen()))
                || (dto.getIdAlumno() != null && !dto.getIdAlumno().equals(nota.getAlumno().getIdUsuario())))
            throw new BadRequestException("No se puede cambiar el examen ni el alumno de una nota.");
        noEsPropia(nota.getAlumno().getIdUsuario());
        validarPuntos(examen, dto.getPuntosCorrectos());

        // Solo cambian los puntos: la calificación y el estado se calculan
        nota.setPuntosCorrectos(dto.getPuntosCorrectos());

        calcularCalificacionYEstado(nota);

        NotaDTO dtoActualizado = notaMapper.toDto(notaRepository.save(nota));
        log.info("[CACHE] PUT -> notas:nota:{} (Actualización)", id);
        return dtoActualizado;
    }

    @Transactional
    public List<NotaDTO> actualizarMasivo(List<NotaDTO> dtos) {
        log.info("Iniciando actualización masiva de {} notas", dtos.size());

        List<NotaDTO> notasActualizadas = dtos.stream()
                .map(dto -> actualizar(dto.getIdNota(), dto))
                .toList();

        // Actualización programática del caché (Spring AOP no intercepta llamadas internas)
        Cache cache = cacheManager.getCache("notas:nota");
        if (cache != null) {
            notasActualizadas.forEach(dto -> cache.put(dto.getIdNota(), dto));
            log.info("[CACHE] PUT MASIVO -> {} notas actualizadas manualmente en caché", notasActualizadas.size());
        }

        return notasActualizadas;
    }

    /**
     * Guarda las notas de un examen: crea las que faltan y actualiza las que ya están.
     * Todo o nada: si una no es válida, no se guarda ninguna.
     */
    @Transactional
    public List<NotaDTO> cargarNotasDeExamen(Integer idExamen, List<CargaNotaDTO> cargas) {
        if (cargas == null || cargas.isEmpty()) throw new BadRequestException("No hay notas para guardar.");
        Examen examen = examenCalificable(idExamen);
        log.info("Cargando {} notas del examen ID: {}", cargas.size(), idExamen);

        Set<Integer> alumnos = new HashSet<>();
        List<NotaDTO> guardadas = new ArrayList<>();
        for (CargaNotaDTO carga : cargas) {
            if (carga == null || carga.idAlumno() == null) throw new BadRequestException("Falta el alumno de una nota.");
            if (!alumnos.add(carga.idAlumno())) throw new BadRequestException("Un alumno aparece dos veces en la carga.");
            validarAlumno(examen, carga.idAlumno());

            boolean ausente = Boolean.TRUE.equals(carga.ausente());
            Integer puntos = ausente ? null : carga.puntosCorrectos();
            if (!ausente && puntos == null) throw new BadRequestException("Faltan los puntos de un alumno (o marcalo como ausente).");
            validarPuntos(examen, puntos);

            Nota nota = notaRepository.findFirstByExamen_IdExamenAndAlumno_IdUsuarioAndActivoTrue(idExamen, carga.idAlumno())
                    .orElseGet(() -> {
                        Nota n = new Nota();
                        n.setExamen(examen);
                        n.setAlumno(alumnoRepository.getReferenceById(carga.idAlumno()));
                        n.setActivo(true);
                        return n;
                    });
            nota.setPuntosCorrectos(puntos);
            calcularCalificacionYEstado(nota);
            guardadas.add(notaMapper.toDto(notaRepository.save(nota)));
        }

        // Spring no intercepta llamadas internas: la caché individual se actualiza a mano
        Cache cache = cacheManager.getCache("notas:nota");
        if (cache != null) guardadas.forEach(dto -> cache.put(dto.getIdNota(), dto));
        return guardadas;
    }

    // ---------- VALIDACIONES ----------

    // Examen propio que ya se tomó
    private Examen examenCalificable(Integer idExamen) {
        Examen examen = examenPropio(idExamen);
        if (examen.getFecha() != null && examen.getHora() != null
                && LocalDateTime.of(examen.getFecha(), examen.getHora()).isAfter(LocalDateTime.now(ZONA)))
            throw new BadRequestException("El examen todavía no se tomó: se califica después de su fecha y hora.");
        return examen;
    }

    // Examen activo de una materia del profesor logueado (secretaría: cualquiera)
    private Examen examenPropio(Integer idExamen) {
        if (idExamen == null) throw new BadRequestException("El examen es obligatorio.");
        Examen examen = examenRepository.findByIdExamenAndActivoTrue(idExamen)
                .orElseThrow(() -> new EntityNotFoundException("Examen no encontrado con ID: " + idExamen));
        if (!usuarioActual.tieneRol("SECRETARIA")) {
            Integer idProfesor = examen.getMateria() != null && examen.getMateria().getProfesor() != null
                    ? examen.getMateria().getProfesor().getIdUsuario() : null;
            // Con 404 no se revela que el examen ajeno existe
            if (idProfesor == null || !idProfesor.equals(usuarioActual.id()))
                throw new EntityNotFoundException("Examen no encontrado con ID: " + idExamen);
        }
        return examen;
    }

    private void validarAlumno(Examen examen, Integer idAlumno) {
        if (idAlumno == null) throw new BadRequestException("El alumno es obligatorio.");
        noEsPropia(idAlumno);
        if (!notaRepository.alumnoInscriptoEnMateria(idAlumno, examen.getMateria().getIdMateria()))
            throw new BadRequestException("El alumno " + idAlumno + " no está inscripto en la materia del examen.");
    }

    // Un profesor que además es alumno no puede cargarse ni cambiarse su propia nota
    private void noEsPropia(Integer idAlumno) {
        if (idAlumno != null && idAlumno.equals(usuarioActual.id()))
            throw new BadRequestException("No podés cargar ni modificar tu propia nota.");
    }

    // null = ausente; si no, un entero entre 0 y el total del examen
    private void validarPuntos(Examen examen, Integer puntos) {
        if (puntos == null) return;
        int total = Objects.requireNonNullElse(examen.getTotalPuntos(), 0);
        if (puntos < 0 || puntos > total)
            throw new BadRequestException("Los puntos deben estar entre 0 y " + total + ".");
    }

    @Transactional(readOnly = true)
    @Cacheable(value = "notas:nota", key = "#id")
    public NotaDTO buscarPorId(Integer id) {
        log.info("[CACHE] MISS -> Buscando nota ID: {} en BD", id);
        return notaRepository.findByIdNotaAndActivoTrue(id)
                .map(notaMapper::toDto)
                .orElseThrow(() -> new EntityNotFoundException("Nota no encontrada o inactiva"));
    }

    @Transactional(readOnly = true)
    public Page<NotaDTO> listarTodos(Pageable pageable) {
        // Un alumno solo ve sus propias notas
        if (usuarioActual.esSoloAlumno()) {
            return listarMias(pageable);
        }
        log.info("Listando notas con paginación");
        Page<NotaDTO> pagina = notaRepository.findByActivoTrue(pageable).map(notaMapper::toDto);
        cachearPaginaIndividualmente(pagina);
        return pagina;
    }

    // Notas del usuario logueado
    @Transactional(readOnly = true)
    public Page<NotaDTO> listarMias(Pageable pageable) {
        log.info("Listando notas del alumno ID: {}", usuarioActual.id());
        Page<NotaDTO> pagina = notaRepository.findByAlumno_IdUsuarioAndActivoTrue(usuarioActual.id(), pageable)
                .map(notaMapper::toDto);
        cachearPaginaIndividualmente(pagina);
        return pagina;
    }

    @Transactional(readOnly = true)
    public Page<NotaDTO> buscarPorExamen(Integer idExamen, String nombre, Pageable pageable) {
        log.info("Buscando notas del examen ID: {} con filtro de nombre: {}", idExamen, nombre);
        Page<NotaDTO> pagina;
        if (usuarioActual.esSoloAlumno()) {
            // Un alumno solo ve su propia nota del examen (se ignora el filtro por nombre)
            pagina = notaRepository.findByExamen_IdExamenAndAlumno_IdUsuarioAndActivoTrue(idExamen, usuarioActual.id(), pageable)
                    .map(notaMapper::toDto);
        } else {
            // Un profesor solo ve las notas de los exámenes de sus materias (404 si es ajeno)
            examenPropio(idExamen);
            if (nombre != null && !nombre.trim().isEmpty()) {
                pagina = notaRepository.findByExamen_IdExamenAndAlumno_NombreContainingIgnoreCaseAndActivoTrue(idExamen, nombre, pageable)
                        .map(notaMapper::toDto);
            } else {
                pagina = notaRepository.findByExamen_IdExamenAndActivoTrue(idExamen, pageable)
                        .map(notaMapper::toDto);
            }
        }
        cachearPaginaIndividualmente(pagina);
        return pagina;
    }

    @Transactional
    @CacheEvict(value = "notas:nota", key = "#id")
    public void eliminarLogico(Integer id) {
        log.info("Ejecutando borrado lógico para la nota ID: {}", id);
        Nota nota = notaRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Nota no encontrada con ID: " + id));
        nota.setActivo(false);
        log.info("Nota ID: {} marcada inactiva. [CACHE] EVICT -> eliminando de notas:nota", id);
    }

    private void calcularCalificacionYEstado(Nota nota) {
        if (nota.getPuntosCorrectos() != null) {
            int totalPuntos = nota.getExamen().getTotalPuntos();

            if (totalPuntos > 0) {
                double porcentaje = ((double) nota.getPuntosCorrectos() / totalPuntos) * 100;

                if (porcentaje >= 90) {
                    nota.setCalificacion(5);
                    nota.setEstadoNota(EstadoNota.APROBADO);
                } else if (porcentaje >= 80) {
                    nota.setCalificacion(4);
                    nota.setEstadoNota(EstadoNota.APROBADO);
                } else if (porcentaje >= 70) {
                    nota.setCalificacion(3);
                    nota.setEstadoNota(EstadoNota.APROBADO);
                } else if (porcentaje >= 60) {
                    nota.setCalificacion(2);
                    nota.setEstadoNota(EstadoNota.APROBADO);
                } else {
                    nota.setCalificacion(1);
                    nota.setEstadoNota(EstadoNota.REPROBADO);
                }
            }
        } else {
            nota.setCalificacion(null);
            nota.setEstadoNota(EstadoNota.AUSENTE);
        }
    }

    /**
     * Método auxiliar para extraer elementos de Page<T> y cachearlos de forma individual.
     */
    private void cachearPaginaIndividualmente(Page<NotaDTO> pagina) {
        Cache cache = cacheManager.getCache("notas:nota");
        if (cache != null && pagina.hasContent()) {
            pagina.getContent().forEach(dto -> cache.put(dto.getIdNota(), dto));
            log.info("[CACHE] PUT MASIVO -> {} notas cacheadas individualmente", pagina.getNumberOfElements());
        }
    }
}