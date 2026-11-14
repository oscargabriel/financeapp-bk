package com.oscargabriel.financeapp.core.support;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import com.oscargabriel.financeapp.core.domain.model.Account;
import com.oscargabriel.financeapp.core.domain.model.AccountType;
import com.oscargabriel.financeapp.core.domain.model.Category;
import com.oscargabriel.financeapp.core.domain.model.CategoryScope;
import com.oscargabriel.financeapp.core.domain.model.CreateTransactionCommand;
import com.oscargabriel.financeapp.core.domain.model.InstallmentRef;
import com.oscargabriel.financeapp.core.domain.model.OriginalAmount;
import com.oscargabriel.financeapp.core.domain.model.Transaction;
import com.oscargabriel.financeapp.core.domain.model.TransactionOrigin;
import com.oscargabriel.financeapp.core.domain.model.TransactionStatus;
import com.oscargabriel.financeapp.core.domain.model.TransactionType;
import com.oscargabriel.financeapp.core.domain.model.UpdateTransactionCommand;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.CreateTransactionRequest;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.ShareRequest;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.UpdateTransactionRequest;

/** Cuentas, categorias y elementos de lote para las pruebas del alta de transacciones. */
public final class TransactionMother {

    public static final UUID USER_ID = UUID.fromString("10000000-0000-7000-8000-000000000001");

    public static final UUID ORIGEN_ID = UUID.fromString("30000000-0000-7000-8000-000000000001");
    public static final UUID DESTINO_ID = UUID.fromString("30000000-0000-7000-8000-000000000002");
    public static final UUID USD_ID = UUID.fromString("30000000-0000-7000-8000-000000000003");
    public static final UUID INACTIVA_ID = UUID.fromString("30000000-0000-7000-8000-000000000004");
    /** Una cuenta que el usuario no tiene: de otro usuario o inexistente, da igual. */
    public static final UUID AJENA_ID = UUID.fromString("20000000-0000-7000-8000-000000000001");

    public static final UUID MERCADO_ID = UUID.fromString("40000000-0000-7000-8000-000000000001");
    public static final UUID SALARIO_ID = UUID.fromString("40000000-0000-7000-8000-000000000002");
    public static final UUID AMBAS_ID = UUID.fromString("40000000-0000-7000-8000-000000000003");

    public static final UUID GRUPO_COMPARTIDO_ID = UUID.fromString("70000000-0000-7000-8000-000000000001");
    public static final UUID PARTE_ID = UUID.fromString("70000000-0000-7000-8000-000000000002");
    public static final UUID PENDIENTE_COMPARTIDO_ID = UUID.fromString("70000000-0000-7000-8000-000000000003");

    public static final String FECHA = "2026-09-20T10:15:00-05:00";

    private TransactionMother() {
    }

    /** Ahorros ya tiene los 100.000 de unaTransferenciaGuardada: sacarla de ahi no la deja en negativo (FA-133). */
    public static List<Account> cuentasDelUsuario() {
        return List.of(
                new Account(ORIGEN_ID, "Efectivo", AccountType.CASH, "COP", new BigDecimal("1000000.0000"),
                        new BigDecimal("1000000.0000"), null, null, null, null, true),
                new Account(DESTINO_ID, "Ahorros", AccountType.SAVINGS, "COP", BigDecimal.ZERO,
                        new BigDecimal("100000.0000"), null, null, null, null, true),
                new Account(USD_ID, "Ahorros USD", AccountType.SAVINGS, "USD", new BigDecimal("1200.0000"),
                        new BigDecimal("1200.0000"), null, null, null, null, true),
                new Account(INACTIVA_ID, "Nequi", AccountType.DEBIT, "COP", new BigDecimal("80000.0000"),
                        new BigDecimal("80000.0000"), null, null, null, null, false));
    }

    public static List<Category> categoriasDelUsuario() {
        return List.of(
                new Category(MERCADO_ID, "Mercado", CategoryScope.EXPENSE, "shopping-cart", "#2E7D32", true, false),
                new Category(SALARIO_ID, "Salario", CategoryScope.INCOME, "wallet", "#1B5E20", true, false),
                new Category(AMBAS_ID, "Reintegros", CategoryScope.BOTH, null, null, false, false));
    }

    public static Elemento unGasto() {
        return new Elemento().type("EXPENSE").accountId(ORIGEN_ID.toString())
                .categoryId(MERCADO_ID.toString()).amount(new BigDecimal("50000"))
                .description("Mercado de la semana").occurredAt(FECHA);
    }

    public static Elemento unIngreso() {
        return new Elemento().type("INCOME").accountId(ORIGEN_ID.toString())
                .categoryId(SALARIO_ID.toString()).amount(new BigDecimal("200000"))
                .description("Pago quincena").occurredAt(FECHA);
    }

    public static Elemento unaTransferencia() {
        return new Elemento().type("TRANSFER").accountId(ORIGEN_ID.toString())
                .destinationAccountId(DESTINO_ID.toString()).amount(new BigDecimal("100000"))
                .description("Ahorro del mes").occurredAt(FECHA);
    }

    /** Afiliaciones aceptadas del usuario con B y con C (FIN-66). */
    public static final String AFILIACION_B = "60000000-0000-7000-8000-000000000001";
    public static final String AFILIACION_C = "60000000-0000-7000-8000-000000000002";
    public static final UUID USUARIO_B = UUID.fromString("10000000-0000-7000-8000-00000000000b");
    public static final UUID USUARIO_C = UUID.fromString("10000000-0000-7000-8000-00000000000c");

    public static ShareRequest parte(String afiliacion, String monto) {
        return new ShareRequest(afiliacion, monto == null ? null : new BigDecimal(monto));
    }

    /** Una transferencia a dos personas: sin destino propio, con categoria de gasto, y las partes suman el total. */
    public static Elemento unaTransferenciaCompartida() {
        return new Elemento().type("TRANSFER").accountId(ORIGEN_ID.toString()).categoryId(MERCADO_ID.toString())
                .amount(new BigDecimal("100000")).description("Regalo").occurredAt(FECHA)
                .shares(parte(AFILIACION_B, "60000"), parte(AFILIACION_C, "40000"));
    }

    public static final UUID GASTO_GUARDADO_ID = UUID.fromString("50000000-0000-7000-8000-000000000001");
    public static final UUID TRANSFERENCIA_GUARDADA_ID = UUID.fromString("50000000-0000-7000-8000-000000000002");

    /** "2026-09-20T10:15:00-05:00" en UTC, como vuelve de la base. */
    public static final Instant INSTANTE = Instant.parse("2026-09-20T15:15:00Z");

    public static Transaction unGastoGuardado() {
        return new Transaction(GASTO_GUARDADO_ID, USER_ID, TransactionType.EXPENSE, ORIGEN_ID, null, MERCADO_ID,
                new BigDecimal("30000.5000"), "COP", "Fruta", "En la plaza", INSTANTE, TransactionStatus.CONFIRMED,
                TransactionOrigin.WEB, null, null, null, null, null, null, null, null);
    }

    public static Transaction unGastoGuardadoEn(UUID cuenta) {
        Transaction gasto = unGastoGuardado();
        return new Transaction(gasto.id(), gasto.userId(), gasto.type(), cuenta, null, gasto.categoryId(),
                gasto.amount(), gasto.currencyCode(), gasto.description(), gasto.notes(), gasto.occurredAt(),
                gasto.status(), gasto.origin(), gasto.recurrenceId(), gasto.installment(), gasto.destinationAmount(), gasto.original(), gasto.groupId(), gasto.sharedByUserId(), gasto.shareId(), gasto.plannedInstallmentCount());
    }

    /** El mismo gasto guardado, pero como lo deja el asistente: sin aprobar. */
    public static Transaction unGastoPendiente() {
        Transaction t = unGastoGuardado();
        return new Transaction(t.id(), t.userId(), t.type(), t.accountId(), t.destinationAccountId(),
                t.categoryId(), t.amount(), t.currencyCode(), t.description(), t.notes(), t.occurredAt(),
                TransactionStatus.PENDING, TransactionOrigin.TELEGRAM, t.recurrenceId(), t.installment(), t.destinationAmount(), t.original(), t.groupId(), t.sharedByUserId(), t.shareId(), t.plannedInstallmentCount());
    }

    /** El mismo movimiento con otra fecha: despues de RelojFijo.AHORA queda programado (FA-106). */
    public static Transaction conFecha(Transaction t, Instant fecha) {
        return new Transaction(t.id(), t.userId(), t.type(), t.accountId(), t.destinationAccountId(),
                t.categoryId(), t.amount(), t.currencyCode(), t.description(), t.notes(), fecha, t.status(),
                t.origin(), t.recurrenceId(), t.installment(), t.destinationAmount(), t.original(), t.groupId(), t.sharedByUserId(), t.shareId(), t.plannedInstallmentCount());
    }

    /** El mismo movimiento como cuota 2 de 3 de una compra en cuotas (FA-108). */
    public static Transaction cuota(Transaction t, UUID compra) {
        return new Transaction(t.id(), t.userId(), t.type(), t.accountId(), t.destinationAccountId(),
                t.categoryId(), t.amount(), t.currencyCode(), t.description(), t.notes(), t.occurredAt(), t.status(),
                t.origin(), t.recurrenceId(), new InstallmentRef(compra, 2, 3, new BigDecimal("400000")), t.destinationAmount(), t.original(), t.groupId(), t.sharedByUserId(), t.shareId(), t.plannedInstallmentCount());
    }

    /** El mismo movimiento como ocurrencia de una serie (FA-107). */    public static Transaction deLaSerie(Transaction t, UUID serie) {
        return new Transaction(t.id(), t.userId(), t.type(), t.accountId(), t.destinationAccountId(),
                t.categoryId(), t.amount(), t.currencyCode(), t.description(), t.notes(), t.occurredAt(), t.status(),
                t.origin(), serie, t.installment(), t.destinationAmount(), t.original(), t.groupId(), t.sharedByUserId(), t.shareId(), t.plannedInstallmentCount());
    }

    /** El mismo movimiento como transferencia hacia una cuenta de otra moneda, con lo que entra al destino (FA-51). */
    public static Transaction haciaOtraMoneda(Transaction t, UUID destino, BigDecimal montoDestino) {
        return new Transaction(t.id(), t.userId(), TransactionType.TRANSFER, t.accountId(), destino, null,
                t.amount(), t.currencyCode(), t.description(), t.notes(), t.occurredAt(), t.status(), t.origin(),
                t.recurrenceId(), t.installment(), montoDestino, null, t.groupId(), t.sharedByUserId(), t.shareId(), t.plannedInstallmentCount());
    }

    /** El mismo movimiento como convertido desde otra moneda (FA-51). */
    public static Transaction convertidoDesde(Transaction t, OriginalAmount original) {
        return new Transaction(t.id(), t.userId(), t.type(), t.accountId(), t.destinationAccountId(),
                t.categoryId(), t.amount(), t.currencyCode(), t.description(), t.notes(), t.occurredAt(),
                TransactionStatus.PENDING, t.origin(), t.recurrenceId(), t.installment(), t.destinationAmount(),
                original, t.groupId(), t.sharedByUserId(), t.shareId(), t.plannedInstallmentCount());
    }

    public static final UUID INGRESO_GUARDADO_ID = UUID.fromString("50000000-0000-7000-8000-000000000003");

    public static Transaction unIngresoGuardado() {
        return new Transaction(INGRESO_GUARDADO_ID, USER_ID, TransactionType.INCOME, ORIGEN_ID, null, SALARIO_ID,
                new BigDecimal("200000.0000"), "COP", "Pago quincena", null, INSTANTE, TransactionStatus.CONFIRMED,
                TransactionOrigin.WEB, null, null, null, null, null, null, null, null);
    }

    /** El mismo movimiento con otro monto, sobre otra cuenta origen y otro destino si es transferencia. */
    public static Transaction en(Transaction t, UUID cuenta, UUID destino, String monto) {
        return new Transaction(t.id(), t.userId(), t.type(), cuenta, destino, t.categoryId(), new BigDecimal(monto),
                t.currencyCode(), t.description(), t.notes(), t.occurredAt(), t.status(), t.origin(),
                t.recurrenceId(), t.installment(), t.destinationAmount(), t.original(), t.groupId(), t.sharedByUserId(), t.shareId(), t.plannedInstallmentCount());
    }

    public static Transaction conEstado(Transaction t, TransactionStatus estado) {
        return new Transaction(t.id(), t.userId(), t.type(), t.accountId(), t.destinationAccountId(),
                t.categoryId(), t.amount(), t.currencyCode(), t.description(), t.notes(), t.occurredAt(), estado,
                t.origin(), t.recurrenceId(), t.installment(), t.destinationAmount(), t.original(), t.groupId(), t.sharedByUserId(), t.shareId(), t.plannedInstallmentCount());
    }

    /** El mismo movimiento con las cuotas que se le planearon (FIN-266). */
    public static Transaction conCuotasPlaneadas(Transaction t, Integer cuotas) {
        return new Transaction(t.id(), t.userId(), t.type(), t.accountId(), t.destinationAccountId(),
                t.categoryId(), t.amount(), t.currencyCode(), t.description(), t.notes(), t.occurredAt(), t.status(),
                t.origin(), t.recurrenceId(), t.installment(), t.destinationAmount(), t.original(), t.groupId(),
                t.sharedByUserId(), t.shareId(), cuotas);
    }

    public static Transaction conCategoria(Transaction t, UUID categoria) {
        return new Transaction(t.id(), t.userId(), t.type(), t.accountId(), t.destinationAccountId(), categoria,
                t.amount(), t.currencyCode(), t.description(), t.notes(), t.occurredAt(), t.status(), t.origin(),
                t.recurrenceId(), t.installment(), t.destinationAmount(), t.original(), t.groupId(), t.sharedByUserId(), t.shareId(), t.plannedInstallmentCount());
    }

    public static Transaction conOrigen(Transaction t, TransactionOrigin origen) {
        return new Transaction(t.id(), t.userId(), t.type(), t.accountId(), t.destinationAccountId(),
                t.categoryId(), t.amount(), t.currencyCode(), t.description(), t.notes(), t.occurredAt(), t.status(),
                origen, t.recurrenceId(), t.installment(), t.destinationAmount(), t.original(), t.groupId(), t.sharedByUserId(), t.shareId(), t.plannedInstallmentCount());
    }

    public static Transaction conId(Transaction t, UUID id) {
        return new Transaction(id, t.userId(), t.type(), t.accountId(), t.destinationAccountId(),
                t.categoryId(), t.amount(), t.currencyCode(), t.description(), t.notes(), t.occurredAt(), t.status(),
                t.origin(), t.recurrenceId(), t.installment(), t.destinationAmount(), t.original(), t.groupId(), t.sharedByUserId(), t.shareId(), t.plannedInstallmentCount());
    }

    /** El mismo movimiento en un grupo de pendientes (FIN-58). */
    public static Transaction enGrupo(Transaction t, UUID grupo) {
        return new Transaction(t.id(), t.userId(), t.type(), t.accountId(), t.destinationAccountId(),
                t.categoryId(), t.amount(), t.currencyCode(), t.description(), t.notes(), t.occurredAt(), t.status(),
                t.origin(), t.recurrenceId(), t.installment(), t.destinationAmount(), t.original(), grupo, t.sharedByUserId(), t.shareId(), t.plannedInstallmentCount());
    }

    /** Un gasto que otra persona compartio: pendiente, sin cuenta ni categoria, con su grupo y su parte (FIN-66). */
    public static Transaction unPendienteCompartido() {
        return new Transaction(PENDIENTE_COMPARTIDO_ID, USUARIO_B, TransactionType.EXPENSE, null,
                null, null, new BigDecimal("15000.0000"), "COP", "Almuerzo", null, INSTANTE,
                TransactionStatus.PENDING, TransactionOrigin.WEB, null, null, null, null, GRUPO_COMPARTIDO_ID, USER_ID,
                PARTE_ID, null);
    }

    public static Transaction unaTransferenciaGuardada() {
        return new Transaction(TRANSFERENCIA_GUARDADA_ID, USER_ID, TransactionType.TRANSFER, ORIGEN_ID, DESTINO_ID,
                null, new BigDecimal("100000.0000"), "COP", "Ahorro del mes", null, INSTANTE,
                TransactionStatus.CONFIRMED, TransactionOrigin.WEB, null, null, null, null, null, null, null, null);
    }

    public static Transaction unaTransferenciaPendienteEntre(UUID origen, UUID destino) {
        Transaction t = unaTransferenciaGuardada();
        return new Transaction(t.id(), t.userId(), t.type(), origen, destino, t.categoryId(), t.amount(),
                t.currencyCode(), t.description(), t.notes(), t.occurredAt(), TransactionStatus.PENDING,
                TransactionOrigin.TELEGRAM, t.recurrenceId(), t.installment(), t.destinationAmount(), t.original(), t.groupId(), t.sharedByUserId(), t.shareId(), t.plannedInstallmentCount());
    }

    public static Parche unParche() {
        return new Parche();
    }

    /** Builder del parche de un movimiento: todo en null, que es "no cambia". */
    public static final class Parche {

        private String type;
        private String accountId;
        private String destinationAccountId;
        private String categoryId;
        private BigDecimal amount;
        private String description;
        private String occurredAt;
        private BigDecimal destinationAmount;
        private Integer plannedInstallmentCount;

        public Parche plannedInstallmentCount(Integer valor) {
            this.plannedInstallmentCount = valor;
            return this;
        }

        public Parche destinationAmount(BigDecimal valor) {
            this.destinationAmount = valor;
            return this;
        }

        public Parche type(String valor) {
            this.type = valor;
            return this;
        }

        public Parche accountId(String valor) {
            this.accountId = valor;
            return this;
        }

        public Parche destinationAccountId(String valor) {
            this.destinationAccountId = valor;
            return this;
        }

        public Parche categoryId(String valor) {
            this.categoryId = valor;
            return this;
        }

        public Parche amount(BigDecimal valor) {
            this.amount = valor;
            return this;
        }

        public Parche description(String valor) {
            this.description = valor;
            return this;
        }

        public Parche occurredAt(String valor) {
            this.occurredAt = valor;
            return this;
        }

        public UpdateTransactionCommand build() {
            return new UpdateTransactionCommand(type, accountId, destinationAccountId, categoryId, amount,
                    description, occurredAt, destinationAmount, plannedInstallmentCount);
        }

        /** El mismo parche como llega en el cuerpo, para validar sus reglas de formato. */
        public UpdateTransactionRequest request() {
            return new UpdateTransactionRequest(type, accountId, destinationAccountId, categoryId, amount,
                    description, occurredAt, destinationAmount, plannedInstallmentCount);
        }
    }

    /** Builder de un elemento del lote: los records no traen withers. */
    public static final class Elemento {

        private String type;
        private String accountId;
        private String destinationAccountId;
        private String categoryId;
        private BigDecimal amount;
        private BigDecimal destinationAmount;
        private String currencyCode;
        private String description;
        private String notes;
        private String occurredAt;
        private List<ShareRequest> shares;
        private Integer plannedInstallmentCount;

        /** Sin argumentos, la lista vacia: un movimiento sin compartir. */
        public Elemento shares(ShareRequest... partes) {
            this.shares = Arrays.asList(partes);
            return this;
        }

        public Elemento type(String valor) {
            this.type = valor;
            return this;
        }

        public Elemento accountId(String valor) {
            this.accountId = valor;
            return this;
        }

        public Elemento destinationAccountId(String valor) {
            this.destinationAccountId = valor;
            return this;
        }

        public Elemento categoryId(String valor) {
            this.categoryId = valor;
            return this;
        }

        public Elemento amount(BigDecimal valor) {
            this.amount = valor;
            return this;
        }

        public Elemento destinationAmount(BigDecimal valor) {
            this.destinationAmount = valor;
            return this;
        }

        public Elemento currencyCode(String valor) {
            this.currencyCode = valor;
            return this;
        }

        public Elemento description(String valor) {
            this.description = valor;
            return this;
        }

        public Elemento notes(String valor) {
            this.notes = valor;
            return this;
        }

        public Elemento occurredAt(String valor) {
            this.occurredAt = valor;
            return this;
        }

        /** Las cuotas planeadas no viajan en el request web: solo las trae el asistente. */
        public Elemento plannedInstallmentCount(Integer valor) {
            this.plannedInstallmentCount = valor;
            return this;
        }

        public CreateTransactionCommand build() {
            CreateTransactionCommand base = request().toCommand();
            return new CreateTransactionCommand(base.type(), base.accountId(), base.destinationAccountId(),
                    base.categoryId(), base.amount(), base.destinationAmount(), base.currencyCode(),
                    base.description(), base.notes(), base.occurredAt(), base.shares(), plannedInstallmentCount);
        }

        /** El mismo elemento como llega en el cuerpo, para validar sus reglas de formato. */
        public CreateTransactionRequest request() {
            return new CreateTransactionRequest(type, accountId, destinationAccountId, categoryId, amount,
                    destinationAmount, currencyCode, description, notes, occurredAt, shares);
        }
    }
}
