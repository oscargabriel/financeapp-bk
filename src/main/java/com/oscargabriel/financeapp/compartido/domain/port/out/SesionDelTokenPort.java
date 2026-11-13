package com.oscargabriel.financeapp.compartido.domain.port.out;

import java.util.UUID;

import com.oscargabriel.financeapp.compartido.domain.model.SesionAbierta;

import reactor.core.publisher.Mono;

/**
 * Si la sesion con la que se emitio un access sigue abierta, y las preferencias del usuario que la
 * peticion necesita (idioma, zona horaria y moneda base). Vive aqui porque lo consulta el decoder de
 * la cadena Bearer, que es de todos los modulos; lo implementa el dueno de la tabla de usuarios, que
 * puede importar compartido sin que compartido lo importe a el.
 */
public interface SesionDelTokenPort {

    /**
     * El {@code language}, el {@code timezone} y el {@code base_currency_code} del usuario si existe,
     * esta activo, no esta borrado, su version de sesion sigue siendo {@code version} (la sube cada
     * cambio de contrasena) y a la sesion {@code sesion} (el {@code family_id} de su refresh) le queda
     * alguna fila sin revocar, que es lo que dejan el logout y el reuso de un refresh; vacio si la
     * sesion no esta abierta. Es una sola lectura: las preferencias viajan con ella.
     */
    Mono<SesionAbierta> sesionAbierta(UUID userId, long version, UUID sesion);
}
