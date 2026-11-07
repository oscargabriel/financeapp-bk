package com.oscargabriel.financeapp.core.application.usecase;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.core.domain.model.Account;
import com.oscargabriel.financeapp.core.domain.model.AccountType;
import com.oscargabriel.financeapp.core.domain.model.Category;
import com.oscargabriel.financeapp.core.domain.model.CategoryScope;
import com.oscargabriel.financeapp.core.domain.model.Currency;
import com.oscargabriel.financeapp.core.domain.model.TransactionType;
import com.oscargabriel.financeapp.core.domain.port.out.AccountQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.CategoryQueryPort;

import reactor.core.publisher.Mono;

/**
 * Las cuentas y categorias del usuario contra las que se valida un movimiento, en el alta y en la
 * modificacion de movimientos y de series. Comparten esta clase para que un mismo id invalido de el mismo mensaje en los dos.
 * Cada metodo devuelve null si el valor no sirve y deja el error, sobre el campo recibido, en la lista.
 */
final class ReferenciasDelUsuario {

    private final Map<UUID, Account> cuentas;
    private final Map<UUID, Category> categorias;

    ReferenciasDelUsuario(Map<UUID, Account> cuentas, Map<UUID, Category> categorias) {
        this.cuentas = cuentas;
        this.categorias = categorias;
    }

    /** Las cuentas activas o no y las categorias vivas del usuario, leidas una vez. */
    static Mono<ReferenciasDelUsuario> de(UUID userId, AccountQueryPort cuentas, CategoryQueryPort categorias) {
        return Mono.zip(
                        cuentas.findByUser(userId, true).collectMap(Account::id),
                        categorias.findActiveByUser(userId, EnumSet.allOf(CategoryScope.class))
                                .collectMap(Category::id))
                .map(mapas -> new ReferenciasDelUsuario(mapas.getT1(), mapas.getT2()));
    }

    /**
     * Una cuenta ajena, una inexistente y un id mal formado dan el mismo mensaje: distinguirlas le
     * diria a un usuario que ese id existe en otra parte.
     */
    UUID cuentaPropia(String valor, String campo, boolean destino, List<DomainError> errores) {
        UUID id = uuid(valor);
        Account cuenta = id == null ? null : cuentas.get(id);
        if (cuenta == null) {
            errores.add(detalle(destino ? "error.cuenta.destino-no-existe" : "error.cuenta.no-existe", campo));
            return null;
        }
        if (!cuenta.active()) {
            errores.add(detalle(destino ? "error.cuenta.destino-desactivada" : "error.cuenta.desactivada", campo));
            return null;
        }
        return id;
    }

    /**
     * Una cuenta propia cuya moneda sigue activa en el catalogo (FA-123): las series y las cuotas toman la
     * moneda de su cuenta, y las cuotas redondean a sus decimales.
     */
    UUID cuentaEnMonedaActiva(String valor, String campo, Map<String, Currency> activas, List<DomainError> errores) {
        UUID id = cuentaPropia(valor, campo, false, errores);
        if (id != null && !activas.containsKey(moneda(id))) {
            errores.add(detalle("error.cuenta.moneda-inactiva", campo));
            return null;
        }
        return id;
    }

    /** Una cuenta propia en la moneda de algo que ya la tiene fijada, como una serie (FA-123). */
    UUID cuentaEnMoneda(String valor, String campo, String monedaFija, List<DomainError> errores) {
        UUID id = cuentaPropia(valor, campo, false, errores);
        if (id != null && !monedaFija.equals(moneda(id))) {
            errores.add(detalle("error.serie.cuenta-en-moneda", campo, monedaFija));
            return null;
        }
        return id;
    }

    /** La regla del saldo no negativo sobre estas mismas cuentas, con su saldo vigente (FA-133). */
    SaldoNoNegativo saldos() {
        return new SaldoNoNegativo(cuentas);
    }

    /** Una cuenta del usuario, activa o no; el id ya es de una cuenta suya. */
    Account cuenta(UUID cuenta) {
        return cuentas.get(cuenta);
    }

    /** La moneda de una cuenta del usuario, activa o no. */
    String moneda(UUID cuenta) {
        return cuentas.get(cuenta).currencyCode();
    }

    /**
     * Una cuenta propia que ademas es una tarjeta con corte y pago, sin los cuales no hay fechas de cuotas
     * (FA-108), en una moneda activa (FA-123). Devuelve la cuenta entera: el plan necesita sus dias, su tasa y
     * su moneda.
     */
    Account tarjetaParaCuotas(String valor, String campo, Map<String, Currency> activas, List<DomainError> errores) {
        UUID id = cuentaEnMonedaActiva(valor, campo, activas, errores);
        if (id == null) {
            return null;
        }
        Account cuenta = cuentas.get(id);
        String sinCuotas = claveSiNoAdmiteCuotas(cuenta);
        if (sinCuotas != null) {
            errores.add(detalle(sinCuotas, campo));
            return null;
        }
        return cuenta;
    }

    /** La clave del error si la cuenta no sirve para cuotas (no es tarjeta, o le falta el corte o el pago); si no, null. */
    static String claveSiNoAdmiteCuotas(Account cuenta) {
        if (cuenta.type() != AccountType.CREDIT) {
            return "error.cuotas.solo-tarjeta";
        }
        return cuenta.statementDay() == null || cuenta.paymentDueDay() == null ? "error.cuotas.tarjeta-sin-dias" : null;
    }

    UUID categoria(String valor, TransactionType tipo, String campo, List<DomainError> errores) {
        UUID id = uuid(valor);
        Category categoria = id == null ? null : categorias.get(id);
        if (categoria == null) {
            errores.add(detalle("error.categoria.no-existe", campo));
            return null;
        }
        CategoryScope alcance = tipo == TransactionType.EXPENSE ? CategoryScope.EXPENSE : CategoryScope.INCOME;
        if (!alcance.compatibles().contains(categoria.appliesTo())) {
            errores.add(detalle("error.categoria.no-aplica", campo, tipo.name()));
            return null;
        }
        return id;
    }

    static DomainError detalle(String clave, String campo, Object... argumentos) {
        return DomainError.of(ErrorCodes.VALIDATION_ERROR.getCode(), clave, campo, argumentos);
    }

    private static UUID uuid(String valor) {
        if (valor == null) {
            return null;
        }
        try {
            return UUID.fromString(valor.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
