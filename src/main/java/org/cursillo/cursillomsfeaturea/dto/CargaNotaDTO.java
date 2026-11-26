package org.cursillo.cursillomsfeaturea.dto;

/**
 * Nota de un alumno en la carga de un examen.
 *
 * @param puntosCorrectos puntos obtenidos (entero entre 0 y el total del examen); se ignora si es ausente
 * @param ausente         true si no se presentó: se guarda como AUSENTE, sin puntos ni calificación
 */
public record CargaNotaDTO(Integer idAlumno, Integer puntosCorrectos, Boolean ausente) {
}
