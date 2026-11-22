package com.oscargabriel.financeapp.core.application.usecase;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.core.domain.model.Account;
import com.oscargabriel.financeapp.core.domain.model.Category;
import com.oscargabriel.financeapp.core.domain.model.CreateTransactionCommand;
import com.oscargabriel.financeapp.core.domain.model.Currency;
import com.oscargabriel.financeapp.core.domain.model.ShareCommand;
import com.oscargabriel.financeapp.core.domain.model.Transaction;
import com.oscargabriel.financeapp.core.domain.model.TransactionOrigin;
import com.oscargabriel.financeapp.core.domain.model.TransactionStatus;
import com.oscargabriel.financeapp.core.domain.model.TransactionType;

/**
 * Valida un lote entero contra las cuentas y categorias del usuario y lo convierte en movimientos.
 * Acumula los errores de todos los elementos, cada uno con su indice ([3].amount), para que quien
 * carga el JSON lo corrija en una sola pasada.
 */
final class ValidacionDelLote {

    private final UUID userId;
    private final ReferenciasDelUsuario referencias;

    /** Las activas del catalogo, por codigo: contra ellas se valida currencyCode. */
    private final Map<String, Currency> monedas;

    private final Supplier<UUID> ids;

    /** El de los elementos que llegan sin fecha. */
    private final Instant ahora;

    /** La del perfil: decide cual es «hoy» para la fecha de las cuotas (FIN-267). */
    private final ZoneId zona;

    private final TransactionOrigin origen;

    /** El que pide quien registra; lo convertido queda pendiente igual (Borrador). */
    private final TransactionStatus estado;

    /** Las afiliaciones aceptadas del usuario, cada una con la otra persona (FIN-66). */
    private final Map<UUID, UUID> afiliadas;

    /** Las personas de las partes que no tienen acceso total (FIN-170): no se les puede compartir. */
    private final Set<UUID> sinAccesoTotal;

    ValidacionDelLote(UUID userId, Map<UUID, Account> cuentas, Map<UUID, Category> categorias,
            Map<String, Currency> monedas, Map<UUID, UUID> afiliadas, Set<UUID> sinAccesoTotal, Supplier<UUID> ids,
            Instant ahora, ZoneId zona, TransactionOrigin origen, TransactionStatus estado) {
        this.userId = userId;
        this.referencias = new ReferenciasDelUsuario(cuentas, categorias);
        this.monedas = monedas;
        this.afiliadas = afiliadas;
        this.sinAccesoTotal = sinAccesoTotal;
        this.ids = ids;
        this.ahora = ahora;
        this.zona = zona;
        this.origen = origen;
        this.estado = estado;
    }

    List<Borrador> aBorradores(List<CreateTransactionCommand> lote) {
        List<DomainError> errores = new ArrayList<>();
        List<Borrador> borradores = new ArrayList<>(lote.size());

        for (int i = 0; i < lote.size(); i++) {
            borradores.add(aBorrador(lote.get(i), "[" + i + "]", errores));
        }

        if (!errores.isEmpty()) {
            throw new DomainException(ErrorCategory.INVALID_INPUT, errores);
        }
        return borradores;
    }

    /**
     * Devuelve null si el elemento tiene algun error; los errores quedan en la lista. El formato, los
     * obligatorios y las reglas de transferencia ya los valido CreateTransactionRequest: aqui queda lo
     * que necesita las cuentas, las categorias y las monedas.
     *
     * El movimiento queda en la moneda de su cuenta (FA-51). Si llego en otra, o es una transferencia hacia una
     * cuenta de otra moneda sin destinationAmount, el borrador dice que falta convertir.
     */
    private Borrador aBorrador(CreateTransactionCommand elemento, String indice, List<DomainError> errores) {
        int erroresPrevios = errores.size();

        TransactionType pedido = TransactionType.valueOf(elemento.type().trim().toUpperCase());
        // Una transferencia compartida va a otras personas, no a una cuenta propia: queda como gasto (FIN-66).
        boolean transferenciaCompartida = pedido == TransactionType.TRANSFER && !elemento.shares().isEmpty();
        TransactionType tipo = transferenciaCompartida ? TransactionType.EXPENSE : pedido;
        UUID cuenta = referencias.cuentaPropia(elemento.accountId(), indice + ".accountId", false, errores);
        UUID destino = tipo == TransactionType.TRANSFER
                ? referencias.cuentaPropia(elemento.destinationAccountId(), indice + ".destinationAccountId",
                        true, errores)
                : null;
        UUID categoria = tipo == TransactionType.TRANSFER
                ? null
                : referencias.categoria(elemento.categoryId(), tipo, indice + ".categoryId", errores);
        List<Borrador.Destinatario> partes = destinatarios(elemento.shares(), indice, errores);

        String recibida = monedaRecibida(elemento.currencyCode(), indice + ".currencyCode", errores);
        boolean entreMonedas = cuenta != null && destino != null
                && !referencias.moneda(cuenta).equals(referencias.moneda(destino));
        if (cuenta != null && destino != null && !entreMonedas && elemento.destinationAmount() != null) {
            errores.add(ReferenciasDelUsuario.detalle(
                    "error.movimiento.monto-destino-solo-entre-monedas", indice + ".destinationAmount"));
        }

        Integer cuotas = elemento.plannedInstallmentCount() != null && elemento.plannedInstallmentCount() >= 2
                ? elemento.plannedInstallmentCount()
                : null;
        if (cuotas != null) {
            validarCuotas(cuotas, tipo, cuenta, recibida, elemento, indice + ".plannedInstallmentCount", errores);
        }

        if (errores.size() > erroresPrevios) {
            return null;
        }
        String monedaDeLaCuenta = referencias.moneda(cuenta);
        Transaction movimiento = new Transaction(ids.get(), userId, tipo, cuenta, destino, categoria,
                elemento.amount(), monedaDeLaCuenta, elemento.description().trim(), elemento.notes(),
                instante(elemento.occurredAt()), estado, origen, null, null,
                elemento.destinationAmount(), null, null, null, null, cuotas);
        return new Borrador(movimiento,
                recibida == null || recibida.equals(monedaDeLaCuenta) ? null : recibida,
                entreMonedas && elemento.destinationAmount() == null ? referencias.moneda(destino) : null,
                partes, transferenciaCompartida);
    }

    /**
     * Las reglas de las cuotas de un gasto pendiente (FIN-267), las mismas del PATCH (FIN-266): gasto pendiente, en una
     * tarjeta con corte y pago, sin fecha futura en la zona del perfil y con una unidad minima por cuota, medida en la
     * moneda del monto recibido. Con la cuenta ya rechazada solo se juzga lo que no depende de ella.
     */
    private void validarCuotas(int cuotas, TransactionType tipo, UUID cuenta, String recibida,
            CreateTransactionCommand elemento, String campo, List<DomainError> errores) {
        if (estado != TransactionStatus.PENDING || tipo != TransactionType.EXPENSE) {
            errores.add(ReferenciasDelUsuario.detalle("error.cuotas-planeadas.solo-gasto-pendiente", campo));
            return;
        }
        if (cuenta != null) {
            String sinCuotas = ReferenciasDelUsuario.claveSiNoAdmiteCuotas(referencias.cuenta(cuenta));
            if (sinCuotas != null) {
                errores.add(ReferenciasDelUsuario.detalle(sinCuotas, campo));
            }
            Currency moneda = monedas.get(recibida != null ? recibida : referencias.moneda(cuenta));
            if (moneda != null && PlanDeCompra.bajoElMinimo(elemento.amount(), cuotas, moneda)) {
                errores.add(ReferenciasDelUsuario.detalle("error.compra.monto-minimo", campo,
                        PlanDeCompra.unidadMinima(moneda).toPlainString(), moneda.code()));
            }
        }
        if (LocalDate.ofInstant(instante(elemento.occurredAt()), zona).isAfter(LocalDate.ofInstant(ahora, zona))) {
            errores.add(ReferenciasDelUsuario.detalle("error.cuotas-planeadas.fecha-futura", campo));
        }
    }

    /**
     * Cada parte, con la persona de su afiliacion aceptada. Una inexistente, ajena, no aceptada o mal formada da el
     * mismo error: distinguirlas diria algo de relaciones que el usuario no ve. Una persona sin acceso total es otro
     * error de esa parte, que el usuario ya puede ver en su listado (FIN-170).
     */
    private List<Borrador.Destinatario> destinatarios(List<ShareCommand> partes, String indice,
            List<DomainError> errores) {
        List<Borrador.Destinatario> destinatarios = new ArrayList<>(partes.size());
        for (int j = 0; j < partes.size(); j++) {
            ShareCommand parte = partes.get(j);
            UUID afiliacion = uuid(parte.affiliationId());
            UUID persona = afiliacion == null ? null : afiliadas.get(afiliacion);
            if (persona == null) {
                errores.add(ReferenciasDelUsuario.detalle("error.afiliacion.no-aceptada",
                        indice + ".shares[" + j + "].affiliationId"));
            } else if (sinAccesoTotal.contains(persona)) {
                errores.add(DomainError.of(ErrorCodes.FULL_ACCESS_REQUIRED.getCode(),
                        "error.afiliacion.persona-sin-acceso-total",
                        indice + ".shares[" + j + "].affiliationId"));
            } else {
                destinatarios.add(new Borrador.Destinatario(persona, parte.amount()));
            }
        }
        return destinatarios;
    }

    /** El id de una afiliacion como lo resuelve el lote; el caso de uso lo usa para saber de quien pedir el plan. */
    static UUID uuid(String valor) {
        if (valor == null) {
            return null;
        }
        try {
            return UUID.fromString(valor.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Ausente es la moneda de la cuenta. El formato de 3 letras ya lo valido CreateTransactionRequest. */
    private String monedaRecibida(String valor, String campo, List<DomainError> errores) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String codigo = valor.trim().toUpperCase();
        if (!monedas.containsKey(codigo)) {
            errores.add(ReferenciasDelUsuario.detalle("error.moneda.no-activa", campo));
            return null;
        }
        return codigo;
    }

    /** El formato ya lo valido CreateTransactionRequest; aqui solo falta decidir el de los vacios. */
    private Instant instante(String fecha) {
        return fecha == null || fecha.isBlank() ? ahora : OffsetDateTime.parse(fecha.trim()).toInstant();
    }
}
