package com.oscargabriel.financeapp.core.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.oscargabriel.financeapp.compartido.support.TextoEnEspanol;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.compartido.support.RelojFijo;
import com.oscargabriel.financeapp.core.domain.model.Account;
import com.oscargabriel.financeapp.core.domain.model.Category;
import com.oscargabriel.financeapp.core.domain.model.Transaction;
import com.oscargabriel.financeapp.core.domain.model.TransactionOrigin;
import com.oscargabriel.financeapp.core.domain.model.TransactionStatus;
import com.oscargabriel.financeapp.core.domain.model.TransactionType;
import com.oscargabriel.financeapp.core.support.TransactionMother;

class AprobacionDePendientesTest {

    private static final Map<UUID, Account> CUENTAS = TransactionMother.cuentasDelUsuario().stream()
            .collect(Collectors.toMap(Account::id, Function.identity()));

    private static final Map<UUID, Category> CATEGORIAS = TransactionMother.categoriasDelUsuario().stream()
            .collect(Collectors.toMap(Category::id, Function.identity()));

    private final AprobacionDePendientes aprobacion = new AprobacionDePendientes(CUENTAS, CATEGORIAS, RelojFijo.AHORA);

    @Test
    void unPendienteConCuentaActivaCategoriaVivaYSaldoSeAprueba() {
        assertThatCode(() -> aprobacion.exigir(gasto(TransactionMother.ORIGEN_ID, "50000")))
                .doesNotThrowAnyException();
    }

    @Test
    void unaCuentaDesactivadaEsUnConflictoSobreLaCuenta() {
        assertThatThrownBy(() -> aprobacion.exigir(gasto(TransactionMother.INACTIVA_ID, "1000")))
                .satisfies(e -> errores(e, ErrorCategory.CONFLICT, tuple("accountId", ErrorCodes.INVALID_STATE.getCode())));
    }

    @Test
    void unaCategoriaBorradaEsUnConflictoSobreLaCategoria() {
        Transaction pendiente = conCategoria(gasto(TransactionMother.ORIGEN_ID, "1000"), UUID.randomUUID());

        assertThatThrownBy(() -> aprobacion.exigir(pendiente))
                .satisfies(e -> errores(e, ErrorCategory.CONFLICT, tuple("categoryId", ErrorCodes.INVALID_STATE.getCode())));
    }

    @Test
    void unaCategoriaQueNoAplicaAlTipoEsUnConflictoSobreLaCategoria() {
        Transaction pendiente = conCategoria(gasto(TransactionMother.ORIGEN_ID, "1000"), TransactionMother.SALARIO_ID);

        assertThatThrownBy(() -> aprobacion.exigir(pendiente))
                .satisfies(e -> errores(e, ErrorCategory.CONFLICT, tuple("categoryId", ErrorCodes.INVALID_STATE.getCode())));
    }

    /** Un pendiente compartido se aprueba uno a uno, con la cuenta y la categoria que elija quien lo recibe (FIN-66). */
    @Test
    void enUnGrupoUnPendienteSinCuentaEsUnConflictoSobreLaCuentaYNadaMas() {
        Transaction sinCuenta = new Transaction(UUID.randomUUID(), TransactionMother.USER_ID,
                TransactionType.EXPENSE, null, null, null, new BigDecimal("30000"), "COP", "Cena", null,
                TransactionMother.INSTANTE, TransactionStatus.PENDING, TransactionOrigin.WEB, null, null, null, null,
                UUID.randomUUID(), TransactionMother.USUARIO_B, UUID.randomUUID());

        assertThatThrownBy(() -> aprobacion.exigirGrupo(List.of(gasto(TransactionMother.ORIGEN_ID, "1000"), sinCuenta)))
                .satisfies(e -> errores(e, ErrorCategory.CONFLICT,
                        tuple("[1].accountId", ErrorCodes.INVALID_STATE.getCode())));
    }

    @Test
    void unaTransferenciaNoLlevaCategoriaQueValidar() {
        Transaction pendiente = TransactionMother.unaTransferenciaPendienteEntre(TransactionMother.ORIGEN_ID,
                TransactionMother.DESTINO_ID);

        assertThatCode(() -> aprobacion.exigir(pendiente)).doesNotThrowAnyException();
    }

    @Test
    void conLaCuentaDesactivadaYSinSaldoSoloSalenLosErroresDeEstado() {
        Transaction pendiente = conCategoria(gasto(TransactionMother.INACTIVA_ID, "900000"), UUID.randomUUID());

        assertThatThrownBy(() -> aprobacion.exigir(pendiente))
                .satisfies(e -> errores(e, ErrorCategory.CONFLICT,
                        tuple("accountId", ErrorCodes.INVALID_STATE.getCode()),
                        tuple("categoryId", ErrorCodes.INVALID_STATE.getCode())));
    }

    @Test
    void sinSaldoEsUnConflictoSobreElMonto() {
        assertThatThrownBy(() -> aprobacion.exigir(gasto(TransactionMother.ORIGEN_ID, "1500000")))
                .satisfies(e -> errores(e, ErrorCategory.CONFLICT, tuple("amount", ErrorCodes.INSUFFICIENT_FUNDS.getCode())));
    }

    @Test
    void enGrupoCadaErrorDeEstadoLlevaElIndiceDelPendiente() {
        List<Transaction> grupo = List.of(gasto(TransactionMother.ORIGEN_ID, "1000"),
                conCategoria(gasto(TransactionMother.INACTIVA_ID, "1000"), UUID.randomUUID()));

        assertThatThrownBy(() -> aprobacion.exigirGrupo(grupo))
                .satisfies(e -> errores(e, ErrorCategory.CONFLICT,
                        tuple("[1].accountId", ErrorCodes.INVALID_STATE.getCode()),
                        tuple("[1].categoryId", ErrorCodes.INVALID_STATE.getCode())));
    }

    @Test
    void enGrupoElSaldoSeValidaSobreElEfectoConjunto() {
        List<Transaction> grupo = List.of(gasto(TransactionMother.ORIGEN_ID, "600000"),
                gasto(TransactionMother.ORIGEN_ID, "600000"));

        assertThatThrownBy(() -> aprobacion.exigirGrupo(grupo))
                .satisfies(e -> errores(e, ErrorCategory.CONFLICT,
                        tuple("[1].amount", ErrorCodes.INSUFFICIENT_FUNDS.getCode())));
    }

    @Test
    void enGrupoUnIngresoCompensaUnGasto() {
        Transaction ingreso = TransactionMother.conEstado(TransactionMother.en(TransactionMother.unIngresoGuardado(),
                TransactionMother.ORIGEN_ID, null, "600000"), TransactionStatus.PENDING);
        List<Transaction> grupo = List.of(gasto(TransactionMother.ORIGEN_ID, "1500000"), ingreso);

        assertThatCode(() -> aprobacion.exigirGrupo(grupo)).doesNotThrowAnyException();
    }

    /** Ahorros tiene 100000. El saldo se acumula en el orden de la peticion (FIN-139). */
    @Nested
    class EnOrden {

        private final Transaction primero = TransactionMother.conId(
                gasto(TransactionMother.DESTINO_ID, "70000"), UUID.randomUUID());

        @Test
        void elSegundoGastoYaNoCabe() {
            Transaction segundo = TransactionMother.conId(gasto(TransactionMother.DESTINO_ID, "70000"), UUID.randomUUID());

            Map<UUID, List<DomainError>> fallidos = aprobacion.enOrden(List.of(primero, segundo));

            assertThat(fallidos).containsOnlyKeys(segundo.id());
            assertThat(fallidos.get(segundo.id()))
                    .extracting(DomainError::field, DomainError::code, TextoEnEspanol::es)
                    .containsExactly(tuple("amount", ErrorCodes.INSUFFICIENT_FUNDS.getCode(),
                            "Saldo insuficiente en Ahorros: quedaría en -40000 COP"));
        }

        @Test
        void unIngresoPosteriorNoRescataUnGastoAnterior() {
            Transaction gasto = TransactionMother.conId(gasto(TransactionMother.DESTINO_ID, "150000"), UUID.randomUUID());

            Map<UUID, List<DomainError>> fallidos = aprobacion.enOrden(List.of(gasto, ingreso("100000")));

            assertThat(fallidos).containsOnlyKeys(gasto.id());
            assertThat(fallidos.get(gasto.id())).extracting(DomainError::field, DomainError::code)
                    .containsExactly(tuple("amount", ErrorCodes.INSUFFICIENT_FUNDS.getCode()));
        }

        @Test
        void unIngresoAnteriorCubreUnGastoPosterior() {
            Transaction gasto = TransactionMother.conId(gasto(TransactionMother.DESTINO_ID, "150000"), UUID.randomUUID());

            assertThat(aprobacion.enOrden(List.of(ingreso("100000"), gasto))).isEmpty();
        }

        @Test
        void loQueFallaPorEstadoNoConsumeSaldo() {
            Transaction borrada = TransactionMother.conId(conCategoria(primero, UUID.randomUUID()), UUID.randomUUID());
            Transaction segundo = TransactionMother.conId(gasto(TransactionMother.DESTINO_ID, "70000"), UUID.randomUUID());

            Map<UUID, List<DomainError>> fallidos = aprobacion.enOrden(List.of(borrada, segundo));

            assertThat(fallidos).containsOnlyKeys(borrada.id());
            assertThat(fallidos.get(borrada.id())).extracting(DomainError::field, DomainError::code)
                    .containsExactly(tuple("categoryId", ErrorCodes.INVALID_STATE.getCode()));
        }

        @Test
        void unaCuentaDesactivadaFallaSobreLaCuentaYLosDemasPasan() {
            Transaction inactiva = TransactionMother.conId(gasto(TransactionMother.INACTIVA_ID, "1000"), UUID.randomUUID());

            Map<UUID, List<DomainError>> fallidos = aprobacion.enOrden(List.of(inactiva, primero));

            assertThat(fallidos).containsOnlyKeys(inactiva.id());
            assertThat(fallidos.get(inactiva.id())).extracting(DomainError::field, DomainError::code)
                    .containsExactly(tuple("accountId", ErrorCodes.INVALID_STATE.getCode()));
        }

        @Test
        void unCompartidoFallaSobreLaCuentaSinPrefijo() {
            Transaction sinCuenta = new Transaction(UUID.randomUUID(), TransactionMother.USER_ID,
                    TransactionType.EXPENSE, null, null, null, new BigDecimal("30000"), "COP", "Cena", null,
                    TransactionMother.INSTANTE, TransactionStatus.PENDING, TransactionOrigin.WEB, null, null, null,
                    null, UUID.randomUUID(), TransactionMother.USUARIO_B, UUID.randomUUID());

            Map<UUID, List<DomainError>> fallidos = aprobacion.enOrden(List.of(primero, sinCuenta));

            assertThat(fallidos).containsOnlyKeys(sinCuenta.id());
            assertThat(fallidos.get(sinCuenta.id())).extracting(DomainError::field, DomainError::code)
                    .containsExactly(tuple("accountId", ErrorCodes.INVALID_STATE.getCode()));
        }

        @Test
        void losFallidosSalenEnElOrdenDeLaPeticion() {
            Transaction inactiva = TransactionMother.conId(gasto(TransactionMother.INACTIVA_ID, "1000"), UUID.randomUUID());
            Transaction sinSaldo = TransactionMother.conId(gasto(TransactionMother.DESTINO_ID, "900000"), UUID.randomUUID());

            assertThat(aprobacion.enOrden(List.of(sinSaldo, primero, inactiva)).keySet())
                    .containsExactly(sinSaldo.id(), inactiva.id());
        }

        private static Transaction ingreso(String monto) {
            return TransactionMother.conId(TransactionMother.conEstado(TransactionMother.en(
                    TransactionMother.unIngresoGuardado(), TransactionMother.DESTINO_ID, null, monto),
                    TransactionStatus.PENDING), UUID.randomUUID());
        }
    }

    private static Transaction gasto(UUID cuenta, String monto) {
        return TransactionMother.conEstado(TransactionMother.en(TransactionMother.unGastoGuardado(), cuenta, null, monto),
                TransactionStatus.PENDING);
    }

    private static Transaction conCategoria(Transaction t, UUID categoria) {
        return TransactionMother.conCategoria(t, categoria);
    }

    private static void errores(Throwable error, ErrorCategory categoria, Tuple... esperados) {
        DomainException bre = (DomainException) error;
        assertThat(bre.getCategory()).isEqualTo(categoria);
        assertThat(bre.getErrors())
                .extracting(DomainError::field, DomainError::code)
                .containsExactlyInAnyOrder(esperados);
    }
}
