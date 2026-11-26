package org.cursillo.cursillomsfeaturea.repositories;

import org.cursillo.commons.entities.Notas.Nota;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface NotaRepository extends JpaRepository<Nota, Integer> {
    Optional<Nota> findByIdNotaAndActivoTrue(Integer idNota);//obligo al servisio verificar si la nota existe antes de usarla

    Page<Nota> findByActivoTrue(Pageable pageable);

    // La nota activa de un alumno en un examen (hay una sola por alumno y examen)
    Optional<Nota> findFirstByExamen_IdExamenAndAlumno_IdUsuarioAndActivoTrue(Integer idExamen, Integer idAlumno);

    List<Nota> findByExamen_IdExamenAndActivoTrue(Integer idExamen);

    // Si el alumno tiene una inscripción activa a la materia (pagada o no)
    @Query("select count(d) > 0 from DetalleMateria d where d.activo = true and d.inscripcion.activo = true "
            + "and d.materia.idMateria = :idMateria and d.inscripcion.alumno.idUsuario = :idAlumno")
    boolean alumnoInscriptoEnMateria(@Param("idAlumno") Integer idAlumno, @Param("idMateria") Integer idMateria);

    // Si el examen ya tiene alguna nota cargada
    boolean existsByExamen_IdExamenAndActivoTrue(Integer idExamen);//limintes de paginacion
    Page<Nota> findByExamen_IdExamenAndActivoTrue(Integer idExamen, Pageable pageable);//buesqueda de id exmen espesifico por id
    Page<Nota> findByAlumno_IdUsuarioAndActivoTrue(Integer idAlumno, Pageable pageable);//notas de un alumno
    Page<Nota> findByExamen_IdExamenAndAlumno_IdUsuarioAndActivoTrue(Integer idExamen, Integer idAlumno, Pageable pageable);//nota de un alumno en un examen
    Page<Nota> findByExamen_IdExamenAndAlumno_NombreContainingIgnoreCaseAndActivoTrue(
            Integer idExamen, String nombre, Pageable pageable);
}