package org.cursillo.cursillomsfeaturea.exceptions;

/**
 * Datos que no cumplen una regla del negocio. Se responde 400 con el mensaje tal cual.
 */
public class BadRequestException extends RuntimeException {
    public BadRequestException(String mensaje) {
        super(mensaje);
    }
}
