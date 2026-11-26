package org.cursillo.cursillomsfeaturea.repositories;

import org.cursillo.commons.entities.Usuarios.Profesor;
// NOTA: Ajusta el paquete según la ubicación real de tu entidad Profesor
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface ProfesorRepository extends JpaRepository<Profesor, Integer> {
    // Al extender JpaRepository<Profesor, Integer>, hereda automáticamente:
    // - getReferenceById(Integer id) -> Crea la referencia Proxy para la clave foránea
    // - findById(Integer id)
    // - save, existsById, deleteById, etc.

    interface NombreProfesor {
        Integer getIdUsuario();
        String getNombre();
    }

    // Se consulta Usuario y no Profesor: quien da la materia puede tener otro rol principal
    // y PROFESOR como adicional. Incluye a los dados de baja, que siguen figurando en sus materias
    @Query("SELECT u.idUsuario AS idUsuario, u.nombre AS nombre FROM Usuario u WHERE u.idUsuario IN :ids")
    List<NombreProfesor> buscarNombres(@Param("ids") Collection<Integer> ids);
}