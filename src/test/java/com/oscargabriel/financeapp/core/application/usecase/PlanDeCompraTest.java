package com.oscargabriel.financeapp.core.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.oscargabriel.financeapp.core.domain.model.Account;
import com.oscargabriel.financeapp.core.domain.model.InstallmentPurchase;
import com.oscargabriel.financeapp.core.domain.model.InstallmentRef;
import com.oscargabriel.financeapp.core.domain.model.PendingInstallmentPurchase;
import com.oscargabriel.financeapp.core.domain.model.Transaction;
import com.oscargabriel.financeapp.core.domain.model.TransactionOrigin;
import com.oscargabriel.financeapp.core.domain.model.TransactionStatus;
import com.oscargabriel.financeapp.core.support.CurrencyMother;
import com.oscargabriel.financeapp.core.support.InstallmentMother;
import com.oscargabriel.financeapp.core.support.TransactionMother;

class PlanDeCompraTest {

    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");

    /** Viernes 9 de octubre a las 10:00 en Bogota. */
    private static final Instant AHORA = Instant.parse("2026-10-09T15:00:00Z");

    private static final UUID GRUPO = UUID.fromString("71000000-0000-7000-8000-000000000001");

    private static final Transaction PENDIENTE = TransactionMother.conCuotasPlaneadas(
            TransactionMother.enGrupo(
                    TransactionMother.conFecha(
                            TransactionMother.en(TransactionMother.unGastoPendiente(), InstallmentMother.VISA_ID,
                                    null, "300000"),
                            Instant.parse("2026-10-08T15:00:00Z")),
                    GRUPO),
            3);

    private final PendingInstallmentPurchase convertido = PlanDeCompra.desdePendiente(PENDIENTE, visa(),
            CurrencyMother.cop(), BOGOTA, AHORA);

    @Test
    void armaLaCompraConLosDatosDelPendiente() {
        InstallmentPurchase compra = convertido.compra();

        assertThat(compra.id()).isNotNull();
        assertThat(compra.userId()).isEqualTo(PENDIENTE.userId());
        assertThat(compra.accountId()).isEqualTo(InstallmentMother.VISA_ID);
        assertThat(compra.categoryId()).isEqualTo(PENDIENTE.categoryId());
        assertThat(compra.amount()).isEqualByComparingTo("300000");
        assertThat(compra.currencyCode()).isEqualTo("COP");
        assertThat(compra.description()).isEqualTo(PENDIENTE.description());
        assertThat(compra.purchaseDate()).isEqualTo(LocalDate.of(2026, 10, 8));
        assertThat(compra.installmentCount()).isEqualTo(3);
        assertThat(compra.monthlyInterestRate()).isEqualByComparingTo("2");
    }

    @Test
    void laCuotaUnoEsElPendienteConfirmadoConSuMismoId() {
        Transaction cuotaUno = convertido.cuotaUno();

        assertThat(cuotaUno.id()).isEqualTo(PENDIENTE.id());
        assertThat(cuotaUno.status()).isEqualTo(TransactionStatus.CONFIRMED);
        assertThat(cuotaUno.amount()).isEqualByComparingTo("106000");
        assertThat(cuotaUno.occurredAt()).isEqualTo(Instant.parse("2026-11-05T05:00:00Z"));
        assertThat(cuotaUno.installment().purchaseId()).isEqualTo(convertido.compra().id());
        assertThat(cuotaUno.installment().number()).isEqualTo(1);
        assertThat(cuotaUno.installment().count()).isEqualTo(3);
        assertThat(cuotaUno.installment().principal()).isEqualByComparingTo("100000");
        assertThat(cuotaUno.plannedInstallmentCount()).isNull();
        assertThat(cuotaUno.original()).isNull();
    }

    @Test
    void laCuotaUnoConservaOrigenGrupoNotasYCuenta() {
        Transaction cuotaUno = convertido.cuotaUno();

        assertThat(cuotaUno.origin()).isEqualTo(TransactionOrigin.TELEGRAM);
        assertThat(cuotaUno.groupId()).isEqualTo(GRUPO);
        assertThat(cuotaUno.notes()).isEqualTo(PENDIENTE.notes());
        assertThat(cuotaUno.accountId()).isEqualTo(InstallmentMother.VISA_ID);
        assertThat(cuotaUno.categoryId()).isEqualTo(PENDIENTE.categoryId());
        assertThat(cuotaUno.description()).isEqualTo(PENDIENTE.description());
        assertThat(cuotaUno.userId()).isEqualTo(PENDIENTE.userId());
    }

    @Test
    void lasDemasCuotasSonGastosConfirmadosConIdsNuevos() {
        assertThat(convertido.demas()).hasSize(2);
        assertThat(convertido.demas()).extracting(Transaction::id)
                .doesNotContainNull()
                .doesNotContain(PENDIENTE.id())
                .doesNotHaveDuplicates();
        assertThat(convertido.demas()).extracting(Transaction::status)
                .containsOnly(TransactionStatus.CONFIRMED);
        assertThat(convertido.demas()).extracting(Transaction::amount)
                .usingComparatorForType(BigDecimal::compareTo, BigDecimal.class)
                .containsExactly(new BigDecimal("104000"), new BigDecimal("102000"));
        assertThat(convertido.demas()).extracting(Transaction::occurredAt).containsExactly(
                Instant.parse("2026-12-05T05:00:00Z"), Instant.parse("2027-01-05T05:00:00Z"));
        assertThat(convertido.demas()).extracting(Transaction::installment)
                .extracting(InstallmentRef::number, InstallmentRef::count, InstallmentRef::purchaseId)
                .containsExactly(
                        org.assertj.core.api.Assertions.tuple(2, 3, convertido.compra().id()),
                        org.assertj.core.api.Assertions.tuple(3, 3, convertido.compra().id()));
        assertThat(convertido.demas()).extracting(Transaction::plannedInstallmentCount).containsOnlyNulls();
    }

    @Test
    void lasDemasCuotasLlevanElOrigenDelPendienteSinGrupoNiNotas() {
        assertThat(PENDIENTE.notes()).isNotBlank();

        assertThat(convertido.demas()).extracting(Transaction::origin).containsOnly(TransactionOrigin.TELEGRAM);
        assertThat(convertido.demas()).extracting(Transaction::groupId).containsOnlyNulls();
        assertThat(convertido.demas()).extracting(Transaction::notes).containsOnlyNulls();
    }

    private static Account visa() {
        return InstallmentMother.cuentasConTarjetas().stream()
                .filter(c -> c.id().equals(InstallmentMother.VISA_ID))
                .findFirst()
                .orElseThrow();
    }
}
