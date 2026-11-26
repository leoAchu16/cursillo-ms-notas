package org.cursillo.cursillomsfeaturea.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Acceso al usuario autenticado de la petición actual (cargado por JwtAuthenticationFilter).
 */
@Component
public class UsuarioActual {

    /** Id del usuario logueado (claim del JWT), o null si no hay autenticación. */
    public Integer id() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthenticatedUser user) {
            return user.id();
        }
        return null;
    }

    public boolean tieneRol(String rol) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return false;
        String autoridad = "ROLE_" + rol;
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(autoridad::equals);
    }

    /**
     * true si el usuario es alumno y no tiene otro rol que le permita ver las notas de los demás.
     */
    public boolean esSoloAlumno() {
        return tieneRol("ALUMNO") && !tieneRol("PROFESOR") && !tieneRol("SECRETARIA");
    }

    /** true si el usuario logueado es ese alumno. */
    public boolean esDuenho(Integer idAlumno) {
        Integer id = id();
        return id != null && id.equals(idAlumno);
    }
}
