package com.oscargabriel.financeapp.core.infrastructure.adapter.out.persistence;

import static com.oscargabriel.financeapp.core.support.TransactionMother.INSTANTE;
import static com.oscargabriel.financeapp.core.support.TransactionMother.PARTE_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.USER_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.USUARIO_B;
import static com.oscargabriel.financeapp.core.support.TransactionMother.USUARIO_C;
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

import com.oscargabriel.financeapp.core.domain.model.ExpenseShare;
import com.oscargabriel.financeapp.core.domain.model.ShareStatus;

class ColumnasDePartesTest {

    private static final UUID GASTO_ID = UUID.fromString("70000000-0000-7000-8000-0000000000b1");
    private static final UUID OTRA_PARTE_ID = UUID.fromString("70000000-0000-7000-8000-0000000000b2");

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

    private static List<ExpenseShare> dosPartes() {
        return List.of(
                new ExpenseShare(PARTE_ID, GASTO_ID, USER_ID, USUARIO_B, new BigDecimal("15000.0000"), "COP",
                        "Almuerzo", INSTANTE, ShareStatus.PENDING),
                new ExpenseShare(OTRA_PARTE_ID, GASTO_ID, USER_ID, USUARIO_C, new BigDecimal("12.5000"), "USD",
                        "Cena", INSTANTE.plusSeconds(60), ShareStatus.PAID));
    }

    private Object[] arreglo(String nombre) {
        assertThat(valores).containsKey(nombre);
        return (Object[]) valores.get(nombre);
    }

    @Test
    void bindeaUnaVezCadaUnoDeLosNueveParametrosYNuncaBindNull() {
        GenericExecuteSpec resultado = ColumnasDePartes.bindear(spec, dosPartes());

        assertThat(resultado).isSameAs(spec);
        assertThat(nombres).containsExactlyInAnyOrder("id", "sourceTransactionId", "payerId", "debtorId", "amount",
                "currencyCode", "description", "status", "occurredAt");
        verify(spec, never()).bindNull(anyString(), any(Class.class));
    }

    @Test
    void cadaParametroEsUnArregloDeLargoDosEnElOrdenDeLaLista() {
        ColumnasDePartes.bindear(spec, dosPartes());

        assertThat(valores).hasSize(9).allSatisfy((nombre, valor) -> assertThat((Object[]) valor).hasSize(2));
        assertThat(valores.get("id")).isInstanceOf(UUID[].class);
        assertThat(arreglo("id")).containsExactly(PARTE_ID, OTRA_PARTE_ID);
        assertThat(valores.get("sourceTransactionId")).isInstanceOf(UUID[].class);
        assertThat(arreglo("sourceTransactionId")).containsExactly(GASTO_ID, GASTO_ID);
        assertThat(valores.get("payerId")).isInstanceOf(UUID[].class);
        assertThat(arreglo("payerId")).containsExactly(USER_ID, USER_ID);
        assertThat(valores.get("debtorId")).isInstanceOf(UUID[].class);
        assertThat(arreglo("debtorId")).containsExactly(USUARIO_B, USUARIO_C);
        assertThat(valores.get("amount")).isInstanceOf(BigDecimal[].class);
        assertThat(arreglo("amount")).containsExactly(new BigDecimal("15000.0000"), new BigDecimal("12.5000"));
        assertThat(valores.get("currencyCode")).isInstanceOf(String[].class);
        assertThat(arreglo("currencyCode")).containsExactly("COP", "USD");
        assertThat(valores.get("description")).isInstanceOf(String[].class);
        assertThat(arreglo("description")).containsExactly("Almuerzo", "Cena");
        assertThat(valores.get("status")).isInstanceOf(String[].class);
        assertThat(arreglo("status")).containsExactly("PENDING", "PAID");
    }

    @Test
    void laFechaVaComoOffsetDateTimeEnUtc() {
        ColumnasDePartes.bindear(spec, dosPartes());

        assertThat(valores.get("occurredAt")).isInstanceOf(OffsetDateTime[].class);
        assertThat(arreglo("occurredAt")).containsExactly(INSTANTE.atOffset(ZoneOffset.UTC),
                INSTANTE.plusSeconds(60).atOffset(ZoneOffset.UTC));
    }
}
