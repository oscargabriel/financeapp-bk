package com.oscargabriel.financeapp.compartido.domain.port.out;

import java.util.UUID;

import reactor.core.publisher.Mono;

/**
 * Si la sesion con la que se emitio un access sigue abierta, y en que idioma responde el usuario.
 * Vive aqui porque lo consulta el decoder de la cadena Bearer, que es de todos los modulos; lo
 * implementa el dueno de la tabla de usuarios, que puede importar compartido sin que compartido lo
 * importe a el.
 */
public interface SesionDelTokenPort {

    /**
     * El {@code language} del usuario si existe, esta activo, no esta borrado y su version de sesion
     * sigue siendo {@code version} (la sube cada cambio de contrasena); vacio si la sesion no esta
     * abierta. Es la misma lectura que antes decia solo si estaba abierta: el idioma viaja con ella.
     */
    Mono<String> idiomaDeLaSesion(UUID userId, long version);
}
