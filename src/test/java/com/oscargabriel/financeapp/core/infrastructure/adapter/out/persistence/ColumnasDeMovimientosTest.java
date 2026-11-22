package com.oscargabriel.financeapp.core.infrastructure.adapter.out.persistence;

import static com.oscargabriel.financeapp.core.support.TransactionMother.DESTINO_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.GASTO_GUARDADO_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.GRUPO_COMPARTIDO_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.INSTANTE;
import static com.oscargabriel.financeapp.core.support.TransactionMother.MERCADO_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.ORIGEN_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.PARTE_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.PENDIENTE_COMPARTIDO_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.TRANSFERENCIA_GUARDADA_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.USD_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.USER_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.USUARIO_B;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.r2dbc.core.DatabaseClient.GenericExecuteSpec;

import com.oscargabriel.financeapp.core.domain.model.OriginalAmount;
import com.oscargabriel.financeapp.core.domain.model.Transaction;
import com.oscargabriel.financeapp.core.support.TransactionMother;

class ColumnasDeMovimientosTest {

    private static final UUID COMPRA_ID = UUID.fromString("70000000-0000-7000-8000-0000000000a1");

    private GenericExecuteSpec spec;
    private final List<String> nombres = new ArrayList<>();
    private final Map<String, Object> valores = new LinkedHashMap<>();

    @BeforeEach
    void preparaLaSpec() {
        spec = mock(GenericExecuteSpec.class);
        when(spec.bind(anyString(), any())).thenAnswer(invocacion -> {
            nombres.add(invocacion.getArgument(0));
            valores.put(invocacion.getArgument(0), invocacion.getArgument(1));
            return spec;
        });
    }

    /** Un gasto con nota y cuota, una transferencia entre monedas con moneda original y un pendiente compartido. */
    private static List<Transaction> tresMovimientos() {
        Transaction gasto = TransactionMother.conCuotasPlaneadas(
                TransactionMother.cuota(TransactionMother.unGastoGuardado(), COMPRA_ID), 3);
        Transaction transferencia = TransactionMother.convertidoDesde(
                TransactionMother.haciaOtraMoneda(TransactionMother.unaTransferenciaGuardada(), USD_ID,
                        new BigDecimal("25.5000")),
                new OriginalAmount(new BigDecimal("40.0000"), "EUR"));
        return List.of(gasto, transferencia, TransactionMother.unPendienteCompartido());
    }

    private Object[] arreglo(String nombre) {
        assertThat(valores).containsKey(nombre);
        assertThat(valores.get(nombre)).isInstanceOf(Object[].class);
        return (Object[]) valores.get(nombre);
    }

    @Test
    void bindeaUnaVezCadaUnoDeLos24ParametrosYNuncaBindNull() {
        GenericExecuteSpec resultado = ColumnasDeMovimientos.bindear(spec, tresMovimientos());

        assertThat(resultado).isSameAs(spec);
        assertThat(nombres).containsExactlyInAnyOrder(
                "id", "userId", "accountId", "destinationAccountId", "categoryId",
                "type", "currencyCode", "description", "notes", "status", "origin", "originalCurrencyCode",
                "amount", "installmentPrincipal", "destinationAmount", "originalAmount",
                "occurredAt",
                "recurrenceId", "installmentPurchaseId", "groupId", "sharedByUserId", "shareId",
                "installmentNumber", "plannedInstallmentCount");
        verify(spec, never()).bindNull(anyString(), any(Class.class));
    }

    @Test
    void cadaParametroEsUnArregloDeLargoTresEnElOrdenDeLaLista() {
        ColumnasDeMovimientos.bindear(spec, tresMovimientos());

        assertThat(valores).hasSize(24).allSatisfy((nombre, valor) -> assertThat((Object[]) valor).hasSize(3));
        assertThat(arreglo("id")).containsExactly(GASTO_GUARDADO_ID, TRANSFERENCIA_GUARDADA_ID,
                PENDIENTE_COMPARTIDO_ID);
        assertThat(arreglo("userId")).containsExactly(USER_ID, USER_ID, USUARIO_B);
        assertThat(arreglo("type")).containsExactly("EXPENSE", "TRANSFER", "EXPENSE");
        assertThat(arreglo("status")).containsExactly("CONFIRMED", "PENDING", "PENDING");
        assertThat(arreglo("origin")).containsExactly("WEB", "WEB", "WEB");
        assertThat(arreglo("currencyCode")).containsExactly("COP", "COP", "COP");
        assertThat(arreglo("description")).containsExactly("Fruta", "Ahorro del mes", "Almuerzo");
        assertThat(arreglo("amount")).containsExactly(new BigDecimal("30000.5000"), new BigDecimal("100000.0000"),
                new BigDecimal("15000.0000"));
    }

    @Test
    void losArreglosTraenNullDondeElMovimientoNoTieneElDato() {
        ColumnasDeMovimientos.bindear(spec, tresMovimientos());

        assertThat(arreglo("accountId")).containsExactly(ORIGEN_ID, ORIGEN_ID, null);
        assertThat(arreglo("destinationAccountId")).containsExactly(null, USD_ID, null);
        assertThat(arreglo("categoryId")).containsExactly(MERCADO_ID, null, null);
        assertThat(arreglo("notes")).containsExactly("En la plaza", null, null);
        assertThat(arreglo("destinationAmount")).containsExactly(null, new BigDecimal("25.5000"), null);
        assertThat(arreglo("originalAmount")).containsExactly(null, new BigDecimal("40.0000"), null);
        assertThat(arreglo("originalCurrencyCode")).containsExactly(null, "EUR", null);
        assertThat(arreglo("recurrenceId")).containsExactly(null, null, null);
        assertThat(arreglo("groupId")).containsExactly(null, null, GRUPO_COMPARTIDO_ID);
        assertThat(arreglo("sharedByUserId")).containsExactly(null, null, USER_ID);
        assertThat(arreglo("shareId")).containsExactly(null, null, PARTE_ID);
    }

    @Test
    void laCuotaVaEnSusTresArreglosYLasCuotasPlaneadasComoShort() {
        ColumnasDeMovimientos.bindear(spec, tresMovimientos());

        assertThat(arreglo("installmentPurchaseId")).containsExactly(COMPRA_ID, null, null);
        assertThat(arreglo("installmentPrincipal")).containsExactly(new BigDecimal("400000"), null, null);
        assertThat(valores.get("installmentNumber")).isInstanceOf(Short[].class);
        assertThat(arreglo("installmentNumber")).containsExactly((short) 2, null, null);
        assertThat(valores.get("plannedInstallmentCount")).isInstanceOf(Short[].class);
        assertThat(arreglo("plannedInstallmentCount")).containsExactly((short) 3, null, null);
    }

    @Test
    void laFechaVaComoOffsetDateTimeEnUtc() {
        ColumnasDeMovimientos.bindear(spec, tresMovimientos());

        assertThat(valores.get("occurredAt")).isInstanceOf(OffsetDateTime[].class);
        OffsetDateTime esperada = INSTANTE.atOffset(ZoneOffset.UTC);
        assertThat(arreglo("occurredAt")).containsExactly(esperada, esperada, esperada);
        assertThat(((OffsetDateTime[]) valores.get("occurredAt"))[0].getOffset()).isEqualTo(ZoneOffset.UTC);
    }

    @Test
    void losTiposDeLosArreglosSonLosDeLaColumna() {
        ColumnasDeMovimientos.bindear(spec, tresMovimientos());

        for (String uuid : List.of("id", "userId", "accountId", "destinationAccountId", "categoryId", "recurrenceId",
                "installmentPurchaseId", "groupId", "sharedByUserId", "shareId")) {
            assertThat(valores.get(uuid)).as(uuid).isInstanceOf(UUID[].class);
        }
        for (String texto : List.of("type", "currencyCode", "description", "notes", "status", "origin",
                "originalCurrencyCode")) {
            assertThat(valores.get(texto)).as(texto).isInstanceOf(String[].class);
        }
        for (String monto : List.of("amount", "installmentPrincipal", "destinationAmount", "originalAmount")) {
            assertThat(valores.get(monto)).as(monto).isInstanceOf(BigDecimal[].class);
        }
    }

    @Test
    void unSoloMovimientoBindeaArreglosDeLargoUno() {
        ColumnasDeMovimientos.bindear(spec, List.of(TransactionMother.unGastoGuardado()));

        assertThat(valores).hasSize(24).allSatisfy((nombre, valor) -> assertThat((Object[]) valor).hasSize(1));
        assertThat(arreglo("id")).containsExactly(GASTO_GUARDADO_ID);
        assertThat(arreglo("destinationAccountId")).containsExactly((Object) null);
    }

    @Test
    void laTransferenciaLlevaOrigenYDestinoCadaUnoEnSuArreglo() {
        ColumnasDeMovimientos.bindear(spec, List.of(TransactionMother.unaTransferenciaGuardada()));

        assertThat(arreglo("accountId")).containsExactly(ORIGEN_ID);
        assertThat(arreglo("destinationAccountId")).containsExactly(DESTINO_ID);
    }
}
