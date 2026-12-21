package com.oscargabriel.financeapp.core.infrastructure.adapter.out.persistence;

import static com.oscargabriel.financeapp.core.support.InstallmentMother.COMPRA_ID;
import static com.oscargabriel.financeapp.core.support.InstallmentMother.HOY;
import static com.oscargabriel.financeapp.core.support.InstallmentMother.VISA_ID;
import static com.oscargabriel.financeapp.core.support.InstallmentMother.VISA_USD_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.INSTANTE;
import static com.oscargabriel.financeapp.core.support.TransactionMother.MERCADO_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.SALARIO_ID;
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
import java.time.Instant;
import java.time.LocalDate;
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

import com.oscargabriel.financeapp.core.domain.model.InstallmentPurchase;
import com.oscargabriel.financeapp.core.domain.model.InstallmentRef;
import com.oscargabriel.financeapp.core.domain.model.PendingInstallmentPurchase;
import com.oscargabriel.financeapp.core.domain.model.Transaction;
import com.oscargabriel.financeapp.core.domain.model.TransactionOrigin;
import com.oscargabriel.financeapp.core.domain.model.TransactionStatus;
import com.oscargabriel.financeapp.core.domain.model.TransactionType;
import com.oscargabriel.financeapp.core.support.InstallmentMother;

class ColumnasDeComprasTest {

    private static final UUID COMPRA_2_ID = UUID.fromString("90000000-0000-7000-8000-000000000002");
    private static final UUID CUOTA_1_ID = UUID.fromString("50000000-0000-7000-8000-000000000011");
    private static final UUID CUOTA_2_ID = UUID.fromString("50000000-0000-7000-8000-000000000012");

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

    private Object[] arreglo(String nombre) {
        assertThat(valores).containsKey(nombre);
        assertThat(valores.get(nombre)).isInstanceOf(Object[].class);
        return (Object[]) valores.get(nombre);
    }

    @Test
    void bindearComprasBindeaUnaVezCadaUnoDeLos10ParametrosEnOrdenYSinBindNull() {
        InstallmentPurchase primera = InstallmentMother.televisor();
        InstallmentPurchase segunda = new InstallmentPurchase(
                COMPRA_2_ID, USUARIO_B, VISA_USD_ID, SALARIO_ID,
                new BigDecimal("600.0000"), "USD", "Audifonos", LocalDate.of(2026, 10, 10),
                6, BigDecimal.ZERO);

        GenericExecuteSpec resultado = ColumnasDeCompras.bindearCompras(spec, List.of(primera, segunda));

        assertThat(resultado).isSameAs(spec);
        assertThat(nombres).containsExactlyInAnyOrder(
                "id", "userId", "accountId", "categoryId",
                "amount", "currencyCode", "description",
                "purchaseDate", "installmentCount", "monthlyInterestRate");
        verify(spec, never()).bindNull(anyString(), any(Class.class));

        assertThat(valores).hasSize(10).allSatisfy((nombre, valor) -> assertThat((Object[]) valor).hasSize(2));
        for (String uuid : List.of("id", "userId", "accountId", "categoryId")) {
            assertThat(valores.get(uuid)).as(uuid).isInstanceOf(UUID[].class);
        }
        for (String monto : List.of("amount", "monthlyInterestRate")) {
            assertThat(valores.get(monto)).as(monto).isInstanceOf(BigDecimal[].class);
        }
        for (String texto : List.of("currencyCode", "description")) {
            assertThat(valores.get(texto)).as(texto).isInstanceOf(String[].class);
        }
        assertThat(valores.get("purchaseDate")).isInstanceOf(LocalDate[].class);
        assertThat(valores.get("installmentCount")).isInstanceOf(Short[].class);

        assertThat(arreglo("id")).containsExactly(COMPRA_ID, COMPRA_2_ID);
        assertThat(arreglo("userId")).containsExactly(USER_ID, USUARIO_B);
        assertThat(arreglo("accountId")).containsExactly(VISA_ID, VISA_USD_ID);
        assertThat(arreglo("categoryId")).containsExactly(MERCADO_ID, SALARIO_ID);
        assertThat(arreglo("amount")).containsExactly(new BigDecimal("1200000"), new BigDecimal("600.0000"));
        assertThat(arreglo("currencyCode")).containsExactly("COP", "USD");
        assertThat(arreglo("description")).containsExactly("Televisor", "Audifonos");
        assertThat(arreglo("purchaseDate")).containsExactly(HOY, LocalDate.of(2026, 10, 10));
        assertThat(arreglo("installmentCount")).containsExactly((short) 3, (short) 6);
        assertThat(arreglo("monthlyInterestRate")).containsExactly(new BigDecimal("2.0000"), BigDecimal.ZERO);
    }

    @Test
    void bindearConversionesBindeaUserIdYUnaVezLos8ArreglosEnOrdenYSinBindNull() {
        InstallmentPurchase compraUno = InstallmentMother.televisor();
        InstallmentPurchase compraDos = new InstallmentPurchase(
                COMPRA_2_ID, USER_ID, VISA_USD_ID, MERCADO_ID,
                new BigDecimal("600.0000"), "USD", "Audifonos", LocalDate.of(2026, 10, 10),
                6, BigDecimal.ZERO);

        Instant vencimientoUno = Instant.parse("2026-11-05T05:00:00Z");
        Instant vencimientoDos = Instant.parse("2026-11-06T05:00:00Z");
        Instant pendienteUno = INSTANTE;
        Instant pendienteDos = Instant.parse("2026-09-21T15:15:00Z");

        Transaction cuotaUno = new Transaction(
                CUOTA_1_ID, USER_ID, TransactionType.EXPENSE, VISA_ID, null, MERCADO_ID,
                new BigDecimal("424000"), "COP", "Televisor", null, vencimientoUno,
                TransactionStatus.CONFIRMED, TransactionOrigin.TELEGRAM, null,
                new InstallmentRef(COMPRA_ID, 1, 3, new BigDecimal("400000")),
                null, null, null, null, null, null);
        Transaction cuotaDos = new Transaction(
                CUOTA_2_ID, USER_ID, TransactionType.EXPENSE, VISA_USD_ID, null, MERCADO_ID,
                new BigDecimal("100.0000"), "USD", "Audifonos", null, vencimientoDos,
                TransactionStatus.CONFIRMED, TransactionOrigin.TELEGRAM, null,
                new InstallmentRef(COMPRA_2_ID, 1, 6, new BigDecimal("100.0000")),
                null, null, null, null, null, null);

        PendingInstallmentPurchase primera = new PendingInstallmentPurchase(compraUno, cuotaUno, List.of(), pendienteUno);
        PendingInstallmentPurchase segunda = new PendingInstallmentPurchase(compraDos, cuotaDos, List.of(), pendienteDos);

        GenericExecuteSpec resultado = ColumnasDeCompras.bindearConversiones(spec, List.of(primera, segunda), USER_ID);

        assertThat(resultado).isSameAs(spec);
        assertThat(nombres).containsExactlyInAnyOrder(
                "userId", "id", "amount", "occurredAt", "purchaseId", "principal",
                "pendingAmount", "pendingOccurredAt", "pendingCount");
        verify(spec, never()).bindNull(anyString(), any(Class.class));

        assertThat(valores.get("userId")).isEqualTo(USER_ID);
        for (String uuid : List.of("id", "purchaseId")) {
            assertThat(valores.get(uuid)).as(uuid).isInstanceOf(UUID[].class);
        }
        for (String monto : List.of("amount", "principal", "pendingAmount")) {
            assertThat(valores.get(monto)).as(monto).isInstanceOf(BigDecimal[].class);
        }
        for (String fecha : List.of("occurredAt", "pendingOccurredAt")) {
            assertThat(valores.get(fecha)).as(fecha).isInstanceOf(OffsetDateTime[].class);
        }
        assertThat(valores.get("pendingCount")).isInstanceOf(Short[].class);

        assertThat(arreglo("id")).containsExactly(CUOTA_1_ID, CUOTA_2_ID);
        assertThat(arreglo("purchaseId")).containsExactly(COMPRA_ID, COMPRA_2_ID);
        assertThat(arreglo("amount")).containsExactly(new BigDecimal("424000"), new BigDecimal("100.0000"));
        assertThat(arreglo("principal")).containsExactly(new BigDecimal("400000"), new BigDecimal("100.0000"));
        assertThat(arreglo("pendingAmount")).containsExactly(new BigDecimal("1200000"), new BigDecimal("600.0000"));
        assertThat(arreglo("occurredAt")).containsExactly(
                OffsetDateTime.ofInstant(vencimientoUno, ZoneOffset.UTC),
                OffsetDateTime.ofInstant(vencimientoDos, ZoneOffset.UTC));
        assertThat(arreglo("pendingOccurredAt")).containsExactly(
                OffsetDateTime.ofInstant(pendienteUno, ZoneOffset.UTC),
                OffsetDateTime.ofInstant(pendienteDos, ZoneOffset.UTC));
        assertThat(arreglo("pendingCount")).containsExactly((short) 3, (short) 6);
    }
}
