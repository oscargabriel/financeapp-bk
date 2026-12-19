package com.oscargabriel.financeapp.ia.application.usecase;

import static com.oscargabriel.financeapp.ia.domain.model.AssistantChannel.TELEGRAM;
import static com.oscargabriel.financeapp.ia.domain.model.AssistantChannel.WEB_CHAT;
import static com.oscargabriel.financeapp.ia.support.AsistenteMother.AHORROS_ID;
import static com.oscargabriel.financeapp.ia.support.AsistenteMother.AHORROS_USD_ID;
import static com.oscargabriel.financeapp.ia.support.AsistenteMother.EFECTIVO_ID;
import static com.oscargabriel.financeapp.ia.support.AsistenteMother.MERCADO_ID;
import static com.oscargabriel.financeapp.ia.support.AsistenteMother.OTROS_GASTOS_ID;
import static com.oscargabriel.financeapp.ia.support.AsistenteMother.OTROS_INGRESOS_ID;
import static com.oscargabriel.financeapp.ia.support.AsistenteMother.REINTEGROS_ID;
import static com.oscargabriel.financeapp.ia.support.AsistenteMother.SALARIO_ID;
import static com.oscargabriel.financeapp.ia.support.AsistenteMother.USER_ID;
import static com.oscargabriel.financeapp.ia.support.AsistenteMother.unMovimiento;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atMost;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;
import com.oscargabriel.financeapp.compartido.support.TextosReales;
import com.oscargabriel.financeapp.ia.application.config.ConversacionProperties;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DemasiadasPeticionesException;
import com.oscargabriel.financeapp.ia.application.config.CupoDeMensajesProperties;
import com.oscargabriel.financeapp.ia.domain.model.AssistantBalance;
import com.oscargabriel.financeapp.ia.domain.model.AssistantChannel;
import com.oscargabriel.financeapp.ia.domain.model.AssistantContext;
import com.oscargabriel.financeapp.ia.domain.model.AssistantContext.CategoriaConAmbito;
import com.oscargabriel.financeapp.ia.domain.model.AssistantConversation;
import com.oscargabriel.financeapp.ia.domain.model.AssistantDecision;
import com.oscargabriel.financeapp.ia.domain.model.AssistantFile;
import com.oscargabriel.financeapp.ia.domain.model.AssistantFileType;
import com.oscargabriel.financeapp.ia.domain.model.AssistantMessage;
import com.oscargabriel.financeapp.ia.domain.model.AssistantReply;
import com.oscargabriel.financeapp.ia.domain.model.AssistantReply.AssistantIntent;
import com.oscargabriel.financeapp.ia.domain.model.AssistantReport;
import com.oscargabriel.financeapp.ia.domain.model.CategoryScope;
import com.oscargabriel.financeapp.ia.domain.model.CreatedGroup;
import com.oscargabriel.financeapp.ia.domain.model.CreatedMovement;
import com.oscargabriel.financeapp.ia.domain.model.NewMovement;
import com.oscargabriel.financeapp.ia.domain.exceptions.CorreccionRechazadaException;
import com.oscargabriel.financeapp.ia.domain.exceptions.DescarteRechazadoException;
import com.oscargabriel.financeapp.ia.domain.model.FailedConfirmation;
import com.oscargabriel.financeapp.ia.domain.model.AssistantContext.PendienteDelGrupo;
import com.oscargabriel.financeapp.ia.domain.model.GroupChanges;
import com.oscargabriel.financeapp.ia.domain.model.GroupOutcome;
import com.oscargabriel.financeapp.ia.domain.model.GroupPending;
import com.oscargabriel.financeapp.ia.domain.model.PendingCorrection;
import com.oscargabriel.financeapp.ia.domain.model.RememberedGroup;
import com.oscargabriel.financeapp.ia.domain.model.RegisteredGroup;
import com.oscargabriel.financeapp.ia.domain.model.RegisteredMovement;
import com.oscargabriel.financeapp.ia.domain.model.PreferenciasDelUsuario;
import com.oscargabriel.financeapp.ia.domain.model.ReportFilter;
import com.oscargabriel.financeapp.ia.domain.model.TransactionType;
import com.oscargabriel.financeapp.ia.domain.model.UserCategory;
import com.oscargabriel.financeapp.ia.domain.port.out.AssistantModelPort;
import com.oscargabriel.financeapp.ia.domain.port.out.BalanceQueryPort;
import com.oscargabriel.financeapp.ia.domain.port.out.ConversationPort;
import com.oscargabriel.financeapp.ia.domain.port.out.NamesQueryPort;
import com.oscargabriel.financeapp.ia.domain.port.out.GroupChangesPort;
import com.oscargabriel.financeapp.ia.domain.port.out.PendingMovementPort;
import com.oscargabriel.financeapp.ia.domain.port.out.PreferenciasQueryPort;
import com.oscargabriel.financeapp.ia.domain.port.out.RememberedGroupPort;
import com.oscargabriel.financeapp.ia.domain.port.out.ReportQueryPort;
import com.oscargabriel.financeapp.ia.domain.port.out.SeriesCatchUpPort;
import com.oscargabriel.financeapp.ia.support.AsistenteMother;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssistantUseCaseTest {

    private static final String NO_SOPORTADO_ES = "Solo puedo registrar un gasto, un ingreso o una transferencia, y "
            + "consultar tus movimientos o tu saldo.";
    private static final String TEXTO = "lo que escribio el usuario";
    private static final AssistantMessage MENSAJE = AssistantMessage.deTexto(TEXTO);
    private static final Instant AHORA = Instant.parse("2026-10-08T15:00:00Z");
    private static final Clock RELOJ = Clock.fixed(AHORA, ZoneId.of("America/Bogota"));
    private static final UUID REGISTRADO_ID = UUID.fromString("30000000-0000-7000-8000-000000000001");
    private static final UUID GRUPO_ID = UUID.fromString("71000000-0000-7000-8000-000000000001");
    private static final Duration VENCE = Duration.ofMinutes(10);

    @Mock
    private AssistantModelPort modelo;

    @Mock
    private NamesQueryPort nombres;

    @Mock
    private PreferenciasQueryPort preferencias;

    @Mock
    private PendingMovementPort pendientes;

    @Mock
    private GroupChangesPort correcciones;

    @Mock
    private SeriesCatchUpPort series;

    @Mock
    private ReportQueryPort reportes;

    @Mock
    private BalanceQueryPort saldos;

    @Mock
    private ConversationPort conversaciones;

    @Mock
    private RememberedGroupPort grupos;

    @Captor
    private ArgumentCaptor<List<NewMovement>> nuevos;

    @Captor
    private ArgumentCaptor<AssistantContext> contexto;

    private final List<UserCategory> categoriasDelUsuario = new ArrayList<>(AsistenteMother.categorias());

    @BeforeEach
    void escenario() {
        when(nombres.findActiveAccounts(USER_ID)).thenReturn(Flux.fromIterable(AsistenteMother.cuentas()));
        when(nombres.findLiveCategories(USER_ID)).thenAnswer(invocacion -> Flux.fromIterable(categoriasDelUsuario));
        elUsuarioTiene("es", DateFormat.DMY, NumberFormat.DOT_COMMA);
        when(pendientes.register(eq(USER_ID), any(), any())).thenAnswer(invocacion -> Mono.just(registrados(
                invocacion.<List<NewMovement>>getArgument(2).size())));
        when(series.catchUp(USER_ID)).thenReturn(Mono.empty());
        when(conversaciones.find(eq(USER_ID), any())).thenReturn(Mono.empty());
        when(conversaciones.save(eq(USER_ID), any(), any())).thenReturn(Mono.empty());
        when(conversaciones.delete(eq(USER_ID), any())).thenReturn(Mono.empty());
        when(grupos.find(eq(USER_ID), any())).thenReturn(Mono.empty());
        when(grupos.save(eq(USER_ID), any(), any())).thenReturn(Mono.empty());
        when(grupos.delete(eq(USER_ID), any())).thenReturn(Mono.empty());
        when(grupos.pendientes(eq(USER_ID), any())).thenReturn(Flux.empty());
    }

    /** El primero con REGISTRADO_ID, los demas con ids que siguen; todos en GRUPO_ID. */
    private static RegisteredGroup registrados(int cuantos) {
        return new RegisteredGroup(GRUPO_ID, IntStream.range(0, cuantos)
                .mapToObj(i -> new RegisteredMovement(i == 0 ? REGISTRADO_ID : UUID.randomUUID(), "PENDING", AHORA))
                .toList());
    }

    /** Las preferencias guardadas del usuario: el idioma y los dos formatos que el message sigue (FIN-236). */
    private void elUsuarioTiene(String idioma, DateFormat fechas, NumberFormat numeros) {
        when(preferencias.find(USER_ID)).thenReturn(Mono.just(
                new PreferenciasDelUsuario(Locale.of(idioma), fechas, numeros)));
    }

    private AssistantUseCase useCase() {
        return useCase(RELOJ);
    }

    private AssistantUseCase useCase(Clock reloj) {
        return useCase(reloj, 10);
    }

    private AssistantUseCase useCase(Clock reloj, int mensajesPorMinuto) {
        return new AssistantUseCase(modelo, nombres, preferencias, pendientes, correcciones, series, reportes, saldos,
                conversaciones, grupos, reloj, new ConversacionProperties(VENCE), TextosReales.puerto(),
                new CupoDeMensajes(reloj, new CupoDeMensajesProperties(mensajesPorMinuto, 200, 10_000)));
    }

    private void elModeloDecide(AssistantDecision decision) {
        when(modelo.interpretar(eq(MENSAJE), any())).thenReturn(Mono.just(decision));
    }

    /** Una llamada a crear_movimiento por movimiento, en ese orden. */
    private void elModeloDecide(AssistantDecision.CrearMovimiento... movimientos) {
        elModeloDecide(new AssistantDecision.CrearMovimientos(List.of(movimientos)));
    }

    private static AssistantDecision.CrearMovimiento gasto(String monto, String cuenta, String categoria,
            String descripcion, String fecha) {
        return new AssistantDecision.CrearMovimiento("EXPENSE", monto, cuenta, null, categoria, descripcion, fecha);
    }

    /** FIN-160: un gasto de Mercado con la cuenta que eligio el modelo y las palabras con que el usuario la nombro. */
    private static AssistantDecision.CrearMovimiento gastoDicho(String cuenta, String cuentaDicha) {
        return new AssistantDecision.CrearMovimiento("EXPENSE", "20000", cuenta, null, "Mercado", "Almuerzo", null,
                null, null, null, cuentaDicha, null);
    }

    /** FIN-137: un producto de un recibo, en Efectivo, de Mercado y del 5 de octubre. */
    private static AssistantDecision.CrearMovimiento producto(String monto, String recibo, String total,
            String categoriaRecibo) {
        return new AssistantDecision.CrearMovimiento("EXPENSE", monto, "Efectivo", null, "Mercado", "Producto " + monto,
                "2026-10-05", recibo, total, categoriaRecibo);
    }

    private List<NewMovement> registrados() {
        verify(pendientes).register(eq(USER_ID), eq(WEB_CHAT), nuevos.capture());
        return nuevos.getValue();
    }

    private void esAclaracion(AssistantReply respuesta, String... contiene) {
        assertThat(respuesta.intent()).isEqualTo(AssistantIntent.NEEDS_CLARIFICATION);
        assertThat(respuesta.message()).contains(contiene);
        assertThat(respuesta.group()).isNull();
        assertThat(respuesta.report()).isNull();
        assertThat(respuesta.balance()).isNull();
    }

    @Test
    void esperaLaSuscripcionAntesDeConsumirCupoOLeerContexto() {
        var caso = useCase(RELOJ, 1);
        elModeloDecide(new AssistantDecision.SinFuncion());

        caso.atender(USER_ID, WEB_CHAT, MENSAJE);

        verifyNoInteractions(nombres, preferencias, conversaciones, grupos, modelo);
        StepVerifier.create(caso.atender(USER_ID, TELEGRAM, MENSAJE)).expectNextCount(1).verifyComplete();
    }

    @Test
    void webYTelegramCompartenElCupoYUnRechazoNoTocaContextoNiPendientes() {
        var caso = useCase(RELOJ, 2);
        elModeloDecide(new AssistantDecision.SinFuncion());

        StepVerifier.create(caso.atender(USER_ID, WEB_CHAT, MENSAJE)).expectNextCount(1).verifyComplete();
        StepVerifier.create(caso.atender(USER_ID, TELEGRAM, MENSAJE)).expectNextCount(1).verifyComplete();
        clearInvocations(nombres, preferencias, conversaciones, grupos, modelo, pendientes);

        StepVerifier.create(caso.atender(USER_ID, WEB_CHAT, MENSAJE))
                .expectError(DemasiadasPeticionesException.class).verify();
        verifyNoInteractions(nombres, preferencias, conversaciones, grupos, modelo, pendientes);
    }

    @Test
    void laFallaDelModeloConservaElTurnoYaAdmitido() {
        var caso = useCase(RELOJ, 1);
        var falla = new DomainException(ErrorCategory.UPSTREAM_FAILURE, ErrorCodes.EXTERNAL_SERVICE_ERROR,
                "error.asistente.no-disponible", "server");
        when(modelo.interpretar(eq(MENSAJE), any())).thenReturn(Mono.error(falla));

        StepVerifier.create(caso.atender(USER_ID, WEB_CHAT, MENSAJE))
                .expectErrorSatisfies(error -> assertThat(error).isSameAs(falla)).verify();
        StepVerifier.create(caso.atender(USER_ID, TELEGRAM, MENSAJE))
                .expectError(DemasiadasPeticionesException.class).verify();
    }

    @Test
    void sinPreferenciasGuardadasRespondeEnEspanolConDmyYDotComma() {
        when(preferencias.find(USER_ID)).thenReturn(Mono.empty());
        when(saldos.findSums(eq(USER_ID), any(), any())).thenReturn(Mono.just(AsistenteMother.sumas()));
        when(saldos.findAccounts(USER_ID)).thenReturn(Flux.just(AsistenteMother.saldoDeEfectivo()));
        elModeloDecide(new AssistantDecision.ConsultarSaldo("2026-10-01", "2026-10-31"));

        StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                .assertNext(respuesta -> assertThat(respuesta.message()).isEqualTo(
                        "Del 01/10/2026 al 31/10/2026: ingresos 3.000.000 COP, gastos 1.200.000 COP, neto 1.800.000 COP. "
                                + "Desde siempre, neto 1.500.000 COP."))
                .verifyComplete();

        verify(preferencias).find(USER_ID);
    }

    @Test
    void sinPreferenciasGuardadasElTextoNoSoportadoSigueEnEspanol() {
        when(preferencias.find(USER_ID)).thenReturn(Mono.empty());
        elModeloDecide(new AssistantDecision.SinFuncion());

        StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                .assertNext(respuesta -> assertThat(respuesta.message()).isEqualTo(NO_SOPORTADO_ES))
                .verifyComplete();
    }

    @Test
    void elModeloRecibeElTextoLaFechaDeHoyYLosNombresDeLasCuentasYCategoriasActivas() {
        elModeloDecide(new AssistantDecision.SinFuncion());

        StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE)).expectNextCount(1).verifyComplete();

        verify(modelo).interpretar(eq(MENSAJE), contexto.capture());
        assertThat(contexto.getValue().hoy()).isEqualTo(LocalDate.of(2026, 10, 8));
        assertThat(contexto.getValue().cuentas()).containsExactly("Efectivo", "Ahorros", "Ahorros USD");
        assertThat(contexto.getValue().categorias()).containsExactly(
                new CategoriaConAmbito("Mercado", CategoryScope.EXPENSE),
                new CategoriaConAmbito("Salario", CategoryScope.INCOME),
                new CategoriaConAmbito("Reintegros", CategoryScope.BOTH),
                new CategoriaConAmbito("Otros gastos", CategoryScope.EXPENSE),
                new CategoriaConAmbito("Otros ingresos", CategoryScope.INCOME));
    }

    /** FIN-57: el archivo no cambia nada en el caso de uso; lo que el modelo saque de el se resuelve como un texto. */
    @Test
    void unMensajeConArchivoLlegaEnteroAlModeloYSuDecisionSeResuelveIgual() {
        AssistantMessage conRecibo = new AssistantMessage("con la efectivo",
                List.of(new AssistantFile(AssistantFileType.JPEG, new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x01})));
        when(modelo.interpretar(any(), any())).thenReturn(Mono.just(new AssistantDecision.CrearMovimientos(
                List.of(gasto("20000", "efectivo", "mercado", "Almuerzo", null)))));
        ArgumentCaptor<AssistantMessage> recibido = ArgumentCaptor.forClass(AssistantMessage.class);

        StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,conRecibo))
                .assertNext(respuesta -> assertThat(respuesta.intent()).isEqualTo(AssistantIntent.CREATE_TRANSACTION))
                .verifyComplete();

        verify(modelo).interpretar(recibido.capture(), any());
        assertThat(recibido.getValue()).isSameAs(conRecibo);
    }

    @Nested
    class CrearMovimiento {

        @Test
        void registraElGastoComoPendienteYLoDevuelveConLosNombres() {
            elModeloDecide(gasto("20000", "efectivo", "MERCADO", " Almuerzo ", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE))
                    .assertNext(respuesta -> {
                        assertThat(respuesta.intent()).isEqualTo(AssistantIntent.CREATE_TRANSACTION);
                        assertThat(respuesta.group()).isEqualTo(new CreatedGroup(GRUPO_ID, List.of(
                                new CreatedMovement(1, REGISTRADO_ID, TransactionType.EXPENSE, "PENDING",
                                        new BigDecimal("20000"), "COP", "Almuerzo", AHORA, "Efectivo", null,
                                        "Mercado", null))));
                        assertThat(respuesta.message()).isEqualTo(
                                "Registre un gasto de 20.000 COP en Efectivo (Mercado). Confirmalo o descartalo.");
                        assertThat(respuesta.report()).isNull();
                        assertThat(respuesta.balance()).isNull();
                    })
                    .verifyComplete();

            verify(pendientes).register(eq(USER_ID), eq(WEB_CHAT), nuevos.capture());
            assertThat(nuevos.getValue().getFirst()).isEqualTo(new NewMovement(TransactionType.EXPENSE, EFECTIVO_ID, null,
                    MERCADO_ID, new BigDecimal("20000"), "COP", "Almuerzo", null, null));
        }

        /** FIN-112: el canal lo fija quien llama y llega tal cual al alta. */
        @ParameterizedTest
        @EnumSource(AssistantChannel.class)
        void registraConElCanalPorElQueEntroLaPeticion(AssistantChannel canal) {
            elModeloDecide(gasto("20000", "efectivo", "mercado", "Almuerzo", null));

            StepVerifier.create(useCase().atender(USER_ID, canal, MENSAJE)).expectNextCount(1).verifyComplete();

            verify(pendientes).register(eq(USER_ID), eq(canal), any());
        }

        @Test
        void registraUnIngresoConSuCategoriaDeIngreso() {
            elModeloDecide(new AssistantDecision.CrearMovimiento("income", "1500000", "Ahorros", null, "salario",
                    "Quincena", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE)).expectNextCount(1).verifyComplete();

            verify(pendientes).register(eq(USER_ID), eq(WEB_CHAT), nuevos.capture());
            assertThat(nuevos.getValue().getFirst()).extracting(NewMovement::type, NewMovement::accountId, NewMovement::categoryId)
                    .containsExactly(TransactionType.INCOME, AHORROS_ID, SALARIO_ID);
        }

        /** La categoria que mande el modelo en una transferencia se ignora: no la lleva. */
        @Test
        void registraUnaTransferenciaSinCategoria() {
            elModeloDecide(new AssistantDecision.CrearMovimiento("TRANSFER", "100000", "Efectivo", "ahorros",
                    "Mercado", "Ahorro", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE))
                    .assertNext(r -> assertThat(r.group().transactions().getFirst())
                            .extracting(CreatedMovement::account, CreatedMovement::destinationAccount,
                                    CreatedMovement::category)
                            .containsExactly("Efectivo", "Ahorros", null))
                    .verifyComplete();

            verify(pendientes).register(eq(USER_ID), eq(WEB_CHAT), nuevos.capture());
            assertThat(nuevos.getValue().getFirst()).extracting(NewMovement::accountId, NewMovement::destinationAccountId,
                    NewMovement::categoryId).containsExactly(EFECTIVO_ID, AHORROS_ID, null);
        }

        @Test
        void unaCuentaQueNoExistePideAclaracionConLasCuentasDelUsuario() {
            elModeloDecide(gasto("20000", "Bancolombia", "Mercado", "Almuerzo", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE))
                    .assertNext(r -> esAclaracion(r, "Bancolombia", "Efectivo", "Ahorros"))
                    .verifyComplete();
            verifyNoInteractions(pendientes);
        }

        /** FIN-160: el modelo eligio una cuenta del usuario que el usuario no nombro. */
        @Test
        void unaCuentaQueElUsuarioNoNombroPideAclaracionConLoQueDijo() {
            elModeloDecide(gastoDicho("Efectivo", "visa gold"));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> esAclaracion(r, "visa gold", "Efectivo", "Ahorros"))
                    .verifyComplete();
            verifyNoInteractions(pendientes);
        }

        @Test
        void sinLoQueDijoElUsuarioFaltaLaCuentaAunqueVengaUna() {
            elModeloDecide(gastoDicho("Efectivo", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> esAclaracion(r, "Falta la cuenta", "Efectivo", "Ahorros"))
                    .verifyComplete();
            verifyNoInteractions(pendientes);
        }

        @Test
        void conLaCuentaVaciaLaAclaracionNombraLoQueDijo() {
            elModeloDecide(gastoDicho("", "visa gold"));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> esAclaracion(r, "No encontre la cuenta «visa gold»"))
                    .verifyComplete();
            verifyNoInteractions(pendientes);
        }

        @Test
        void loDichoQueNombraVariasPideAclaracion() {
            elModeloDecide(gastoDicho("Ahorros USD", "usd ahorros"));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> esAclaracion(r, "Hay varias opciones", "usd ahorros"))
                    .verifyComplete();
            verifyNoInteractions(pendientes);
        }

        @Test
        void loDichoComoParteDelNombreRegistra() {
            elModeloDecide(gastoDicho("Ahorros USD", "la de usd"));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).expectNextCount(1).verifyComplete();

            assertThat(registrados().getFirst().accountId()).isEqualTo(AHORROS_USD_ID);
        }

        @Test
        void unaCuentaDestinoQueElUsuarioNoNombroPideAclaracion() {
            elModeloDecide(new AssistantDecision.CrearMovimiento("TRANSFER", "100000", "Efectivo", "Ahorros", null,
                    "Ahorro", null, null, null, null, "efectivo", "nequi"));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> esAclaracion(r, "nequi", "Efectivo", "Ahorros"))
                    .verifyComplete();
            verifyNoInteractions(pendientes);
        }

        /** Nequi existe pero esta desactivada: la consulta de nombres no la trae, como una ajena. */
        @Test
        void unaCuentaDesactivadaPideAclaracion() {
            elModeloDecide(gasto("20000", "Nequi", "Mercado", "Almuerzo", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE))
                    .assertNext(r -> esAclaracion(r, "Nequi"))
                    .verifyComplete();
            verifyNoInteractions(pendientes);
        }

        @Test
        void unaCategoriaAmbiguaPideAclaracion() {
            categoriasDelUsuario.add(new UserCategory(UUID.randomUUID(), "mercado ", CategoryScope.EXPENSE, false));
            elModeloDecide(gasto("20000", "Efectivo", "Mercado", "Almuerzo", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE))
                    .assertNext(r -> esAclaracion(r, "Mercado"))
                    .verifyComplete();
            verifyNoInteractions(pendientes);
        }

        /** Salario es de ingreso: para un gasto no cuenta, y Mercado no sirve para un ingreso. */
        @Test
        void unaCategoriaQueNoAplicaAlTipoPideAclaracion() {
            elModeloDecide(gasto("20000", "Efectivo", "Salario", "Almuerzo", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE))
                    .assertNext(r -> esAclaracion(r, "Salario", "Mercado"))
                    .verifyComplete();
            verifyNoInteractions(pendientes);
        }

        /** FIN-145: sin categoria, la de respaldo del tipo, sin pedir aclaracion. */
        @Test
        void unGastoSinCategoriaQuedaEnOtrosGastos() {
            elModeloDecide(gasto("20000", "Efectivo", null, "Sex shop", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> {
                        assertThat(r.intent()).isEqualTo(AssistantIntent.CREATE_TRANSACTION);
                        assertThat(r.message()).contains("(Otros gastos)");
                    })
                    .verifyComplete();

            assertThat(registrados().getFirst().categoryId()).isEqualTo(OTROS_GASTOS_ID);
            verify(conversaciones).delete(USER_ID, WEB_CHAT);
        }

        @Test
        void unIngresoSinCategoriaQuedaEnOtrosIngresos() {
            elModeloDecide(new AssistantDecision.CrearMovimiento("INCOME", "50000", "Efectivo", null, " ", "Rifa",
                    null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> assertThat(r.group().transactions().getFirst().category())
                            .isEqualTo("Otros ingresos"))
                    .verifyComplete();

            assertThat(registrados().getFirst().categoryId()).isEqualTo(OTROS_INGRESOS_ID);
        }

        /** FIN-144 garantiza las de respaldo; sin ellas, la aclaracion de antes en vez de un 500. */
        @Test
        void sinLaDeRespaldoPideLaCategoria() {
            categoriasDelUsuario.removeIf(UserCategory::fallback);
            elModeloDecide(gasto("20000", "Efectivo", null, "Almuerzo", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> esAclaracion(r, "Falta la categoria", "Mercado"))
                    .verifyComplete();
            verifyNoInteractions(pendientes);
        }

        @ParameterizedTest
        @ValueSource(strings = {"0", "-5000", "veinte mil", "1.12345", "100000000000000"})
        void unMontoInvalidoPideAclaracion(String monto) {
            elModeloDecide(gasto(monto, "Efectivo", "Mercado", "Almuerzo", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE))
                    .assertNext(r -> esAclaracion(r, "monto"))
                    .verifyComplete();
            verifyNoInteractions(pendientes);
        }

        @Test
        void unTipoDesconocidoPideAclaracion() {
            elModeloDecide(new AssistantDecision.CrearMovimiento("PRESTAMO", "20000", "Efectivo", null, "Mercado",
                    "Almuerzo", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE))
                    .assertNext(r -> esAclaracion(r, "tipo"))
                    .verifyComplete();
            verifyNoInteractions(pendientes);
        }

        @Test
        void unaDescripcionVaciaOLargaPideAclaracion() {
            elModeloDecide(gasto("20000", "Efectivo", "Mercado", "x".repeat(256), null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE))
                    .assertNext(r -> esAclaracion(r, "descripcion"))
                    .verifyComplete();
            verifyNoInteractions(pendientes);
        }

        @ParameterizedTest
        @ValueSource(strings = {"2026-10-08", " "})
        void sinFechaOConLaDeHoyUsaElInstanteDeLaPeticion(String fecha) {
            elModeloDecide(gasto("20000", "Efectivo", "Mercado", "Almuerzo", fecha));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE)).expectNextCount(1).verifyComplete();

            verify(pendientes).register(eq(USER_ID), eq(WEB_CHAT), nuevos.capture());
            assertThat(nuevos.getValue().getFirst().occurredAt()).isNull();
        }

        @Test
        void otroDiaVaALasDoceDeEseDiaEnLaZonaDeLaAplicacion() {
            elModeloDecide(gasto("20000", "Efectivo", "Mercado", "Almuerzo", "2026-10-05"));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE)).expectNextCount(1).verifyComplete();

            verify(pendientes).register(eq(USER_ID), eq(WEB_CHAT), nuevos.capture());
            assertThat(nuevos.getValue().getFirst().occurredAt()).isEqualTo("2026-10-05T12:00-05:00");
        }

        @Test
        void unaFechaQueNoEsUnDiaPideAclaracion() {
            elModeloDecide(gasto("20000", "Efectivo", "Mercado", "Almuerzo", "ayer"));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE))
                    .assertNext(r -> esAclaracion(r, "fecha"))
                    .verifyComplete();
            verifyNoInteractions(pendientes);
        }

        /** Lo que rechaza el alta (aqui, una cuenta desactivada) se le explica al usuario con el mismo mensaje. */
        @Test
        void loQueRechazaElAltaPideAclaracionConSuMensaje() {
            when(pendientes.register(eq(USER_ID), any(), any()))
                    .thenReturn(Mono.error(new DomainException(ErrorCategory.INVALID_INPUT, List.of(DomainError.of(
                            ErrorCodes.VALIDATION_ERROR.getCode(), "error.cuenta.desactivada", "[0].accountId")))));
            elModeloDecide(gasto("20000", "Ahorros USD", "Mercado", "Almuerzo", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE))
                    .assertNext(r -> esAclaracion(r, "No pude completar lo que pediste: La cuenta esta desactivada."))
                    .verifyComplete();
        }

        /** FIN-58: un mensaje con dos movimientos los registra juntos, en un grupo y en el orden del mensaje. */
        @Test
        void registraVariosMovimientosEnUnSoloGrupoYEnOrden() {
            elModeloDecide(gasto("20000", "Efectivo", "Mercado", "Almuerzo", null),
                    new AssistantDecision.CrearMovimiento("INCOME", "50000", "Ahorros", null, "Salario", "Bono", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE))
                    .assertNext(r -> {
                        assertThat(r.intent()).isEqualTo(AssistantIntent.CREATE_TRANSACTION);
                        assertThat(r.group().id()).isEqualTo(GRUPO_ID);
                        assertThat(r.group().transactions()).extracting(CreatedMovement::description)
                                .containsExactly("Almuerzo", "Bono");
                        assertThat(r.message()).isEqualTo("Registre 2 movimientos: un gasto de 20.000 COP en Efectivo "
                                + "(Mercado); un ingreso de 50.000 COP en Ahorros (Salario). Confirmalos o descartalos.");
                    })
                    .verifyComplete();

            verify(pendientes).register(eq(USER_ID), eq(WEB_CHAT), nuevos.capture());
            assertThat(nuevos.getValue()).extracting(NewMovement::type, NewMovement::accountId)
                    .containsExactly(tuple(TransactionType.EXPENSE, EFECTIVO_ID), tuple(TransactionType.INCOME, AHORROS_ID));
        }

        @Test
        void siUnoNoSeResuelveNoRegistraNingunoYDiceCual() {
            elModeloDecide(gasto("20000", "Efectivo", "Mercado", "Almuerzo", null),
                    gasto("15000", "Bancolombia", "Mercado", "Taxi", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE))
                    .assertNext(r -> esAclaracion(r, "Movimiento 2:", "Bancolombia"))
                    .verifyComplete();
            verifyNoInteractions(pendientes);
        }

        @Test
        void conUnSoloMovimientoLaAclaracionNoLoNumera() {
            elModeloDecide(gasto("20000", "Bancolombia", "Mercado", "Almuerzo", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE))
                    .assertNext(r -> assertThat(r.message()).doesNotContain("Movimiento 1"))
                    .verifyComplete();
        }

        @Test
        void registrarNoPoneAlDiaLasSeries() {
            elModeloDecide(gasto("20000", "Efectivo", "Mercado", "Almuerzo", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE)).expectNextCount(1).verifyComplete();

            verifyNoInteractions(series);
        }

        @Test
        void losProductosQueSumanMenosQueElTotalLlevanOtrosConLaCuentaLaFechaYLaCategoriaDelRecibo() {
            elModeloDecide(producto("28000", "1", "38500", "Reintegros"),
                    new AssistantDecision.CrearMovimiento("EXPENSE", "6000", "Ahorros", null, "Mercado", "Limonada",
                            "2026-10-06", "1", "38500", "Reintegros"));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> {
                        assertThat(r.group().transactions()).extracting(CreatedMovement::description)
                                .containsExactly("Producto 28000", "Limonada", "Otros");
                        assertThat(r.message()).startsWith("Registre 3 movimientos:");
                    })
                    .verifyComplete();

            assertThat(registrados()).hasSize(3).last().isEqualTo(new NewMovement(TransactionType.EXPENSE,
                    EFECTIVO_ID, null, REINTEGROS_ID, new BigDecimal("4500"), "COP", "Otros",
                    "2026-10-05T12:00-05:00", null));
        }

        @Test
        void elOtrosDelReciboTomaLoQueDijoElUsuarioDelPrimerProducto() {
            elModeloDecide(new AssistantDecision.CrearMovimiento("EXPENSE", "28000", "Efectivo", null, "Mercado",
                    "Producto 28000", "2026-10-05", "1", "38500", "Reintegros", "efectivo", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).expectNextCount(1).verifyComplete();

            assertThat(registrados()).extracting(NewMovement::description, NewMovement::accountId)
                    .containsExactly(tuple("Producto 28000", EFECTIVO_ID), tuple("Otros", EFECTIVO_ID));
        }

        @ParameterizedTest
        @ValueSource(strings = {"34000", "30000"})
        void losProductosQueSumanElTotalOMasNoLlevanOtros(String total) {
            elModeloDecide(producto("28000", "1", total, "Mercado"), producto("6000", "1", total, "Mercado"));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).expectNextCount(1).verifyComplete();

            assertThat(registrados()).extracting(NewMovement::amount)
                    .containsExactly(new BigDecimal("28000"), new BigDecimal("6000"));
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"0", "-5", "abc", "1.00001"})
        void sinTotalOConUnTotalInvalidoNoLlevanOtros(String total) {
            elModeloDecide(producto("28000", "1", total, "Mercado"), producto("6000", "1", total, "Mercado"));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.CREATE_TRANSACTION))
                    .verifyComplete();

            assertThat(registrados()).hasSize(2);
        }

        @Test
        void unMontoInvalidoDelReciboNoLlevaOtrosYPideAclararEseMonto() {
            elModeloDecide(producto("28000", "1", "38500", "Mercado"), producto("veinte", "1", "38500", "Mercado"));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> esAclaracion(r, "Movimiento 2:", "monto"))
                    .verifyComplete();
            verifyNoInteractions(pendientes);
        }

        /** Un recibo puede venir partido por otro movimiento: su «Otros» va despues del ultimo de sus productos. */
        @Test
        void cadaReciboLlevaSuOtrosDespuesDeSuUltimoProducto() {
            elModeloDecide(producto("10000", "1", "16000", "Mercado"),
                    gasto("15000", "Efectivo", "Mercado", "Taxi", null),
                    producto("5000", "1", "16000", "Mercado"),
                    producto("3000", " 2 ", "5500", "Mercado"),
                    producto("2000", "2", "5500", "Mercado"));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).expectNextCount(1).verifyComplete();

            assertThat(registrados()).extracting(NewMovement::description, NewMovement::amount).containsExactly(
                    tuple("Producto 10000", new BigDecimal("10000")), tuple("Taxi", new BigDecimal("15000")),
                    tuple("Producto 5000", new BigDecimal("5000")), tuple("Otros", new BigDecimal("1000")),
                    tuple("Producto 3000", new BigDecimal("3000")), tuple("Producto 2000", new BigDecimal("2000")),
                    tuple("Otros", new BigDecimal("500")));
        }

        @Test
        void elTotalYLaCategoriaDelReciboSonLosPrimerosQueLlegan() {
            elModeloDecide(producto("5000", "1", "abc", null), producto("3000", "1", "10000", "Reintegros"),
                    producto("1000", "1", "20000", "Mercado"));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).expectNextCount(1).verifyComplete();

            assertThat(registrados()).last().extracting(NewMovement::amount, NewMovement::categoryId)
                    .containsExactly(new BigDecimal("1000"), REINTEGROS_ID);
        }

        @Test
        void sinCategoriaDelReciboElOtrosLlevaLaDeLaPrimeraLlamada() {
            elModeloDecide(
                    new AssistantDecision.CrearMovimiento("EXPENSE", "5000", "Efectivo", null, "Reintegros", "Pila",
                            null, "1", "10000", null),
                    producto("4000", "1", "10000", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).expectNextCount(1).verifyComplete();

            assertThat(registrados()).last().extracting(NewMovement::description, NewMovement::categoryId)
                    .containsExactly("Otros", REINTEGROS_ID);
        }

        /** FIN-145: el producto sin categoria toma la del recibo antes que la de respaldo. */
        @Test
        void unProductoSinCategoriaTomaLaDelRecibo() {
            elModeloDecide(new AssistantDecision.CrearMovimiento("EXPENSE", "5000", "Efectivo", null, null, "Pila",
                    null, "1", null, "Reintegros"));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).expectNextCount(1).verifyComplete();

            assertThat(registrados().getFirst().categoryId()).isEqualTo(REINTEGROS_ID);
        }

        @Test
        void unProductoSinCategoriaNiLaDelReciboQuedaEnOtrosGastos() {
            elModeloDecide(new AssistantDecision.CrearMovimiento("EXPENSE", "5000", "Efectivo", null, null, "Pila",
                    null, "1", null, null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).expectNextCount(1).verifyComplete();

            assertThat(registrados().getFirst().categoryId()).isEqualTo(OTROS_GASTOS_ID);
        }

        @Test
        void sinNingunaCategoriaElOtrosQuedaEnOtrosGastos() {
            elModeloDecide(
                    new AssistantDecision.CrearMovimiento("EXPENSE", "4000", "Efectivo", null, null, "Pila", null, "1",
                            "10000", null),
                    new AssistantDecision.CrearMovimiento("EXPENSE", "5000", "Efectivo", null, null, "Cable", null, "1",
                            "10000", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).expectNextCount(1).verifyComplete();

            assertThat(registrados()).extracting(NewMovement::description, NewMovement::amount, NewMovement::categoryId)
                    .containsExactly(tuple("Pila", new BigDecimal("4000"), OTROS_GASTOS_ID),
                            tuple("Cable", new BigDecimal("5000"), OTROS_GASTOS_ID),
                            tuple("Otros", new BigDecimal("1000"), OTROS_GASTOS_ID));
        }

        @Test
        void unaCategoriaDelReciboQueNoExistePideAclaracionConLaPosicionDelOtros() {
            elModeloDecide(producto("4000", "1", "10000", "Joyeria"), producto("5000", "1", "10000", "Joyeria"));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> {
                        esAclaracion(r, "Joyeria", "Mercado");
                        assertThat(r.message()).startsWith("Movimiento 3:");
                    })
                    .verifyComplete();
            verifyNoInteractions(pendientes);
        }

        @Test
        void masDe25MovimientosEnUnTurnoPideAclaracionSinRegistrarNiRecordar() {
            var llamadas = IntStream.range(0, 26)
                    .mapToObj(i -> gasto("1000", "Efectivo", "Mercado", "Item " + i, null))
                    .toList();
            elModeloDecide(new AssistantDecision.CrearMovimientos(llamadas));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> esAclaracion(r, "25"))
                    .verifyComplete();
            verifyNoInteractions(pendientes);
            verify(conversaciones, never()).save(any(), any(), any());
            verify(conversaciones).delete(USER_ID, WEB_CHAT);
        }

        @Test
        void masDe25MovimientosConOtrosDelReciboPideAclaracionSinRegistrarNiRecordar() {
            var llamadas = IntStream.range(0, 25)
                    .mapToObj(i -> producto("1000", "1", "30000", "Mercado"))
                    .toList();
            elModeloDecide(new AssistantDecision.CrearMovimientos(llamadas));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> esAclaracion(r, "25"))
                    .verifyComplete();
            verifyNoInteractions(pendientes);
            verify(conversaciones, never()).save(any(), any(), any());
            verify(conversaciones).delete(USER_ID, WEB_CHAT);
        }

        @Test
        void exactamente25MovimientosEnUnTurnoSeRegistran() {
            var llamadas = IntStream.range(0, 25)
                    .mapToObj(i -> gasto("1000", "Efectivo", "Mercado", "Item " + i, null))
                    .toList();
            elModeloDecide(new AssistantDecision.CrearMovimientos(llamadas));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> {
                        assertThat(r.intent()).isEqualTo(AssistantIntent.CREATE_TRANSACTION);
                        assertThat(r.group().transactions()).hasSize(25);
                    })
                    .verifyComplete();
            verify(pendientes).register(eq(USER_ID), eq(WEB_CHAT), nuevos.capture());
            assertThat(nuevos.getValue()).hasSize(25);
        }
    }

    /** FIN-267: las cuotas de un gasto de tarjeta, el numero de cada movimiento y los motivos que no se repiten. */
    @Nested
    class Cuotas {

        private final ArgumentCaptor<AssistantConversation> guardada = ArgumentCaptor.forClass(AssistantConversation.class);

        @BeforeEach
        void conTarjeta() {
            when(nombres.findActiveAccounts(USER_ID)).thenReturn(Flux.fromIterable(AsistenteMother.cuentasConTarjeta()));
        }

        private AssistantDecision.CrearMovimiento enVisa(String monto, String cuotas) {
            return new AssistantDecision.CrearMovimiento("EXPENSE", monto, "Visa", null, "Mercado", "Zapatos", null,
                    null, null, null, "Visa", null, cuotas);
        }

        @Test
        void lasCuotasDelGastoLlegananAlRegistroYVuelvenEnLaRespuesta() {
            elModeloDecide(enVisa("30000", "3"));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> {
                        assertThat(r.intent()).isEqualTo(AssistantIntent.CREATE_TRANSACTION);
                        assertThat(r.group().transactions()).extracting(CreatedMovement::plannedInstallmentCount)
                                .containsExactly(3);
                    })
                    .verifyComplete();

            assertThat(registrados()).extracting(NewMovement::plannedInstallmentCount).containsExactly(3);
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"", "  ", "1", " 1 "})
        void unaCuotaOSinCuotasEsUnGastoNormal(String cuotas) {
            elModeloDecide(enVisa("30000", cuotas));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> {
                        assertThat(r.group().transactions()).extracting(CreatedMovement::plannedInstallmentCount)
                                .containsOnlyNulls();
                        assertThat(r.message()).doesNotContain("cuotas");
                    })
                    .verifyComplete();

            assertThat(registrados()).extracting(NewMovement::plannedInstallmentCount).containsOnlyNulls();
        }

        @ParameterizedTest
        @ValueSource(strings = {"0", "-2", "49", "3.5", "tres"})
        void cuotasFueraDeRangoOQueNoSonEnterasPidenAclaracionSinRegistrar(String cuotas) {
            elModeloDecide(enVisa("30000", cuotas));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> esAclaracion(r, "Las cuotas tienen que ser un número entero de 1 a 48."))
                    .verifyComplete();

            verifyNoInteractions(pendientes);
        }

        @Test
        void conVariosMovimientosLaAclaracionDiceCualEs() {
            elModeloDecide(gasto("20000", "Efectivo", "Mercado", "Almuerzo", null), enVisa("30000", "49"));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> esAclaracion(r,
                            "Movimiento 2: Las cuotas tienen que ser un número entero de 1 a 48."))
                    .verifyComplete();
        }

        @Test
        void losMovimientosSalenNumeradosDesdeUnoEnElOrdenDelRegistro() {
            elModeloDecide(gasto("20000", "Efectivo", "Mercado", "Almuerzo", null), enVisa("30000", "3"),
                    gasto("15000", "Ahorros", "Mercado", "Taxi", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> assertThat(r.group().transactions()).extracting(CreatedMovement::number)
                            .containsExactly(1, 2, 3))
                    .verifyComplete();
        }

        @Test
        void elOtrosDelReciboCuentaEnLaNumeracionYQuedaSinCuotas() {
            elModeloDecide(
                    new AssistantDecision.CrearMovimiento("EXPENSE", "28000", "Visa", null, "Mercado", "Leche",
                            "2026-10-05", "1", "38500", "Reintegros", "Visa", null, "3"),
                    new AssistantDecision.CrearMovimiento("EXPENSE", "6000", "Visa", null, "Mercado", "Pan",
                            "2026-10-05", "1", "38500", "Reintegros", "Visa", null, "3"),
                    gasto("9000", "Efectivo", "Mercado", "Taxi", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> {
                        assertThat(r.group().transactions())
                                .extracting(CreatedMovement::number, CreatedMovement::description,
                                        CreatedMovement::plannedInstallmentCount)
                                .containsExactly(tuple(1, "Leche", 3), tuple(2, "Pan", 3), tuple(3, "Otros", null),
                                        tuple(4, "Taxi", null));
                        assertThat(r.message().split("a 3 cuotas", -1)).hasSize(3);
                    })
                    .verifyComplete();

            assertThat(registrados()).extracting(NewMovement::plannedInstallmentCount)
                    .containsExactly(3, 3, null, null);
        }

        @Test
        void elMensajeDiceLasCuotasSoloJuntoAlGastoQueLasTiene() {
            elModeloDecide(enVisa("30000", "3"), gasto("15000", "Efectivo", "Mercado", "Almuerzo", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> assertThat(r.message()).isEqualTo("Registre 2 movimientos: un gasto de 30.000 COP "
                            + "en Visa (Mercado) a 3 cuotas; un gasto de 15.000 COP en Efectivo (Mercado). "
                            + "Confirmalos o descartalos."))
                    .verifyComplete();
        }

        @Test
        void unGastoConCuotasEnInglesDiceInstallments() {
            elUsuarioTiene("en", DateFormat.DMY, NumberFormat.COMMA_DOT);
            elModeloDecide(enVisa("30000", "3"));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> assertThat(r.message()).contains("an expense of 30,000 COP in Visa (Mercado), "
                            + "paid in 3 installments"))
                    .verifyComplete();
        }

        /** El alta rechaza cada gasto por su cuenta: tres con la misma tarjeta repiten el motivo y sale una vez. */
        @Test
        void unMotivoRepetidoDelAltaSaleUnaSolaVez() {
            when(pendientes.register(eq(USER_ID), any(), any()))
                    .thenReturn(Mono.error(new DomainException(ErrorCategory.INVALID_INPUT, List.of(
                            DomainError.of(ErrorCodes.VALIDATION_ERROR.getCode(), "error.cuotas.tarjeta-sin-dias",
                                    "[0].plannedInstallmentCount"),
                            DomainError.of(ErrorCodes.VALIDATION_ERROR.getCode(), "error.cuotas.tarjeta-sin-dias",
                                    "[1].plannedInstallmentCount")))));
            elModeloDecide(enVisa("30000", "3"), enVisa("45000", "3"));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> assertThat(r.message()).isEqualTo("No pude completar lo que pediste: La tarjeta "
                            + "necesita dia de corte y dia de pago para calcular las cuotas."))
                    .verifyComplete();
        }

        @Test
        void laAclaracionDelAltaGuardaLasCuotasEnLaConversacion() {
            when(pendientes.register(eq(USER_ID), any(), any()))
                    .thenReturn(Mono.error(new DomainException(ErrorCategory.INVALID_INPUT, List.of(DomainError.of(
                            ErrorCodes.VALIDATION_ERROR.getCode(), "error.cuotas.solo-tarjeta",
                            "[0].plannedInstallmentCount")))));
            AssistantDecision.CrearMovimiento rechazado = new AssistantDecision.CrearMovimiento("EXPENSE", "30000",
                    "Efectivo", null, "Mercado", "Zapatos", null, null, null, null, "Efectivo", null, "3");
            elModeloDecide(rechazado);

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).expectNextCount(1).verifyComplete();

            verify(conversaciones).save(eq(USER_ID), eq(WEB_CHAT), guardada.capture());
            assertThat(guardada.getValue().movimientos()).containsExactly(rechazado);
            assertThat(guardada.getValue().movimientos().getFirst().cuotas()).isEqualTo("3");
        }

        @Test
        void elModeloRecibeEnTarjetasSoloLasCuentasQueSonTarjeta() {
            elModeloDecide(new AssistantDecision.SinFuncion());

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).expectNextCount(1).verifyComplete();

            verify(modelo).interpretar(eq(MENSAJE), contexto.capture());
            assertThat(contexto.getValue().cuentas()).containsExactly("Efectivo", "Ahorros", "Ahorros USD", "Visa");
            assertThat(contexto.getValue().tarjetas()).containsExactly("Visa");
        }
    }

    @Nested
    class ConsultarMovimientos {

        private final AssistantReport.Item gasto = unMovimiento(TransactionType.EXPENSE, "10", "40000");
        private final AssistantReport.Item ingreso = unMovimiento(TransactionType.INCOME, "100", "400000");
        private final AssistantReport.Item transferencia = unMovimiento(TransactionType.TRANSFER, "5", "20000");

        @BeforeEach
        void reporte() {
            when(reportes.findBaseCurrency(USER_ID)).thenReturn(Mono.just("COP"));
            when(reportes.findMovements(eq(USER_ID), any(), eq(AHORA), anyInt()))
                    .thenReturn(Flux.just(ingreso, gasto, transferencia));
        }

        @Test
        void devuelveLosMovimientosYLosTotalesEnLaMonedaDelUsuario() {
            elModeloDecide(new AssistantDecision.ConsultarMovimientos("2026-10-01", "2026-10-08", null, null, null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE))
                    .assertNext(r -> {
                        assertThat(r.intent()).isEqualTo(AssistantIntent.LIST_TRANSACTIONS);
                        assertThat(r.report()).isEqualTo(new AssistantReport(LocalDate.of(2026, 10, 1),
                                LocalDate.of(2026, 10, 8), "COP", new BigDecimal("400000"), new BigDecimal("40000"),
                                new BigDecimal("360000"), List.of(ingreso, gasto, transferencia)));
                        assertThat(r.message()).contains("3 movimientos", "neto");
                        assertThat(r.group()).isNull();
                        assertThat(r.balance()).isNull();
                    })
                    .verifyComplete();
        }

        @Test
        void filtraPorElRangoYElTipoPedidosALaHoraDeLaPeticion() {
            elModeloDecide(new AssistantDecision.ConsultarMovimientos("2026-10-01", "2026-10-08", "expense", null, null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE)).expectNextCount(1).verifyComplete();

            verify(reportes).findMovements(USER_ID, new ReportFilter(LocalDate.of(2026, 10, 1),
                    LocalDate.of(2026, 10, 8), Set.of(), Set.of(), Set.of(TransactionType.EXPENSE)), AHORA, 501);
        }

        @Test
        void sinRangoUsaElMesEnCurso() {
            elModeloDecide(new AssistantDecision.ConsultarMovimientos(null, null, null, null, null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE)).expectNextCount(1).verifyComplete();

            verify(reportes).findMovements(USER_ID, new ReportFilter(LocalDate.of(2026, 10, 1),
                    LocalDate.of(2026, 10, 31), Set.of(), Set.of(), Set.of()), AHORA, 501);
        }

        @Test
        void resuelveLaCategoriaYLaCuentaPorNombre() {
            elModeloDecide(new AssistantDecision.ConsultarMovimientos(null, null, null, "mercado", "efectivo"));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE)).expectNextCount(1).verifyComplete();

            verify(reportes).findMovements(USER_ID, new ReportFilter(LocalDate.of(2026, 10, 1),
                    LocalDate.of(2026, 10, 31), Set.of(MERCADO_ID), Set.of(EFECTIVO_ID), Set.of()), AHORA, 501);
        }

        @Test
        void poneAlDiaLasSeriesAntesDeLeer() {
            elModeloDecide(new AssistantDecision.ConsultarMovimientos(null, null, null, null, null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE)).expectNextCount(1).verifyComplete();

            InOrder orden = inOrder(series, reportes);
            orden.verify(series).catchUp(USER_ID);
            orden.verify(reportes).findMovements(eq(USER_ID), any(), eq(AHORA), eq(501));
        }

        /** Ignorar el filtro daria totales que el usuario leeria como suyos. */
        @Test
        void unaCategoriaQueNoExistePideAclaracionSinTocarNada() {
            elModeloDecide(new AssistantDecision.ConsultarMovimientos(null, null, null, "Viajes", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE))
                    .assertNext(r -> esAclaracion(r, "Viajes"))
                    .verifyComplete();
            verifyNoInteractions(series, reportes);
        }

        @Test
        void soloUnExtremoDelRangoPideAclaracion() {
            elModeloDecide(new AssistantDecision.ConsultarMovimientos("2026-10-01", null, null, null, null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE))
                    .assertNext(r -> esAclaracion(r, "fechas"))
                    .verifyComplete();
            verifyNoInteractions(series, reportes);
        }

        @Test
        void unRangoInvertidoPideAclaracionSinTocarNada() {
            elModeloDecide(new AssistantDecision.ConsultarMovimientos("2026-10-08", "2026-10-01", null, null, null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE))
                    .assertNext(r -> esAclaracion(r, "08/10/2026", "posterior", "01/10/2026"))
                    .verifyComplete();
            verifyNoInteractions(series, reportes);
        }

        @Test
        void unRangoMayorAUnAnoPideAclaracionSinTocarSeriesNiReportes() {
            elModeloDecide(new AssistantDecision.ConsultarMovimientos("2025-01-01", "2026-01-02", null, null, null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> esAclaracion(r, "un año"))
                    .verifyComplete();
            verifyNoInteractions(series, reportes);
        }

        @Test
        void unRangoDeExactamenteUnAnoConsultaNormalmente() {
            elModeloDecide(new AssistantDecision.ConsultarMovimientos("2025-01-01", "2026-01-01", null, null, null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.LIST_TRANSACTIONS))
                    .verifyComplete();
            verify(reportes).findMovements(USER_ID, new ReportFilter(LocalDate.of(2025, 1, 1),
                    LocalDate.of(2026, 1, 1), Set.of(), Set.of(), Set.of()), AHORA, 501);
        }

        @Test
        void masDe500MovimientosTruncaA500YAvisaEnElMensaje() {
            var filas = new ArrayList<>(Collections.nCopies(500, gasto));
            filas.add(unMovimiento(TransactionType.EXPENSE, "99", "999999"));
            when(reportes.findMovements(eq(USER_ID), any(), eq(AHORA), eq(501)))
                    .thenReturn(Flux.fromIterable(filas));
            elModeloDecide(new AssistantDecision.ConsultarMovimientos("2026-10-01", "2026-10-31", null, null, null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> {
                        assertThat(r.intent()).isEqualTo(AssistantIntent.LIST_TRANSACTIONS);
                        assertThat(r.report().transactions()).hasSize(500);
                        assertThat(r.report().expense()).isEqualByComparingTo("20000000");
                        assertThat(r.message()).contains("500 movimientos", "500 movimientos más recientes");
                    })
                    .verifyComplete();
        }

        @Test
        void hasta500MovimientosNoIncluyeAvisoDeTruncamiento() {
            var filas = Collections.nCopies(500, gasto);
            when(reportes.findMovements(eq(USER_ID), any(), eq(AHORA), eq(501)))
                    .thenReturn(Flux.fromIterable(filas));
            elModeloDecide(new AssistantDecision.ConsultarMovimientos("2026-10-01", "2026-10-31", null, null, null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> {
                        assertThat(r.intent()).isEqualTo(AssistantIntent.LIST_TRANSACTIONS);
                        assertThat(r.report().transactions()).hasSize(500);
                        assertThat(r.message()).contains("500 movimientos").doesNotContain("más recientes");
                    })
                    .verifyComplete();
        }
    }

    @Nested
    class ConsultarSaldo {

        @BeforeEach
        void saldo() {
            when(saldos.findSums(eq(USER_ID), any(), any())).thenReturn(Mono.just(AsistenteMother.sumas()));
            when(saldos.findAccounts(USER_ID)).thenReturn(Flux.just(AsistenteMother.saldoDeEfectivo()));
        }

        @Test
        void sinRangoDevuelveElSaldoDelMes() {
            elModeloDecide(new AssistantDecision.ConsultarSaldo(null, null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE))
                    .assertNext(r -> {
                        assertThat(r.intent()).isEqualTo(AssistantIntent.GET_BALANCE);
                        assertThat(r.balance()).isEqualTo(new AssistantBalance(LocalDate.of(2026, 10, 1),
                                LocalDate.of(2026, 10, 31), "COP", new BigDecimal("3000000"),
                                new BigDecimal("1200000"), new BigDecimal("1800000"), new BigDecimal("1500000"),
                                List.of(AsistenteMother.saldoDeEfectivo())));
                        assertThat(r.message()).contains("neto");
                    })
                    .verifyComplete();
            verify(saldos).findSums(USER_ID, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31));
        }

        @Test
        void conRangoLoPasaTalCual() {
            elModeloDecide(new AssistantDecision.ConsultarSaldo("2026-09-01", "2026-09-30"));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE)).expectNextCount(1).verifyComplete();

            verify(saldos).findSums(USER_ID, LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 30));
        }

        @Test
        void poneAlDiaLasSeriesAntesDeLeer() {
            elModeloDecide(new AssistantDecision.ConsultarSaldo(null, null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE)).expectNextCount(1).verifyComplete();

            InOrder orden = inOrder(series, saldos);
            orden.verify(series).catchUp(USER_ID);
            orden.verify(saldos).findSums(eq(USER_ID), any(), any());
        }

        @Test
        void unaFechaQueNoEsUnDiaPideAclaracion() {
            elModeloDecide(new AssistantDecision.ConsultarSaldo("septiembre", "2026-09-30"));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE))
                    .assertNext(r -> esAclaracion(r, "fecha"))
                    .verifyComplete();
            verifyNoInteractions(series, saldos);
        }

        @Test
        void unRangoInvertidoPideAclaracionSinTocarNada() {
            elModeloDecide(new AssistantDecision.ConsultarSaldo("2026-09-30", "2026-09-01"));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE))
                    .assertNext(r -> esAclaracion(r, "posterior"))
                    .verifyComplete();
            verifyNoInteractions(series, saldos);
        }
    }

    /** FIN-136: la aclaracion de un alta se recuerda por usuario y canal hasta el mensaje siguiente. */
    @Nested
    class Conversacion {

        private final AssistantDecision.CrearMovimiento sinCuenta = gasto("20000", null, "Mercado", "Almuerzo", null);

        private final ArgumentCaptor<AssistantConversation> guardada = ArgumentCaptor.forClass(AssistantConversation.class);

        @BeforeEach
        void consultas() {
            when(reportes.findBaseCurrency(USER_ID)).thenReturn(Mono.just("COP"));
            when(reportes.findMovements(eq(USER_ID), any(), eq(AHORA), anyInt())).thenReturn(Flux.empty());
            when(saldos.findSums(eq(USER_ID), any(), any())).thenReturn(Mono.just(AsistenteMother.sumas()));
            when(saldos.findAccounts(USER_ID)).thenReturn(Flux.just(AsistenteMother.saldoDeEfectivo()));
        }

        private AssistantConversation guardadaHace(Duration hace) {
            return new AssistantConversation(List.of(sinCuenta), "Falta la cuenta.", AHORA.minus(hace));
        }

        private AssistantContext contextoRecibido() {
            verify(modelo).interpretar(eq(MENSAJE), contexto.capture());
            return contexto.getValue();
        }

        @Test
        void dentroDelPlazoLlegaAlModeloEnElContexto() {
            AssistantConversation pendiente = guardadaHace(Duration.ofMinutes(9));
            when(conversaciones.find(USER_ID, WEB_CHAT)).thenReturn(Mono.just(pendiente));
            elModeloDecide(new AssistantDecision.SinFuncion());

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).expectNextCount(1).verifyComplete();

            assertThat(contextoRecibido().pendiente()).isEqualTo(pendiente);
        }

        @Test
        void sinConversacionLlegaNull() {
            elModeloDecide(new AssistantDecision.SinFuncion());

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).expectNextCount(1).verifyComplete();

            assertThat(contextoRecibido().pendiente()).isNull();
        }

        @ParameterizedTest
        @ValueSource(ints = {10, 11, 60})
        void vencidaDesdeJustoElPlazoNoLlega(int minutos) {
            when(conversaciones.find(USER_ID, WEB_CHAT)).thenReturn(Mono.just(guardadaHace(Duration.ofMinutes(minutos))));
            elModeloDecide(new AssistantDecision.SinFuncion());

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).expectNextCount(1).verifyComplete();

            assertThat(contextoRecibido().pendiente()).isNull();
        }

        @Test
        void laAclaracionDeUnAltaGuardaLosMovimientosSinResolverYElMessage() {
            AssistantDecision.CrearMovimiento bien = gasto("5000", "Efectivo", "Mercado", "Cafe", null);
            elModeloDecide(bien, sinCuenta);

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> {
                        esAclaracion(r, "Falta la cuenta");
                        verify(conversaciones).save(eq(USER_ID), eq(WEB_CHAT), guardada.capture());
                        assertThat(guardada.getValue())
                                .isEqualTo(new AssistantConversation(List.of(bien, sinCuenta), r.message(), AHORA));
                    })
                    .verifyComplete();
            verify(conversaciones, never()).delete(any(), any());
        }

        /** FIN-137: el «Otros» se calcula de nuevo al completar la aclaracion, asi que no se guarda. */
        @Test
        void laAclaracionDeUnReciboGuardaLasLlamadasDelModeloSinElOtros() {
            AssistantDecision.CrearMovimiento galletas = new AssistantDecision.CrearMovimiento("EXPENSE", "4000", null,
                    null, "Mercado", "Galletas", null, "1", "10000", "Mercado");
            AssistantDecision.CrearMovimiento jugo = new AssistantDecision.CrearMovimiento("EXPENSE", "5000", null,
                    null, "Mercado", "Jugo", null, "1", "10000", "Mercado");
            elModeloDecide(galletas, jugo);

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> esAclaracion(r, "Falta la cuenta"))
                    .verifyComplete();

            verify(conversaciones).save(eq(USER_ID), eq(WEB_CHAT), guardada.capture());
            assertThat(guardada.getValue().movimientos()).containsExactly(galletas, jugo);
        }

        @Test
        void laAclaracionDeUnRechazoDelAltaTambienGuarda() {
            when(pendientes.register(eq(USER_ID), any(), any()))
                    .thenReturn(Mono.error(new DomainException(ErrorCategory.INVALID_INPUT, List.of(DomainError.of(
                            ErrorCodes.VALIDATION_ERROR.getCode(), "error.cuenta.desactivada", "[0].accountId")))));
            AssistantDecision.CrearMovimiento rechazado = gasto("20000", "Ahorros USD", "Mercado", "Almuerzo", null);
            elModeloDecide(rechazado);

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).expectNextCount(1).verifyComplete();

            verify(conversaciones).save(eq(USER_ID), eq(WEB_CHAT), guardada.capture());
            assertThat(guardada.getValue().movimientos()).containsExactly(rechazado);
            assertThat(guardada.getValue().aclaracion()).contains("La cuenta esta desactivada");
            verify(conversaciones, never()).delete(any(), any());
        }

        @ParameterizedTest
        @ValueSource(strings = {"registro", "reporte", "saldo", "sinFuncion", "aclaracionDeConsulta"})
        void cualquierOtraRespuestaLaBorra(String caso) {
            elModeloDecide(switch (caso) {
                case "registro" -> new AssistantDecision.CrearMovimientos(
                        List.of(gasto("20000", "Efectivo", "Mercado", "Almuerzo", null)));
                case "reporte" -> new AssistantDecision.ConsultarMovimientos(null, null, null, null, null);
                case "saldo" -> new AssistantDecision.ConsultarSaldo(null, null);
                case "sinFuncion" -> new AssistantDecision.SinFuncion();
                default -> new AssistantDecision.ConsultarMovimientos(null, null, null, "No existe", null);
            });

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).expectNextCount(1).verifyComplete();

            verify(conversaciones).delete(USER_ID, WEB_CHAT);
            verify(conversaciones, never()).save(any(), any(), any());
        }

        @Test
        void unaFallaDelModeloNoLaToca() {
            when(conversaciones.find(USER_ID, WEB_CHAT)).thenReturn(Mono.just(guardadaHace(Duration.ofMinutes(1))));
            when(modelo.interpretar(any(), any())).thenReturn(Mono.error(new DomainException(ErrorCategory.UPSTREAM_FAILURE,
                    ErrorCodes.EXTERNAL_SERVICE_ERROR, "No disponible", "server")));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).expectError(DomainException.class)
                    .verify();

            verify(conversaciones, never()).save(any(), any(), any());
            verify(conversaciones, never()).delete(any(), any());
        }

        @ParameterizedTest
        @EnumSource(AssistantChannel.class)
        void seBuscaSeGuardaYSeBorraConElUsuarioYElCanalDeLaPeticion(AssistantChannel canal) {
            elModeloDecide(sinCuenta);
            StepVerifier.create(useCase().atender(USER_ID, canal, MENSAJE)).expectNextCount(1).verifyComplete();
            elModeloDecide(new AssistantDecision.SinFuncion());
            StepVerifier.create(useCase().atender(USER_ID, canal, MENSAJE)).expectNextCount(1).verifyComplete();

            verify(conversaciones, times(2)).find(USER_ID, canal);
            verify(conversaciones).save(eq(USER_ID), eq(canal), any());
            verify(conversaciones).delete(USER_ID, canal);
        }
    }

    /** FIN-269: el ultimo grupo registrado se recuerda por canal, llega al modelo numerado y vence como la aclaracion. */
    @Nested
    class GrupoRecordado {

        private final UUID primero = UUID.fromString("30000000-0000-7000-8000-0000000000a1");
        private final UUID segundo = UUID.fromString("30000000-0000-7000-8000-0000000000a2");
        private final UUID tercero = UUID.fromString("30000000-0000-7000-8000-0000000000a3");

        private final ArgumentCaptor<RememberedGroup> guardado = ArgumentCaptor.forClass(RememberedGroup.class);

        @BeforeEach
        void consultas() {
            when(reportes.findBaseCurrency(USER_ID)).thenReturn(Mono.just("COP"));
            when(reportes.findMovements(eq(USER_ID), any(), eq(AHORA), anyInt())).thenReturn(Flux.empty());
            when(saldos.findSums(eq(USER_ID), any(), any())).thenReturn(Mono.just(AsistenteMother.sumas()));
            when(saldos.findAccounts(USER_ID)).thenReturn(Flux.just(AsistenteMother.saldoDeEfectivo()));
        }

        private GroupPending pendiente(UUID id, String monto, String cuenta, String descripcion, Integer cuotas) {
            return new GroupPending(id, TransactionType.EXPENSE, new BigDecimal(monto), "COP", descripcion,
                    Instant.parse("2026-10-05T17:00:00Z"), cuenta, false, null, "Mercado", cuotas);
        }

        private void hayUnGrupoDeHace(Duration hace, GroupPending... vigentes) {
            when(grupos.find(USER_ID, WEB_CHAT)).thenReturn(Mono.just(
                    new RememberedGroup(GRUPO_ID, List.of(primero, segundo, tercero), AHORA.minus(hace))));
            when(grupos.pendientes(eq(USER_ID), any())).thenReturn(Flux.fromIterable(List.of(vigentes)));
        }

        private List<PendienteDelGrupo> grupoQueRecibioElModelo() {
            verify(modelo).interpretar(eq(MENSAJE), contexto.capture());
            return contexto.getValue().grupo();
        }

        private void atender() {
            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).expectNextCount(1).verifyComplete();
        }

        @Test
        void unAltaGuardaElGrupoConSusIdsEnOrdenYBorraLaConversacion() {
            elModeloDecide(gasto("5000", "Efectivo", "Mercado", "Cafe", null),
                    gasto("7000", "Efectivo", "Mercado", "Pan", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> {
                        verify(grupos).save(eq(USER_ID), eq(WEB_CHAT), guardado.capture());
                        assertThat(guardado.getValue().groupId()).isEqualTo(GRUPO_ID);
                        assertThat(guardado.getValue().transactionIds()).containsExactlyElementsOf(
                                r.group().transactions().stream().map(CreatedMovement::id).toList());
                        assertThat(guardado.getValue().transactionIds()).hasSize(2).startsWith(REGISTRADO_ID);
                        assertThat(guardado.getValue().actualizado()).isEqualTo(AHORA);
                    })
                    .verifyComplete();

            verify(conversaciones).delete(USER_ID, WEB_CHAT);
            verify(grupos, never()).delete(any(), any());
        }

        @Test
        void unAltaQuePideAclaracionBorraElGrupoYGuardaLaConversacion() {
            elModeloDecide(gasto("20000", null, "Mercado", "Almuerzo", null));

            atender();

            verify(grupos).delete(USER_ID, WEB_CHAT);
            verify(grupos, never()).save(any(), any(), any());
            verify(conversaciones).save(eq(USER_ID), eq(WEB_CHAT), any());
            verify(conversaciones, never()).delete(any(), any());
        }

        @ParameterizedTest
        @ValueSource(strings = {"saldo", "movimientos", "sinFuncion"})
        void unaConsultaOUnaRespuestaSinFuncionNoTocaElGrupo(String caso) {
            elModeloDecide(switch (caso) {
                case "saldo" -> new AssistantDecision.ConsultarSaldo(null, null);
                case "movimientos" -> new AssistantDecision.ConsultarMovimientos(null, null, null, null, null);
                default -> new AssistantDecision.SinFuncion();
            });

            atender();

            verify(grupos, never()).save(any(), any(), any());
            verify(grupos, never()).delete(any(), any());
        }

        @Test
        void unaFallaDelModeloNoTocaElGrupo() {
            hayUnGrupoDeHace(Duration.ofMinutes(1), pendiente(primero, "5000", "Efectivo", "Cafe", null));
            when(modelo.interpretar(any(), any())).thenReturn(Mono.error(new DomainException(
                    ErrorCategory.UPSTREAM_FAILURE, ErrorCodes.EXTERNAL_SERVICE_ERROR, "No disponible", "server")));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).expectError(DomainException.class)
                    .verify();

            verify(grupos, never()).save(any(), any(), any());
            verify(grupos, never()).delete(any(), any());
        }

        @Test
        void dentroDelPlazoElModeloRecibeLosPendientesNumeradosPorSuPosicion() {
            hayUnGrupoDeHace(Duration.ofMinutes(9),
                    pendiente(segundo, "7000", "Ahorros", "Pan", 3),
                    pendiente(primero, "5000", "Efectivo", "Cafe", null));
            elModeloDecide(new AssistantDecision.SinFuncion());

            atender();

            assertThat(grupoQueRecibioElModelo()).containsExactly(
                    new PendienteDelGrupo(1, "EXPENSE", "5000", "COP", "Efectivo", null, "Mercado", "Cafe",
                            LocalDate.of(2026, 10, 5), null),
                    new PendienteDelGrupo(2, "EXPENSE", "7000", "COP", "Ahorros", null, "Mercado", "Pan",
                            LocalDate.of(2026, 10, 5), 3));
            verify(grupos).pendientes(USER_ID, List.of(primero, segundo, tercero));
        }

        @Test
        void conUnIdQueYaNoVuelveLosDemasConservanSuNumero() {
            hayUnGrupoDeHace(Duration.ofMinutes(1),
                    pendiente(primero, "5000", "Efectivo", "Cafe", null),
                    pendiente(tercero, "9000", "Efectivo", "Jugo", null));
            elModeloDecide(new AssistantDecision.SinFuncion());

            atender();

            assertThat(grupoQueRecibioElModelo()).extracting(PendienteDelGrupo::numero, PendienteDelGrupo::descripcion)
                    .containsExactly(tuple(1, "Cafe"), tuple(3, "Jugo"));
        }

        @Test
        void elDiaSeCuentaEnLaZonaDelReloj() {
            when(grupos.find(USER_ID, WEB_CHAT)).thenReturn(Mono.just(
                    new RememberedGroup(GRUPO_ID, List.of(primero), AHORA)));
            when(grupos.pendientes(eq(USER_ID), any())).thenReturn(Flux.just(new GroupPending(primero,
                    TransactionType.EXPENSE, new BigDecimal("5000.50"), "COP", "Cafe",
                    Instant.parse("2026-10-06T03:00:00Z"), "Efectivo", false, null, "Mercado", null)));
            elModeloDecide(new AssistantDecision.SinFuncion());

            atender();

            assertThat(grupoQueRecibioElModelo()).singleElement().satisfies(p -> {
                assertThat(p.fecha()).isEqualTo(LocalDate.of(2026, 10, 5));
                assertThat(p.monto()).isEqualTo("5000.50");
            });
        }

        @ParameterizedTest
        @ValueSource(ints = {10, 11, 60})
        void vencidoDesdeJustoElPlazoElContextoVaSinGrupo(int minutos) {
            hayUnGrupoDeHace(Duration.ofMinutes(minutos), pendiente(primero, "5000", "Efectivo", "Cafe", null));
            elModeloDecide(new AssistantDecision.SinFuncion());

            atender();

            assertThat(grupoQueRecibioElModelo()).isEmpty();
            verify(grupos, never()).delete(any(), any());
        }

        @ParameterizedTest
        @ValueSource(strings = {"foto", "audio", "foto y audio"})
        void unMensajeConImagenesOAudioNoRecibeElGrupoYElGrupoNoSeToca(String archivos) {
            hayUnGrupoDeHace(Duration.ofMinutes(1), pendiente(primero, "5000", "Efectivo", "Cafe", null));
            AssistantFile foto = new AssistantFile(AssistantFileType.JPEG, new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x01});
            AssistantFile audio = new AssistantFile(AssistantFileType.OGG, new byte[] {'O', 'g', 'g', 'S', 0x01});
            AssistantMessage conArchivos = new AssistantMessage(null, switch (archivos) {
                case "foto" -> List.of(foto);
                case "audio" -> List.of(audio);
                default -> List.of(foto, audio);
            });
            when(modelo.interpretar(eq(conArchivos), any()))
                    .thenReturn(Mono.just(new AssistantDecision.ConsultarSaldo(null, null)));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, conArchivos)).expectNextCount(1).verifyComplete();

            verify(modelo).interpretar(eq(conArchivos), contexto.capture());
            assertThat(contexto.getValue().grupo()).isEmpty();
            verify(grupos, never()).save(any(), any(), any());
            verify(grupos, never()).delete(any(), any());
        }

        @Test
        void unMensajeSoloDeTextoConElMismoGrupoSiLoRecibe() {
            hayUnGrupoDeHace(Duration.ofMinutes(1), pendiente(primero, "5000", "Efectivo", "Cafe", null));
            elModeloDecide(new AssistantDecision.SinFuncion());

            atender();

            assertThat(grupoQueRecibioElModelo()).hasSize(1);
        }

        @Test
        void sinPendientesElContextoVaSinGrupo() {
            hayUnGrupoDeHace(Duration.ofMinutes(1));
            elModeloDecide(new AssistantDecision.SinFuncion());

            atender();

            assertThat(grupoQueRecibioElModelo()).isEmpty();
            verify(grupos, never()).delete(any(), any());
        }

        @Test
        void sinGrupoElContextoVaSinGrupo() {
            elModeloDecide(new AssistantDecision.SinFuncion());

            atender();

            assertThat(grupoQueRecibioElModelo()).isEmpty();
        }

        @ParameterizedTest
        @EnumSource(AssistantChannel.class)
        void seBuscaYSeGuardaConElUsuarioYElCanalDeLaPeticion(AssistantChannel canal) {
            elModeloDecide(gasto("5000", "Efectivo", "Mercado", "Cafe", null));

            StepVerifier.create(useCase().atender(USER_ID, canal, MENSAJE)).expectNextCount(1).verifyComplete();

            verify(grupos).find(USER_ID, canal);
            verify(grupos).save(eq(USER_ID), eq(canal), any());
        }
    }

    /**
     * FIN-269: corregir por numero los pendientes del ultimo grupo. Se resuelve todo antes de escribir, el core aplica las
     * reglas del PATCH y la respuesta sale de volver a leer lo que sigue pendiente.
     */
    @Nested
    class Correccion {

        private final UUID primero = UUID.fromString("30000000-0000-7000-8000-0000000000a1");
        private final UUID segundo = UUID.fromString("30000000-0000-7000-8000-0000000000a2");
        private final UUID tercero = UUID.fromString("30000000-0000-7000-8000-0000000000a3");

        @SuppressWarnings({"unchecked", "rawtypes"})
        private final ArgumentCaptor<GroupChanges> corregidas = ArgumentCaptor.forClass(GroupChanges.class);
        private final ArgumentCaptor<RememberedGroup> guardado = ArgumentCaptor.forClass(RememberedGroup.class);

        @BeforeEach
        void conTarjetas() {
            when(nombres.findActiveAccounts(USER_ID)).thenReturn(Flux.fromIterable(AsistenteMother.cuentasConTarjeta()));
            when(correcciones.apply(eq(USER_ID), any())).thenReturn(Mono.just(new GroupOutcome(List.of())));
        }

        private GroupPending enEfectivo() {
            return new GroupPending(primero, TransactionType.EXPENSE, new BigDecimal("5000"), "COP", "Cafe",
                    Instant.parse("2026-10-04T17:00:00Z"), "Efectivo", false, null, "Otros gastos", null);
        }

        private GroupPending enVisa(UUID id, String monto, String descripcion) {
            return enVisa(id, monto, descripcion, null);
        }

        private GroupPending enVisa(UUID id, String monto, String descripcion, Integer cuotas) {
            return new GroupPending(id, TransactionType.EXPENSE, new BigDecimal(monto), "COP", descripcion,
                    Instant.parse("2026-10-04T17:00:00Z"), "Visa", true, null, "Otros gastos", cuotas);
        }

        private List<GroupPending> trio() {
            return List.of(enEfectivo(), enVisa(segundo, "7000", "Pan"), enVisa(tercero, "9000", "Jugo"));
        }

        /** Lo que sigue pendiente antes de corregir y lo que vuelve a leerse despues. */
        private void hayGrupoDeHace(Duration hace, List<GroupPending> antes, List<GroupPending> despues) {
            when(grupos.find(USER_ID, WEB_CHAT)).thenReturn(Mono.just(
                    new RememberedGroup(GRUPO_ID, List.of(primero, segundo, tercero), AHORA.minus(hace))));
            when(grupos.pendientes(eq(USER_ID), any()))
                    .thenReturn(Flux.fromIterable(antes), Flux.fromIterable(despues));
        }

        private void hayGrupo(List<GroupPending> pendientes) {
            hayGrupoDeHace(Duration.ofMinutes(1), pendientes, pendientes);
        }

        private AssistantDecision.CorregirMovimiento de(String numero, String campo, String valor) {
            return switch (campo) {
                case "categoria" -> new AssistantDecision.CorregirMovimiento(numero, null, null, valor, null, null,
                        null, null);
                case "monto" -> new AssistantDecision.CorregirMovimiento(numero, null, null, null, valor, null, null,
                        null);
                case "descripcion" -> new AssistantDecision.CorregirMovimiento(numero, null, null, null, null, valor,
                        null, null);
                case "fecha" -> new AssistantDecision.CorregirMovimiento(numero, null, null, null, null, null, valor,
                        null);
                case "cuotas" -> new AssistantDecision.CorregirMovimiento(numero, null, null, null, null, null, null,
                        valor);
                default -> throw new IllegalArgumentException(campo);
            };
        }

        private void elModeloCorrige(AssistantDecision.CorregirMovimiento... llamadas) {
            elModeloDecide(new AssistantDecision.ActuarSobreElGrupo(List.of(llamadas), List.of(), List.of()));
        }

        private void respuesta(Consumer<AssistantReply> comprobacion) {
            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).assertNext(comprobacion).verifyComplete();
        }

        private List<PendingCorrection> seCorrigio() {
            verify(correcciones).apply(eq(USER_ID), corregidas.capture());
            return corregidas.getValue().correcciones();
        }

        private void aclaraSinEscribir(String... contiene) {
            respuesta(r -> esAclaracion(r, contiene));
            verify(correcciones, never()).apply(any(), any());
        }

        private DomainException rechazo(ErrorCategory categoria, String clave) {
            return new DomainException(categoria, List.of(DomainError.of(ErrorCodes.VALIDATION_ERROR.getCode(), clave,
                    "plannedInstallmentCount")));
        }

        @Test
        void laCategoriaDeUnNumeroLlegaAlPuertoSinMasCamposYLaRespuestaTraeElGrupo() {
            hayGrupo(trio());
            elModeloCorrige(de("1", "categoria", "mercado"));

            respuesta(r -> {
                assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS);
                assertThat(r.message()).isEqualTo("Corregí el movimiento 1.");
                assertThat(r.group().id()).isEqualTo(GRUPO_ID);
                assertThat(r.group().transactions()).extracting(CreatedMovement::number).containsExactly(1, 2, 3);
                assertThat(r.report()).isNull();
                assertThat(r.balance()).isNull();
            });

            assertThat(seCorrigio()).containsExactly(
                    new PendingCorrection(primero, null, MERCADO_ID, null, null, null, null));
        }

        @Test
        void elMontoLaDescripcionYLaCuentaSeResuelvenComoEnElAlta() {
            hayGrupo(trio());
            elModeloCorrige(de("1", "monto", "5000.50"), de("2", "descripcion", "  Pan integral "),
                    new AssistantDecision.CorregirMovimiento("3", "Ahorros", "Ahorros", null, null, null, null,
                            null));

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS));

            assertThat(seCorrigio()).containsExactly(
                    new PendingCorrection(primero, null, null, new BigDecimal("5000.50"), null, null, null),
                    new PendingCorrection(segundo, null, null, null, "Pan integral", null, null),
                    new PendingCorrection(tercero, AHORROS_ID, null, null, null, null, null));
        }

        @Test
        void otroDiaVaAMediodiaEnLaZonaDelRelojYHoyVaComoElInstanteActual() {
            hayGrupo(trio());
            elModeloCorrige(de("1", "fecha", "2026-10-05"), de("2", "fecha", "2026-10-08"));

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS));

            assertThat(seCorrigio()).extracting(PendingCorrection::occurredAt)
                    .containsExactly("2026-10-05T12:00-05:00", "2026-10-08T10:00-05:00");
        }

        @Test
        void unaCuotaLlegaComoUnoParaQueElGastoVuelvaAUnaSolaCuota() {
            hayGrupo(List.of(enEfectivo(), enVisa(segundo, "7000", "Pan", 3), enVisa(tercero, "9000", "Jugo")));
            elModeloCorrige(de("2", "cuotas", "1"));

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS));

            assertThat(seCorrigio()).containsExactly(
                    new PendingCorrection(segundo, null, null, null, null, null, 1));
        }

        @Test
        void lasCuotasDeUnNumeroLlegaSoloAEse() {
            hayGrupo(trio());
            elModeloCorrige(de("2", "cuotas", " 3 "));

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS));

            assertThat(seCorrigio()).containsExactly(
                    new PendingCorrection(segundo, null, null, null, null, null, 3));
        }

        @Test
        void lasCuotasSinNumeroVanATodosLosGastosDeTarjetaYElMensajeLosNombra() {
            hayGrupo(trio());
            elModeloCorrige(de(null, "cuotas", "3"));

            respuesta(r -> assertThat(r.message()).isEqualTo("Corregí los movimientos 2, 3."));

            assertThat(seCorrigio()).containsExactly(
                    new PendingCorrection(segundo, null, null, null, null, null, 3),
                    new PendingCorrection(tercero, null, null, null, null, null, 3));
        }

        @Test
        void lasCuotasSinNumeroSinTarjetasPidenAclararSinEscribir() {
            hayGrupo(List.of(enEfectivo()));
            elModeloCorrige(de(null, "cuotas", "3"));

            aclaraSinEscribir("Ningún gasto pendiente del último registro es de tarjeta de crédito.");
        }

        @Test
        void sinNumeroYConUnSoloPendienteSeCorrigeEse() {
            hayGrupo(List.of(enVisa(segundo, "7000", "Pan")));
            elModeloCorrige(de(null, "descripcion", "Bloqueador"));

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS));

            assertThat(seCorrigio()).containsExactly(
                    new PendingCorrection(segundo, null, null, null, "Bloqueador", null, null));
        }

        @Test
        void sinNumeroYConVariosPendientesPideElNumeroConLosQueSiguen() {
            hayGrupo(trio());
            elModeloCorrige(de(null, "descripcion", "Bloqueador"));

            aclaraSinEscribir("Dime el número del movimiento que quieres corregir. Siguen pendientes: 1, 2, 3.");
        }

        @ParameterizedTest
        @CsvSource({"categoria,otros gastos", "monto,5000.00", "descripcion,'  Cafe '", "fecha,2026-10-04", "cuotas,1"})
        void unCampoIgualAlDelPendientePideQueCambiarSinEscribir(String campo, String valor) {
            hayGrupo(trio());
            elModeloCorrige(de("1", campo, valor));

            aclaraSinEscribir("Dime qué cambiar: cuenta, categoría, monto, descripción, fecha o cuotas.");
        }

        @Test
        void unaCuentaIgualALaDelPendientePideQueCambiarSinEscribir() {
            hayGrupo(trio());
            elModeloCorrige(new AssistantDecision.CorregirMovimiento("1", "efectivo", "Efectivo", null, null, null,
                    null, null));

            aclaraSinEscribir("Dime qué cambiar: cuenta, categoría, monto, descripción, fecha o cuotas.");
        }

        @Test
        void lasCuotasIgualesALasDelPendienteNoSonCambio() {
            hayGrupo(List.of(enEfectivo(), enVisa(segundo, "7000", "Pan", 3), enVisa(tercero, "9000", "Jugo")));
            elModeloCorrige(de("2", "cuotas", "3"));

            aclaraSinEscribir("Dime qué cambiar:");
        }

        @Test
        void conUnCampoIgualYOtroDistintoElPuertoRecibeSoloElDistinto() {
            hayGrupo(trio());
            elModeloCorrige(new AssistantDecision.CorregirMovimiento("1", null, null, "Otros gastos", "5000.50", null,
                    null, null));

            respuesta(r -> assertThat(r.message()).isEqualTo("Corregí el movimiento 1."));

            assertThat(seCorrigio()).containsExactly(
                    new PendingCorrection(primero, null, null, new BigDecimal("5000.50"), null, null, null));
        }

        @Test
        void conDosLlamadasYUnaSinCambiosSoloEscribeLaOtraYElMensajeNombraSuNumero() {
            hayGrupo(trio());
            elModeloCorrige(de("1", "categoria", "Otros gastos"), de("3", "monto", "9500"));

            respuesta(r -> assertThat(r.message()).isEqualTo("Corregí el movimiento 3."));

            assertThat(seCorrigio()).containsExactly(
                    new PendingCorrection(tercero, null, null, new BigDecimal("9500"), null, null, null));
        }

        @Test
        void lasCuotasSinNumeroSoloLlegaALosGastosQueCambian() {
            hayGrupo(List.of(enEfectivo(), enVisa(segundo, "7000", "Pan", 3), enVisa(tercero, "9000", "Jugo")));
            elModeloCorrige(de(null, "cuotas", "3"));

            respuesta(r -> assertThat(r.message()).isEqualTo("Corregí el movimiento 3."));

            assertThat(seCorrigio()).containsExactly(
                    new PendingCorrection(tercero, null, null, null, null, null, 3));
        }

        @Test
        void unaCorreccionSinCambiosConGrupoRenuevaElPlazoComoCualquierAclaracion() {
            hayGrupoDeHace(Duration.ofMinutes(8), trio(), trio());
            elModeloCorrige(de("1", "monto", "5000"));

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.NEEDS_CLARIFICATION));

            verify(grupos).save(eq(USER_ID), eq(WEB_CHAT), guardado.capture());
            assertThat(guardado.getValue().actualizado()).isEqualTo(AHORA);
        }

        @Test
        void unNumeroQueNoEsEnteroPideElNumero() {
            hayGrupo(trio());
            elModeloCorrige(de("uno", "descripcion", "Bloqueador"));

            aclaraSinEscribir("Dime el número del movimiento que quieres corregir. Siguen pendientes: 1, 2, 3.");
        }

        @Test
        void unNumeroQueNoExisteDiceCualesSiguenPendientes() {
            hayGrupo(trio());
            elModeloCorrige(de("5", "categoria", "Mercado"));

            aclaraSinEscribir("El movimiento 5 no está pendiente en el último registro. Siguen pendientes: 1, 2, 3.");
        }

        @Test
        void unNumeroYaConfirmadoNoSeRenumera() {
            hayGrupo(List.of(enEfectivo(), enVisa(tercero, "9000", "Jugo")));
            elModeloCorrige(de("2", "categoria", "Mercado"));

            aclaraSinEscribir("El movimiento 2 no está pendiente en el último registro. Siguen pendientes: 1, 3.");
        }

        @ParameterizedTest
        @CsvSource(value = {"null,null", "'  ','  '"}, nullValues = "null")
        void unaLlamadaSinNingunCampoPideQueCambiar(String monto, String descripcion) {
            hayGrupo(trio());
            elModeloCorrige(new AssistantDecision.CorregirMovimiento("1", null, null, null, monto, descripcion, null,
                    null));

            aclaraSinEscribir("Dime qué cambiar: cuenta, categoría, monto, descripción, fecha o cuotas.");
        }

        @ParameterizedTest
        @ValueSource(strings = {"60", "0", "49", "-2", "tres", "2.5"})
        void unaCuotaFueraDeRangoPideAclararConElNumeroDelMovimiento(String cuotas) {
            hayGrupo(trio());
            elModeloCorrige(de("2", "cuotas", cuotas));

            aclaraSinEscribir("Movimiento 2: Las cuotas tienen que ser un número entero de 1 a 48.");
        }

        @Test
        void unaCuotaFueraDeRangoSinNumeroPideAclararSinPrefijo() {
            hayGrupo(trio());
            elModeloCorrige(de(null, "cuotas", "60"));

            respuesta(r -> {
                assertThat(r.intent()).isEqualTo(AssistantIntent.NEEDS_CLARIFICATION);
                assertThat(r.message()).isEqualTo("Las cuotas tienen que ser un número entero de 1 a 48.");
            });
            verify(correcciones, never()).apply(any(), any());
        }

        @Test
        void unaCategoriaQueNoTienePideAclararConSusCategorias() {
            hayGrupo(trio());
            elModeloCorrige(de("1", "categoria", "Joyas"));

            aclaraSinEscribir("Movimiento 1:", "Joyas", "Mercado");
        }

        @Test
        void unaCategoriaDeIngresoParaUnGastoPideAclarar() {
            hayGrupo(trio());
            elModeloCorrige(de("1", "categoria", "Salario"));

            aclaraSinEscribir("Movimiento 1:", "Salario");
        }

        @Test
        void unaCategoriaParaUnaTransferenciaPideAclarar() {
            hayGrupo(List.of(new GroupPending(primero, TransactionType.TRANSFER, new BigDecimal("5000"), "COP",
                    "Pasar plata", Instant.parse("2026-10-05T17:00:00Z"), "Efectivo", false, "Ahorros", null, null)));
            elModeloCorrige(de("1", "categoria", "Mercado"));

            aclaraSinEscribir("Movimiento 1: Una transferencia no lleva categoría.");
        }

        @Test
        void unaCuentaQueNoTienePideAclararSinEscribir() {
            hayGrupo(trio());
            elModeloCorrige(new AssistantDecision.CorregirMovimiento("1", "Nequi", "Nequi", null, null, null, null,
                    null));

            aclaraSinEscribir("Movimiento 1:", "Nequi");
        }

        @Test
        void unMontoInvalidoPideAclararSinEscribir() {
            hayGrupo(trio());
            elModeloCorrige(de("1", "monto", "-5"));

            aclaraSinEscribir("Movimiento 1:", "El monto debe ser un numero mayor que cero");
        }

        @Test
        void unaFechaInvalidaPideAclararSinEscribir() {
            hayGrupo(trio());
            elModeloCorrige(de("1", "fecha", "ayer"));

            aclaraSinEscribir("Movimiento 1:", "AAAA-MM-DD");
        }

        @Test
        void unaDescripcionVaciaOLargaPideAclararSinEscribir() {
            hayGrupo(trio());
            elModeloCorrige(de("1", "descripcion", "x".repeat(256)));

            aclaraSinEscribir("Movimiento 1:", "La descripcion es obligatoria");
        }

        @Test
        void unaCorreccionQueNoSeResuelveNoEscribeLasOtrasDelMensaje() {
            hayGrupo(trio());
            elModeloCorrige(de("1", "categoria", "Mercado"), de("2", "categoria", "Joyas"));

            aclaraSinEscribir("Movimiento 2:", "Joyas");
        }

        @Test
        void variasCorreccionesLlegaranJuntasEnOrdenYElMensajeNombraLosNumerosDistintos() {
            hayGrupo(trio());
            elModeloCorrige(de("3", "monto", "9500"), de("1", "categoria", "Mercado"), de("3", "descripcion", "Jugo grande"));

            respuesta(r -> assertThat(r.message()).isEqualTo("Corregí los movimientos 1, 3."));

            assertThat(seCorrigio()).extracting(PendingCorrection::transactionId)
                    .containsExactly(tercero, primero, tercero);
        }

        @Test
        void siTodasSonDelMismoNumeroElMensajeEsDeUno() {
            hayGrupo(trio());
            elModeloCorrige(de("3", "monto", "9500"), de("3", "descripcion", "Jugo grande"));

            respuesta(r -> assertThat(r.message()).isEqualTo("Corregí el movimiento 3."));
        }

        @ParameterizedTest
        @EnumSource(value = ErrorCategory.class, names = {"INVALID_INPUT", "CONFLICT"})
        void loQueRechazaElCoreSeExplicaConElNumeroDelMovimientoRechazado(ErrorCategory categoria) {
            hayGrupo(trio());
            elModeloCorrige(de("1", "categoria", "Mercado"), de("3", "cuotas", "3"));
            when(correcciones.apply(eq(USER_ID), any())).thenReturn(Mono.error(
                    new CorreccionRechazadaException(1, rechazo(categoria, "error.cuotas.tarjeta-sin-dias"))));

            respuesta(r -> esAclaracion(r, "Movimiento 3: No pude completar lo que pediste: La tarjeta necesita dia de "
                    + "corte y dia de pago para calcular las cuotas."));
        }

        @Test
        void unPendienteDescartadoEnMedioEsAclaracionConLosQueSiguen() {
            hayGrupo(trio());
            elModeloCorrige(de("1", "categoria", "Mercado"), de("3", "monto", "9500"));
            when(correcciones.apply(eq(USER_ID), any())).thenReturn(Mono.error(
                    new CorreccionRechazadaException(1, rechazo(ErrorCategory.NOT_FOUND, "error.movimiento.no-encontrado"))));

            respuesta(r -> esAclaracion(r,
                    "El movimiento 3 no está pendiente en el último registro. Siguen pendientes: 1, 2."));
        }

        @Test
        void otroRechazoDelCoreSaleComoElError() {
            hayGrupo(trio());
            elModeloCorrige(de("1", "categoria", "Mercado"));
            DomainException caido = new DomainException(ErrorCategory.UPSTREAM_FAILURE,
                    ErrorCodes.EXTERNAL_SERVICE_ERROR, "No disponible", "server");
            when(correcciones.apply(eq(USER_ID), any())).thenReturn(Mono.error(
                    new CorreccionRechazadaException(0, caido)));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).verifyErrorMatches(e -> e == caido);

            verify(grupos, never()).save(any(), any(), any());
            verify(grupos, never()).delete(any(), any());
        }

        @Test
        void unErrorQueNoEsUnRechazoSaleTalCual() {
            hayGrupo(trio());
            elModeloCorrige(de("1", "categoria", "Mercado"));
            IllegalStateException roto = new IllegalStateException("roto");
            when(correcciones.apply(eq(USER_ID), any())).thenReturn(Mono.error(roto));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).verifyErrorMatches(e -> e == roto);
        }

        @Test
        void laRespuestaSaleDeLaSegundaLecturaDeLosPendientes() {
            GroupPending corregido = new GroupPending(tercero, TransactionType.EXPENSE, new BigDecimal("9500"), "COP",
                    "Jugo", Instant.parse("2026-10-05T17:00:00Z"), "Visa", true, null, "Mercado", 3);
            hayGrupoDeHace(Duration.ofMinutes(1), trio(), List.of(enEfectivo(), corregido));
            elModeloCorrige(de("3", "monto", "9500"));

            respuesta(r -> {
                assertThat(r.group().transactions()).extracting(CreatedMovement::number).containsExactly(1, 3);
                assertThat(r.group().transactions().get(1).amount()).isEqualByComparingTo("9500");
                assertThat(r.group().transactions().get(1).plannedInstallmentCount()).isEqualTo(3);
            });

            verify(grupos, times(2)).pendientes(USER_ID, List.of(primero, segundo, tercero));
        }

        @Test
        void elMontoLeidoConLaEscalaDeLaColumnaSaleSinCerosDeSobra() {
            GroupPending corregido = new GroupPending(tercero, TransactionType.EXPENSE, new BigDecimal("7900.0000"),
                    "COP", "Jugo", Instant.parse("2026-10-05T17:00:00Z"), "Visa", true, null, "Mercado", 3);
            GroupPending conCentavos = new GroupPending(primero, TransactionType.EXPENSE, new BigDecimal("1250.5000"),
                    "COP", "Pan", Instant.parse("2026-10-05T17:00:00Z"), "Visa", true, null, "Mercado", null);
            hayGrupoDeHace(Duration.ofMinutes(1), trio(), List.of(conCentavos, corregido));
            elModeloCorrige(de("3", "monto", "7900"));

            respuesta(r -> assertThat(r.group().transactions()).extracting(m -> m.amount().toPlainString())
                    .containsExactly("1250.5", "7900"));
        }

        @Test
        void unaCorreccionAplicadaGuardaElMismoGrupoConElPlazoRenovadoYBorraLaConversacion() {
            hayGrupoDeHace(Duration.ofMinutes(8), trio(), trio());
            elModeloCorrige(de("1", "categoria", "Mercado"));

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS));

            verify(grupos).save(eq(USER_ID), eq(WEB_CHAT), guardado.capture());
            assertThat(guardado.getValue()).isEqualTo(new RememberedGroup(GRUPO_ID, List.of(primero, segundo, tercero), AHORA));
            verify(conversaciones).delete(USER_ID, WEB_CHAT);
            verify(grupos, never()).delete(any(), any());
        }

        @Test
        void unaAclaracionConGrupoTambienRenuevaElPlazo() {
            hayGrupoDeHace(Duration.ofMinutes(8), trio(), trio());
            elModeloCorrige(de("1", "categoria", "Joyas"));

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.NEEDS_CLARIFICATION));

            verify(grupos).save(eq(USER_ID), eq(WEB_CHAT), guardado.capture());
            assertThat(guardado.getValue().actualizado()).isEqualTo(AHORA);
            assertThat(guardado.getValue().transactionIds()).containsExactly(primero, segundo, tercero);
            verify(conversaciones).delete(USER_ID, WEB_CHAT);
            verify(grupos, never()).delete(any(), any());
        }

        @Test
        void siLaRespuestaNoTraePendientesSeOlvidaElGrupo() {
            hayGrupoDeHace(Duration.ofMinutes(1), trio(), List.of());
            elModeloCorrige(de("1", "categoria", "Mercado"));

            respuesta(r -> {
                assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS);
                assertThat(r.group().id()).isEqualTo(GRUPO_ID);
                assertThat(r.group().transactions()).isEmpty();
            });

            verify(grupos).delete(USER_ID, WEB_CHAT);
            verify(grupos, never()).save(any(), any(), any());
            verify(conversaciones).delete(USER_ID, WEB_CHAT);
        }

        @Test
        void sinGrupoRecordadoPideAclararYNoTocaNada() {
            elModeloCorrige(de("1", "categoria", "Mercado"));

            respuesta(r -> esAclaracion(r, "No tengo movimientos recientes que corregir. "
                    + "Puedes corregirlos en Pendientes de la web."));

            verify(correcciones, never()).apply(any(), any());
            verify(grupos, never()).save(any(), any(), any());
            verify(grupos, never()).delete(any(), any());
            verify(conversaciones).delete(USER_ID, WEB_CHAT);
        }

        @Test
        void unGrupoVencidoEsComoSiNoHubieraGrupo() {
            hayGrupoDeHace(VENCE, trio(), trio());
            elModeloCorrige(de("1", "categoria", "Mercado"));

            respuesta(r -> esAclaracion(r, "No tengo movimientos recientes que corregir."));

            verify(correcciones, never()).apply(any(), any());
            verify(grupos, never()).save(any(), any(), any());
        }

        @Test
        void unGrupoCorregidoALos8MinutosSigueVigenteALos16() {
            hayGrupoDeHace(Duration.ofMinutes(8), trio(), trio());
            elModeloCorrige(de("1", "categoria", "Mercado"));
            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS));
            verify(grupos).save(eq(USER_ID), eq(WEB_CHAT), guardado.capture());
            RememberedGroup renovado = guardado.getValue();

            when(grupos.find(USER_ID, WEB_CHAT)).thenReturn(Mono.just(renovado));
            when(grupos.pendientes(eq(USER_ID), any())).thenReturn(Flux.fromIterable(trio()), Flux.fromIterable(trio()));
            Clock mas8 = Clock.fixed(AHORA.plus(Duration.ofMinutes(8)), RELOJ.getZone());

            StepVerifier.create(useCase(mas8).atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS))
                    .verifyComplete();

            verify(correcciones, times(2)).apply(eq(USER_ID), any());
        }
    }

    /**
     * FIN-274: un mensaje que repite el registro del grupo y el modelo lee como correccion que no cambia nada se
     * interpreta otra vez sin el grupo, y solo un alta de esa segunda lectura se adopta.
     */
    @Nested
    class RegistroRepetido {

        private final UUID primero = UUID.fromString("30000000-0000-7000-8000-0000000000a1");
        private final UUID segundo = UUID.fromString("30000000-0000-7000-8000-0000000000a2");

        private final ArgumentCaptor<RememberedGroup> guardado = ArgumentCaptor.forClass(RememberedGroup.class);

        @BeforeEach
        void hayGrupo() {
            when(grupos.find(USER_ID, WEB_CHAT)).thenReturn(Mono.just(
                    new RememberedGroup(UUID.fromString("71000000-0000-7000-8000-0000000000ff"),
                            List.of(primero, segundo), AHORA.minus(Duration.ofMinutes(8)))));
            when(grupos.pendientes(eq(USER_ID), any())).thenAnswer(i -> Flux.just(
                    new GroupPending(primero, TransactionType.EXPENSE, new BigDecimal("5000"), "COP", "Cafe",
                            Instant.parse("2026-10-04T17:00:00Z"), "Efectivo", false, null, "Mercado", null),
                    new GroupPending(segundo, TransactionType.EXPENSE, new BigDecimal("7000"), "COP", "Pan",
                            Instant.parse("2026-10-04T17:00:00Z"), "Efectivo", false, null, "Mercado", null)));
            when(correcciones.apply(eq(USER_ID), any())).thenReturn(Mono.just(new GroupOutcome(List.of())));
        }

        private AssistantDecision corrigeConDatosIguales() {
            return new AssistantDecision.ActuarSobreElGrupo(List.of(new AssistantDecision.CorregirMovimiento("1", null,
                    null, null, "5000", null, null, null)), List.of(), List.of());
        }

        private AssistantDecision altaDeDos() {
            return new AssistantDecision.CrearMovimientos(List.of(gasto("5000", "Efectivo", "Mercado", "Cafe", null),
                    gasto("7000", "Efectivo", "Mercado", "Pan", null)));
        }

        /** La primera lectura (con grupo) y la segunda (sin grupo), segun lo que trae el contexto. */
        private void elModeloLee(AssistantDecision conGrupo, AssistantDecision sinGrupo) {
            when(modelo.interpretar(eq(MENSAJE), any())).thenAnswer(i -> Mono.just(
                    i.<AssistantContext>getArgument(1).grupo().isEmpty() ? sinGrupo : conGrupo));
        }

        private void respuesta(Consumer<AssistantReply> comprobacion) {
            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).assertNext(comprobacion).verifyComplete();
        }

        @Test
        void unaCorreccionSinCambiosSeReinterpretaSinElGrupoYRegistraElAlta() {
            elModeloLee(corrigeConDatosIguales(), altaDeDos());

            respuesta(r -> {
                assertThat(r.intent()).isEqualTo(AssistantIntent.CREATE_TRANSACTION);
                assertThat(r.group().transactions()).hasSize(2);
            });

            verify(pendientes).register(eq(USER_ID), eq(WEB_CHAT), nuevos.capture());
            assertThat(nuevos.getValue()).hasSize(2);
            verify(correcciones, never()).apply(any(), any());
            verify(grupos).save(eq(USER_ID), eq(WEB_CHAT), guardado.capture());
            assertThat(guardado.getValue().groupId()).isEqualTo(GRUPO_ID);
            assertThat(guardado.getValue().transactionIds()).hasSize(2).doesNotContain(primero, segundo);
            assertThat(guardado.getValue().actualizado()).isEqualTo(AHORA);
        }

        @Test
        void dosInterpretacionesDeUnMensajeConsumenUnTurno() {
            var caso = useCase(RELOJ, 1);
            elModeloLee(corrigeConDatosIguales(), altaDeDos());

            StepVerifier.create(caso.atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.CREATE_TRANSACTION))
                    .verifyComplete();
            StepVerifier.create(caso.atender(USER_ID, WEB_CHAT, MENSAJE))
                    .expectError(DemasiadasPeticionesException.class).verify();
            verify(modelo, times(2)).interpretar(eq(MENSAJE), any());
        }

        @Test
        void laSegundaInterpretacionNoRecibeElGrupo() {
            elModeloLee(corrigeConDatosIguales(), altaDeDos());

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.CREATE_TRANSACTION));

            verify(modelo, times(2)).interpretar(eq(MENSAJE), contexto.capture());
            AssistantContext primera = contexto.getAllValues().get(0);
            AssistantContext segunda = contexto.getAllValues().get(1);
            assertThat(primera.grupo()).hasSize(2);
            assertThat(segunda.grupo()).isEmpty();
            assertThat(segunda).isEqualTo(new AssistantContext(primera.hoy(), primera.cuentas(), primera.tarjetas(),
                    primera.categorias(), primera.pendiente(), List.of()));
        }

        @Test
        void unaLlamadaSinCamposTambienSeReinterpreta() {
            elModeloLee(new AssistantDecision.ActuarSobreElGrupo(List.of(new AssistantDecision.CorregirMovimiento("1",
                    null, null, null, null, null, null, null)), List.of(), List.of()), altaDeDos());

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.CREATE_TRANSACTION));

            verify(pendientes).register(eq(USER_ID), eq(WEB_CHAT), any());
            verify(correcciones, never()).apply(any(), any());
        }

        @Test
        void sinGrupoTampocoRegistraYSigueLaAclaracionSinCambios() {
            elModeloLee(corrigeConDatosIguales(), new AssistantDecision.SinFuncion());

            respuesta(r -> esAclaracion(r, "Dime qué cambiar"));

            verify(pendientes, never()).register(any(), any(), any());
            verify(correcciones, never()).apply(any(), any());
            verify(grupos).save(eq(USER_ID), eq(WEB_CHAT), guardado.capture());
            assertThat(guardado.getValue().transactionIds()).containsExactly(primero, segundo);
            assertThat(guardado.getValue().actualizado()).isEqualTo(AHORA);
        }

        @Test
        void unaConsultaEnLaSegundaInterpretacionNoSeAtiende() {
            elModeloLee(corrigeConDatosIguales(), new AssistantDecision.ConsultarSaldo(null, null));

            respuesta(r -> esAclaracion(r, "Dime qué cambiar"));

            verifyNoInteractions(saldos);
            verify(pendientes, never()).register(any(), any(), any());
        }

        @Test
        void unaCorreccionQueCambiaAlgoSinGrupoRegistradaPregunta() {
            elModeloLee(new AssistantDecision.ActuarSobreElGrupo(List.of(new AssistantDecision.CorregirMovimiento("1",
                    null, null, "Mercado", "9000", null, null, null)), List.of(), List.of()),
                    new AssistantDecision.CrearMovimientos(List.of(gasto("5000", "Efectivo", "Mercado", "Cafe", null))));
            when(grupos.pendientes(eq(USER_ID), any())).thenAnswer(i -> Flux.just(
                    new GroupPending(primero, TransactionType.EXPENSE, new BigDecimal("5000"), "COP", "Cafe",
                            Instant.parse("2026-10-04T17:00:00Z"), "Efectivo", false, null, "Mercado", null)));

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.NEEDS_CLARIFICATION));

            verify(modelo, times(2)).interpretar(any(), any());
            verify(pendientes, never()).register(any(), any(), any());
            verify(correcciones, never()).apply(any(), any());
        }

        private AssistantDecision correccionVaciaCon(List<AssistantDecision.Seleccion> confirmaciones,
                List<AssistantDecision.Seleccion> descartes) {
            return new AssistantDecision.ActuarSobreElGrupo(List.of(new AssistantDecision.CorregirMovimiento("1",
                    null, null, null, null, null, null, null)), confirmaciones, descartes);
        }

        @Test
        void unaCorreccionVaciaConConfirmacionesNoSeReinterpreta() {
            elModeloLee(correccionVaciaCon(List.of(new AssistantDecision.Seleccion(List.of("2"), List.of())),
                    List.of()), altaDeDos());

            respuesta(r -> esAclaracion(r, "Dime qué cambiar"));

            verify(modelo, times(1)).interpretar(any(), any());
            verify(pendientes, never()).register(any(), any(), any());
        }

        @Test
        void unaCorreccionVaciaConDescartesNoSeReinterpreta() {
            elModeloLee(correccionVaciaCon(List.of(),
                    List.of(new AssistantDecision.Seleccion(List.of("2"), List.of()))), altaDeDos());

            respuesta(r -> esAclaracion(r, "Dime qué cambiar"));

            verify(modelo, times(1)).interpretar(any(), any());
            verify(pendientes, never()).register(any(), any(), any());
        }

        @Test
        void unaCorreccionRechazadaNoSeReinterpreta() {
            elModeloLee(new AssistantDecision.ActuarSobreElGrupo(List.of(new AssistantDecision.CorregirMovimiento("1",
                    null, null, "Inexistente", null, null, null, null)), List.of(), List.of()), altaDeDos());

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.NEEDS_CLARIFICATION));

            verify(modelo, times(1)).interpretar(any(), any());
            verify(pendientes, never()).register(any(), any(), any());
        }

        @Test
        void elAltaDeLaReinterpretacionQuePideAclararGuardaLaConversacion() {
            elModeloLee(corrigeConDatosIguales(), new AssistantDecision.CrearMovimientos(List.of(
                    gasto("5000", null, "Mercado", "Cafe", null))));

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.NEEDS_CLARIFICATION));

            verify(conversaciones).save(eq(USER_ID), eq(WEB_CHAT), any());
            verify(grupos).delete(USER_ID, WEB_CHAT);
            verify(grupos, never()).save(any(), any(), any());
            verify(pendientes, never()).register(any(), any(), any());
        }
    }

    /**
     * FIN-277: con un grupo recordado, toda correccion que cambia algo se interpreta otra vez sin el grupo; si el modelo
     * registra, se pregunta si se registra de nuevo y no se escribe nada.
     */
    @Nested
    class RegistroRepetidoCorregido {

        private final UUID primero = UUID.fromString("30000000-0000-7000-8000-0000000000a1");
        private final UUID segundo = UUID.fromString("30000000-0000-7000-8000-0000000000a2");
        private final UUID grupoRecordado = UUID.fromString("71000000-0000-7000-8000-0000000000ff");
        private static final String PREGUNTA = "Esos 2 gastos se parecen a los del último registro. ¿Los registro otra "
                + "vez como nuevos?";

        private final ArgumentCaptor<RememberedGroup> guardado = ArgumentCaptor.forClass(RememberedGroup.class);
        private final ArgumentCaptor<GroupChanges> aplicados = ArgumentCaptor.forClass(GroupChanges.class);
        private final ArgumentCaptor<AssistantConversation> conversacion =
                ArgumentCaptor.forClass(AssistantConversation.class);

        @BeforeEach
        void hayGrupoConElDosCorregido() {
            when(grupos.find(USER_ID, WEB_CHAT)).thenReturn(Mono.just(
                    new RememberedGroup(grupoRecordado, List.of(primero, segundo), AHORA.minus(Duration.ofMinutes(8)))));
            when(grupos.pendientes(eq(USER_ID), any())).thenAnswer(i -> Flux.just(
                    new GroupPending(primero, TransactionType.EXPENSE, new BigDecimal("20000"), "COP", "Almuerzo",
                            Instant.parse("2026-10-04T17:00:00Z"), "Efectivo", false, null, "Mercado", null),
                    new GroupPending(segundo, TransactionType.EXPENSE, new BigDecimal("5000"), "COP", "Zapatos",
                            Instant.parse("2026-10-04T17:00:00Z"), "Efectivo", false, null, "Mercado", null)));
            when(correcciones.apply(eq(USER_ID), any())).thenReturn(Mono.just(new GroupOutcome(List.of())));
        }

        private static AssistantDecision.CorregirMovimiento corrige(String numero, String cuenta, String monto) {
            return new AssistantDecision.CorregirMovimiento(numero, cuenta, cuenta, null, monto, null, null, null);
        }

        private static AssistantDecision actua(List<AssistantDecision.CorregirMovimiento> correcciones,
                List<AssistantDecision.Seleccion> confirmaciones, List<AssistantDecision.Seleccion> descartes) {
            return new AssistantDecision.ActuarSobreElGrupo(correcciones, confirmaciones, descartes);
        }

        private AssistantDecision elDosAlOriginal() {
            return actua(List.of(corrige("2", "Efectivo", "300000")), List.of(), List.of());
        }

        private AssistantDecision altaDeDos() {
            return new AssistantDecision.CrearMovimientos(List.of(gasto("20000", "Efectivo", "Mercado", "Almuerzo", null),
                    gasto("300000", "Efectivo", "Mercado", "Zapatos", null)));
        }

        /** La primera lectura (con grupo) y la segunda (sin grupo), segun lo que trae el contexto. */
        private void elModeloLee(AssistantDecision conGrupo, AssistantDecision sinGrupo) {
            when(modelo.interpretar(eq(MENSAJE), any())).thenAnswer(i -> Mono.just(
                    i.<AssistantContext>getArgument(1).grupo().isEmpty() ? sinGrupo : conGrupo));
        }

        private void respuesta(Consumer<AssistantReply> comprobacion) {
            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).assertNext(comprobacion).verifyComplete();
        }

        private void pregunta(AssistantReply r) {
            esAclaracion(r, PREGUNTA, "dime el número y el dato");
        }

        private void nadaEscrito() {
            verify(correcciones, never()).apply(any(), any());
            verify(pendientes, never()).register(any(), any(), any());
        }

        @Test
        void corregirElDosQueSinGrupoSeRegistraPregunta() {
            elModeloLee(elDosAlOriginal(), altaDeDos());

            respuesta(this::pregunta);

            nadaEscrito();
            verify(modelo, times(2)).interpretar(eq(MENSAJE), any());
        }

        @Test
        void corregirTodoQueSinGrupoSeRegistraPregunta() {
            elModeloLee(actua(List.of(corrige("1", "Efectivo", null), corrige("2", "Efectivo", "300000")), List.of(),
                    List.of()), altaDeDos());

            respuesta(this::pregunta);

            nadaEscrito();
        }

        @Test
        void conConfirmacionesPreguntaSinConfirmar() {
            elModeloLee(actua(List.of(corrige("1", "Efectivo", null), corrige("2", "Efectivo", "300000")),
                    List.of(new AssistantDecision.Seleccion(List.of(), List.of())), List.of()), altaDeDos());

            respuesta(this::pregunta);

            nadaEscrito();
        }

        @Test
        void laPreguntaGuardaLaConversacionYRenuevaElGrupo() {
            elModeloLee(elDosAlOriginal(), altaDeDos());
            AtomicReference<String> mensaje = new AtomicReference<>();

            respuesta(r -> mensaje.set(r.message()));

            verify(conversaciones).save(eq(USER_ID), eq(WEB_CHAT), conversacion.capture());
            assertThat(conversacion.getValue().movimientos())
                    .isEqualTo(((AssistantDecision.CrearMovimientos) altaDeDos()).movimientos());
            assertThat(conversacion.getValue().aclaracion()).isEqualTo(mensaje.get());
            verify(grupos).save(eq(USER_ID), eq(WEB_CHAT), guardado.capture());
            assertThat(guardado.getValue().groupId()).isEqualTo(grupoRecordado);
            assertThat(guardado.getValue().transactionIds()).containsExactly(primero, segundo);
            assertThat(guardado.getValue().actualizado()).isEqualTo(AHORA);
            verify(grupos, never()).delete(any(), any());
        }

        @Test
        void sinGrupoNoRegistraYSeCorrige() {
            elModeloLee(actua(List.of(corrige("2", null, "300000")), List.of(), List.of()),
                    new AssistantDecision.SinFuncion());

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS));

            verify(modelo, times(2)).interpretar(eq(MENSAJE), any());
            verify(correcciones).apply(eq(USER_ID), aplicados.capture());
            assertThat(aplicados.getValue().correcciones()).singleElement().satisfies(c -> {
                assertThat(c.transactionId()).isEqualTo(segundo);
                assertThat(c.amount()).isEqualByComparingTo("300000");
            });
        }

        @Test
        void conConfirmacionesSinRegistroSeAtiendeComoSiempre() {
            elModeloLee(actua(List.of(corrige("1", null, "25000")),
                    List.of(new AssistantDecision.Seleccion(List.of("2"), List.of())), List.of()),
                    new AssistantDecision.SinFuncion());

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS));

            verify(modelo, times(2)).interpretar(eq(MENSAJE), any());
            verify(correcciones).apply(eq(USER_ID), aplicados.capture());
            assertThat(aplicados.getValue().correcciones()).singleElement()
                    .satisfies(c -> assertThat(c.transactionId()).isEqualTo(primero));
            assertThat(aplicados.getValue().confirmar()).containsExactly(segundo);
        }

        @Test
        void soloConfirmacionesNoSeReinterpretan() {
            elModeloLee(actua(List.of(), List.of(new AssistantDecision.Seleccion(List.of("1"), List.of())), List.of()),
                    altaDeDos());

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS));

            verify(modelo, times(1)).interpretar(eq(MENSAJE), any());
        }

        @Test
        void soloDescartesNoSeReinterpretan() {
            elModeloLee(actua(List.of(), List.of(), List.of(new AssistantDecision.Seleccion(List.of("1"), List.of()))),
                    altaDeDos());

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS));

            verify(modelo, times(1)).interpretar(eq(MENSAJE), any());
        }

        @Test
        void sinCambiosSigueSiendoUnAlta() {
            elModeloLee(actua(List.of(corrige("1", "Efectivo", "20000"), corrige("2", "Efectivo", "5000")), List.of(),
                    List.of()), altaDeDos());

            respuesta(r -> assertThat(r.intent()).as(r.message()).isEqualTo(AssistantIntent.CREATE_TRANSACTION));

            verify(pendientes).register(eq(USER_ID), eq(WEB_CHAT), any());
            verify(correcciones, never()).apply(any(), any());
        }

        @Test
        void unaCorreccionRechazadaNoPregunta() {
            elModeloLee(actua(List.of(new AssistantDecision.CorregirMovimiento("1", null, null, "Inexistente", null,
                    null, null, null), corrige("2", null, "300000")), List.of(), List.of()), altaDeDos());

            respuesta(r -> {
                assertThat(r.intent()).isEqualTo(AssistantIntent.NEEDS_CLARIFICATION);
                assertThat(r.message()).doesNotContain("otra vez como nuevos");
            });

            verify(modelo, times(1)).interpretar(eq(MENSAJE), any());
            nadaEscrito();
        }

        private static AssistantDecision altaDe(AssistantDecision.CrearMovimiento... movimientos) {
            return new AssistantDecision.CrearMovimientos(List.of(movimientos));
        }

        @Test
        void unaCorreccionQueSinGrupoEsOtroGastoSeAplica() {
            elModeloLee(elDosAlOriginal(), altaDe(gasto("300000", "Efectivo", "Mercado", "El 2", null)));

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS));

            verify(modelo, times(2)).interpretar(eq(MENSAJE), any());
            verify(correcciones).apply(eq(USER_ID), aplicados.capture());
            assertThat(aplicados.getValue().correcciones()).singleElement()
                    .satisfies(c -> assertThat(c.transactionId()).isEqualTo(segundo));
        }

        @Test
        void unaCorreccionQueSinGrupoEsUnGastoSinDescripcionSeAplica() {
            elModeloLee(elDosAlOriginal(), altaDe(gasto("300000", "Efectivo", "Mercado", null, null)));

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS));

            verify(modelo, times(2)).interpretar(eq(MENSAJE), any());
            verify(correcciones).apply(eq(USER_ID), any());
        }

        @Test
        void laCoincidenciaNormaliza() {
            elModeloLee(elDosAlOriginal(), altaDe(gasto("20000", "Efectivo", "Mercado", "  ALMUERZO ", null),
                    gasto("300000", "Efectivo", "Mercado", "zápatos", null)));

            respuesta(this::pregunta);

            nadaEscrito();
        }

        @Test
        void unAltaQueCoincideSoloEnParteSeAplica() {
            elModeloLee(elDosAlOriginal(), altaDe(gasto("20000", "Efectivo", "Mercado", "almuerzo", null),
                    gasto("12000", "Efectivo", "Mercado", "taxi", null)));

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS));

            verify(correcciones).apply(eq(USER_ID), any());
            verify(pendientes, never()).register(any(), any(), any());
        }

        @Test
        void laSegundaLecturaVaSinAclaracionNiGrupo() {
            hayLaPreguntaGuardada();
            elModeloLee(elDosAlOriginal(), altaDeDos());

            respuesta(this::pregunta);

            verify(modelo, times(2)).interpretar(eq(MENSAJE), contexto.capture());
            AssistantContext primera = contexto.getAllValues().getFirst();
            assertThat(primera.pendiente()).isNotNull();
            assertThat(primera.grupo()).hasSize(2);
            AssistantContext segunda = contexto.getAllValues().get(1);
            assertThat(segunda.pendiente()).isNull();
            assertThat(segunda.grupo()).isEmpty();
        }

        @Test
        void siLaSegundaLecturaFallaSeCorrige() {
            when(modelo.interpretar(eq(MENSAJE), any())).thenAnswer(i ->
                    i.<AssistantContext>getArgument(1).grupo().isEmpty()
                            ? Mono.error(new DomainException(ErrorCategory.INVALID_INPUT, List.of(DomainError.of(
                                    ErrorCodes.VALIDATION_ERROR.getCode(), "error.cuenta.desactivada", "x"))))
                            : Mono.just(elDosAlOriginal()));

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS));

            verify(modelo, times(2)).interpretar(eq(MENSAJE), any());
            verify(correcciones).apply(eq(USER_ID), any());
        }

        @Test
        void unaCorreccionVaciaJuntoAOtraNoLlamaTresVeces() {
            elModeloLee(actua(List.of(new AssistantDecision.CorregirMovimiento("1", null, null, null, null, null,
                    null, null), corrige("2", "Efectivo", "300000")), List.of(), List.of()), altaDeDos());

            respuesta(r -> assertThat(r.intent()).as(r.message()).isEqualTo(AssistantIntent.CREATE_TRANSACTION));

            verify(modelo, atMost(2)).interpretar(eq(MENSAJE), any());
            verify(pendientes).register(eq(USER_ID), eq(WEB_CHAT), any());
            verify(correcciones, never()).apply(any(), any());
        }

        @Test
        void laPreguntaDeUnGastoVaEnSingular() {
            elModeloLee(elDosAlOriginal(), altaDe(gasto("300000", "Efectivo", "Mercado", "Zapatos", null)));

            respuesta(r -> esAclaracion(r, "Ese gasto se parece a uno del último registro", "Lo registro otra vez como "
                    + "nuevo", "dime el número y el dato"));

            nadaEscrito();
        }

        private void hayLaPreguntaGuardada() {
            when(conversaciones.find(eq(USER_ID), any())).thenReturn(Mono.just(new AssistantConversation(
                    ((AssistantDecision.CrearMovimientos) altaDeDos()).movimientos(), PREGUNTA,
                    AHORA.minus(Duration.ofMinutes(1)))));
        }

        @Test
        void laRespuestaSiRegistraUnGrupoNuevo() {
            hayLaPreguntaGuardada();
            elModeloLee(altaDeDos(), altaDeDos());

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.CREATE_TRANSACTION));

            verify(grupos).save(eq(USER_ID), eq(WEB_CHAT), guardado.capture());
            assertThat(guardado.getValue().groupId()).isEqualTo(GRUPO_ID);
            verify(conversaciones).delete(USER_ID, WEB_CHAT);
        }

        @Test
        void laRespuestaConUnaCorreccionCorrigeYOlvidaLaConversacion() {
            hayLaPreguntaGuardada();
            elModeloLee(actua(List.of(corrige("2", null, "300000")), List.of(), List.of()),
                    altaDe(gasto("300000", "Efectivo", "Mercado", "el 2", null)));

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS));

            verify(modelo, times(2)).interpretar(eq(MENSAJE), contexto.capture());
            AssistantContext primera = contexto.getAllValues().getFirst();
            assertThat(primera.pendiente()).isNotNull();
            assertThat(primera.grupo()).hasSize(2);
            verify(conversaciones).delete(USER_ID, WEB_CHAT);
        }

        private void elModeloSoloConfirma(AssistantDecision.Seleccion confirmacion) {
            when(modelo.interpretar(eq(MENSAJE), any())).thenReturn(Mono.just(
                    actua(List.of(), List.of(confirmacion), List.of())));
        }

        private void seRegistraUnGrupoNuevoSinConfirmarElAnterior() {
            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.CREATE_TRANSACTION));

            ArgumentCaptor<List<NewMovement>> registrados = ArgumentCaptor.captor();
            verify(pendientes).register(eq(USER_ID), eq(WEB_CHAT), registrados.capture());
            assertThat(registrados.getValue()).hasSize(2);
            verify(correcciones, never()).apply(any(), any());
            verify(conversaciones).delete(USER_ID, WEB_CHAT);
            verify(grupos).save(eq(USER_ID), eq(WEB_CHAT), guardado.capture());
            assertThat(guardado.getValue().groupId()).isEqualTo(GRUPO_ID);
        }

        @Test
        void unaConfirmacionTrasLaPreguntaRegistraLosGastos() {
            hayLaPreguntaGuardada();
            elModeloSoloConfirma(new AssistantDecision.Seleccion(List.of(), List.of()));

            seRegistraUnGrupoNuevoSinConfirmarElAnterior();
        }

        @Test
        void unaConfirmacionDeUnNumeroTrasLaPreguntaTambienRegistra() {
            hayLaPreguntaGuardada();
            elModeloSoloConfirma(new AssistantDecision.Seleccion(List.of("1"), List.of()));

            seRegistraUnGrupoNuevoSinConfirmarElAnterior();
        }

        @Test
        void unaConfirmacionSinConversacionConfirmaComoSiempre() {
            elModeloSoloConfirma(new AssistantDecision.Seleccion(List.of(), List.of()));

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS));

            verify(correcciones).apply(eq(USER_ID), aplicados.capture());
            assertThat(aplicados.getValue().confirmar()).containsExactly(primero, segundo);
            verify(pendientes, never()).register(any(), any(), any());
        }

        @Test
        void unDescarteTrasLaPreguntaSigueSuCamino() {
            hayLaPreguntaGuardada();
            when(modelo.interpretar(eq(MENSAJE), any())).thenReturn(Mono.just(
                    actua(List.of(), List.of(), List.of(new AssistantDecision.Seleccion(List.of("1"), List.of())))));

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS));

            verify(correcciones).apply(eq(USER_ID), aplicados.capture());
            assertThat(aplicados.getValue().descartar()).containsExactly(primero);
            verify(pendientes, never()).register(any(), any(), any());
        }
    }

    /**
     * FIN-270: confirmar y descartar por numero los pendientes del ultimo grupo, solos o junto a una correccion. El caso
     * de uso resuelve los numeros antes de escribir; el puerto recibe ids en el orden del registro.
     */
    @Nested
    class ConfirmarYDescartar {

        private final UUID primero = UUID.fromString("30000000-0000-7000-8000-0000000000a1");
        private final UUID segundo = UUID.fromString("30000000-0000-7000-8000-0000000000a2");
        private final UUID tercero = UUID.fromString("30000000-0000-7000-8000-0000000000a3");

        private final ArgumentCaptor<GroupChanges> aplicados = ArgumentCaptor.forClass(GroupChanges.class);
        private final ArgumentCaptor<RememberedGroup> guardado = ArgumentCaptor.forClass(RememberedGroup.class);

        @BeforeEach
        void conTarjetas() {
            when(nombres.findActiveAccounts(USER_ID)).thenReturn(Flux.fromIterable(AsistenteMother.cuentasConTarjeta()));
            when(correcciones.apply(eq(USER_ID), any())).thenReturn(Mono.just(new GroupOutcome(List.of())));
        }

        private GroupPending pendiente(UUID id, String monto, String descripcion) {
            return new GroupPending(id, TransactionType.EXPENSE, new BigDecimal(monto), "COP", descripcion,
                    Instant.parse("2026-10-04T17:00:00Z"), "Visa", true, null, "Otros gastos", null);
        }

        private List<GroupPending> trio() {
            return List.of(pendiente(primero, "5000", "Cafe"), pendiente(segundo, "7000", "Pan"),
                    pendiente(tercero, "9000", "Jugo"));
        }

        private List<GroupPending> sinElPrimero() {
            return List.of(pendiente(segundo, "7000", "Pan"), pendiente(tercero, "9000", "Jugo"));
        }

        /** Lo que sigue pendiente antes de actuar y lo que vuelve a leerse despues. */
        private void hayGrupoDeHace(Duration hace, List<GroupPending> antes, List<GroupPending> despues) {
            when(grupos.find(USER_ID, WEB_CHAT)).thenReturn(Mono.just(
                    new RememberedGroup(GRUPO_ID, List.of(primero, segundo, tercero), AHORA.minus(hace))));
            when(grupos.pendientes(eq(USER_ID), any()))
                    .thenReturn(Flux.fromIterable(antes), Flux.fromIterable(despues));
        }

        private void hayGrupo(List<GroupPending> antes, List<GroupPending> despues) {
            hayGrupoDeHace(Duration.ofMinutes(1), antes, despues);
        }

        private static AssistantDecision.Seleccion numeros(String... numeros) {
            return new AssistantDecision.Seleccion(List.of(numeros), List.of());
        }

        private static AssistantDecision.Seleccion todos() {
            return new AssistantDecision.Seleccion(List.of(), List.of());
        }

        private static AssistantDecision.Seleccion todosMenos(String... excepto) {
            return new AssistantDecision.Seleccion(List.of(), List.of(excepto));
        }

        private void elModeloConfirma(AssistantDecision.Seleccion... confirmaciones) {
            elModeloDecide(new AssistantDecision.ActuarSobreElGrupo(List.of(), List.of(confirmaciones), List.of()));
        }

        private void elModeloDescarta(AssistantDecision.Seleccion... descartes) {
            elModeloDecide(new AssistantDecision.ActuarSobreElGrupo(List.of(), List.of(), List.of(descartes)));
        }

        private void respuesta(Consumer<AssistantReply> comprobacion) {
            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).assertNext(comprobacion).verifyComplete();
        }

        private GroupChanges seAplico() {
            verify(correcciones).apply(eq(USER_ID), aplicados.capture());
            return aplicados.getValue();
        }

        private void aclaraSinEscribir(String... contiene) {
            respuesta(r -> esAclaracion(r, contiene));
            verify(correcciones, never()).apply(any(), any());
        }

        private static List<Integer> numerosDe(AssistantReply r) {
            return r.group().transactions().stream().map(CreatedMovement::number).toList();
        }

        @Test
        void confirmarDosDeTresLlevaSusIdsEnElOrdenDelRegistroYDiceQueSiguePendienteElOtro() {
            hayGrupo(trio(), List.of(pendiente(segundo, "7000", "Pan")));
            elModeloConfirma(numeros("3", "1"));

            respuesta(r -> {
                assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS);
                assertThat(r.message()).isEqualTo("Guardé los movimientos 1, 3. Siguen pendientes: 2.");
                assertThat(r.group().id()).isEqualTo(GRUPO_ID);
                assertThat(numerosDe(r)).containsExactly(2);
            });

            assertThat(seAplico()).isEqualTo(new GroupChanges(List.of(), List.of(), List.of(primero, tercero)));
        }

        @Test
        void todosMenosUnoConfirmaLosDemas() {
            hayGrupo(trio(), List.of(pendiente(segundo, "7000", "Pan")));
            elModeloConfirma(todosMenos("2"));

            respuesta(r -> assertThat(numerosDe(r)).containsExactly(2));

            assertThat(seAplico().confirmar()).containsExactly(primero, tercero);
        }

        @Test
        void unNumeroDeExceptoQueNoEstaPendienteNoEsError() {
            hayGrupo(sinElPrimero(), List.of());
            elModeloConfirma(todosMenos("1"));

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS));

            assertThat(seAplico().confirmar()).containsExactly(segundo, tercero);
        }

        @Test
        void descartarUnoLlevaSuIdAlPuertoYDiceQueSiguenLosOtros() {
            hayGrupo(trio(), List.of(pendiente(primero, "5000", "Cafe"), pendiente(tercero, "9000", "Jugo")));
            elModeloDescarta(numeros("2"));

            respuesta(r -> {
                assertThat(r.message()).isEqualTo("Descarté el movimiento 2. Siguen pendientes: 1, 3.");
                assertThat(numerosDe(r)).containsExactly(1, 3);
            });

            assertThat(seAplico()).isEqualTo(new GroupChanges(List.of(), List.of(segundo), List.of()));
        }

        @Test
        void descartarVariosDiceLosNumeros() {
            hayGrupo(trio(), List.of(pendiente(tercero, "9000", "Jugo")));
            elModeloDescarta(numeros("1", "2"));

            respuesta(r -> assertThat(r.message()).isEqualTo("Descarté los movimientos 1, 2. Siguen pendientes: 3."));
        }

        @Test
        void confirmarTodoDejaLaListaVaciaDiceQueNoQuedaNadaYOlvidaElGrupo() {
            hayGrupo(trio(), List.of());
            elModeloConfirma(todos());

            respuesta(r -> {
                assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS);
                assertThat(r.message()).isEqualTo(
                        "Guardé los movimientos 1, 2, 3. No queda nada pendiente de este registro.");
                assertThat(r.group().transactions()).isEmpty();
            });

            assertThat(seAplico().confirmar()).containsExactly(primero, segundo, tercero);
            verify(grupos).delete(USER_ID, WEB_CHAT);
            verify(grupos, never()).save(any(), any(), any());
        }

        @Test
        void descartarTodoDiceQueNoQuedaNada() {
            hayGrupo(trio(), List.of());
            elModeloDescarta(todos());

            respuesta(r -> assertThat(r.message()).isEqualTo(
                    "Descarté los movimientos 1, 2, 3. No queda nada pendiente de este registro."));

            assertThat(seAplico().descartar()).containsExactly(primero, segundo, tercero);
        }

        @Test
        void unoQueElCoreNoConfirmaSigueEnLaListaYElMensajeDiceSuMotivoSinPuntoDoble() {
            hayGrupo(trio(), List.of(pendiente(tercero, "9000", "Jugo")));
            elModeloConfirma(todos());
            when(correcciones.apply(eq(USER_ID), any())).thenReturn(Mono.just(new GroupOutcome(List.of(
                    new FailedConfirmation(tercero, List.of(DomainError.of(ErrorCodes.VALIDATION_ERROR.getCode(),
                            "error.cuotas.tarjeta-sin-dias", "[2].plannedInstallmentCount")))))));

            respuesta(r -> {
                assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS);
                assertThat(r.message()).isEqualTo("Guardé los movimientos 1, 2. No pude guardar el movimiento 3: "
                        + "La tarjeta necesita dia de corte y dia de pago para calcular las cuotas. "
                        + "Siguen pendientes: 3.");
                assertThat(numerosDe(r)).containsExactly(3);
            });
        }

        @Test
        void sinGuardarNingunoLaRespuestaSigueSiendoLaListaConLosMotivosUnidos() {
            hayGrupo(trio(), trio());
            elModeloConfirma(numeros("1"));
            when(correcciones.apply(eq(USER_ID), any())).thenReturn(Mono.just(new GroupOutcome(List.of(
                    new FailedConfirmation(primero, List.of(
                            DomainError.of(ErrorCodes.INSUFFICIENT_FUNDS.getCode(), "error.saldo.insuficiente",
                                    "[0].amount", "Visa", "-1.000", "COP"),
                            DomainError.of(ErrorCodes.INVALID_STATE.getCode(), "error.aprobacion.categoria-borrada",
                                    "[0].categoryId")))))));

            respuesta(r -> {
                assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS);
                assertThat(r.message()).isEqualTo("No pude guardar el movimiento 1: Saldo insuficiente en Visa: "
                        + "quedaría en -1.000 COP; La categoria esta borrada. Siguen pendientes: 1, 2, 3.");
                assertThat(numerosDe(r)).containsExactly(1, 2, 3);
            });
        }

        @Test
        void corregirYConfirmarElMismoNumeroEmpiezaElMensajePorLaCorreccion() {
            hayGrupo(trio(), List.of(pendiente(primero, "5000", "Cafe"), pendiente(tercero, "9000", "Jugo")));
            elModeloDecide(new AssistantDecision.ActuarSobreElGrupo(List.of(
                    new AssistantDecision.CorregirMovimiento("2", null, null, "Mercado", null, null, null, null)),
                    List.of(numeros("2")), List.of()));

            respuesta(r -> assertThat(r.message()).isEqualTo(
                    "Corregí el movimiento 2. Guardé el movimiento 2. Siguen pendientes: 1, 3."));

            assertThat(seAplico()).isEqualTo(new GroupChanges(List.of(
                    new PendingCorrection(segundo, null, MERCADO_ID, null, null, null, null)), List.of(),
                    List.of(segundo)));
        }

        @Test
        void unaCorreccionQueNoSePuedeResolverImpideConfirmar() {
            hayGrupo(trio(), trio());
            elModeloDecide(new AssistantDecision.ActuarSobreElGrupo(List.of(
                    new AssistantDecision.CorregirMovimiento("2", null, null, "Joyas", null, null, null, null)),
                    List.of(todos()), List.of()));

            aclaraSinEscribir("Movimiento 2:");
        }

        @Test
        void confirmarUnoYDescartarOtroLosSeparaPorAccion() {
            hayGrupo(trio(), List.of(pendiente(tercero, "9000", "Jugo")));
            elModeloDecide(new AssistantDecision.ActuarSobreElGrupo(List.of(), List.of(numeros("1")),
                    List.of(numeros("2"))));

            respuesta(r -> {
                assertThat(r.message()).isEqualTo("Descarté el movimiento 2. Guardé el movimiento 1. "
                        + "Siguen pendientes: 3.");
                assertThat(numerosDe(r)).containsExactly(3);
            });

            assertThat(seAplico()).isEqualTo(new GroupChanges(List.of(), List.of(segundo), List.of(primero)));
        }

        @Test
        void variasLlamadasDeLaMismaFuncionSeUnenSinRepetir() {
            hayGrupo(trio(), List.of(pendiente(segundo, "7000", "Pan")));
            elModeloConfirma(numeros("3"), numeros("1", "3"));

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS));

            assertThat(seAplico().confirmar()).containsExactly(primero, tercero);
        }

        @Test
        void unNumeroQueYaNoEstaPendientePideAclararConLosQueSiguen() {
            hayGrupo(sinElPrimero(), sinElPrimero());
            elModeloConfirma(numeros("1", "2"));

            aclaraSinEscribir("El movimiento 1 no está pendiente en el último registro. Siguen pendientes: 2, 3.");
        }

        @Test
        void unNumeroQueNoExistePideAclarar() {
            hayGrupo(trio(), trio());
            elModeloDescarta(numeros("5"));

            aclaraSinEscribir("El movimiento 5 no está pendiente en el último registro. Siguen pendientes: 1, 2, 3.");
        }

        @Test
        void unNumeroIlegiblePideLosNumeros() {
            hayGrupo(trio(), trio());
            elModeloConfirma(numeros("dos"));

            aclaraSinEscribir("Dime los números de los movimientos. Siguen pendientes: 1, 2, 3.");
        }

        @Test
        void elMismoNumeroParaConfirmarYDescartarPideAclarar() {
            hayGrupo(trio(), trio());
            elModeloDecide(new AssistantDecision.ActuarSobreElGrupo(List.of(), List.of(numeros("2")),
                    List.of(numeros("2"))));

            aclaraSinEscribir("El movimiento 2 no puede descartarse y a la vez corregirse o confirmarse.");
        }

        @Test
        void elMismoNumeroParaCorregirYDescartarPideAclararSinEscribir() {
            hayGrupo(trio(), trio());
            elModeloDecide(new AssistantDecision.ActuarSobreElGrupo(List.of(
                    new AssistantDecision.CorregirMovimiento("2", null, null, "Mercado", null, null, null, null)),
                    List.of(), List.of(numeros("2"))));

            aclaraSinEscribir("El movimiento 2 no puede descartarse y a la vez corregirse o confirmarse.");
        }

        @Test
        void corregirUnNumeroYDescartarOtroNoChocan() {
            hayGrupo(trio(), List.of(pendiente(primero, "5000", "Cafe"), pendiente(tercero, "9000", "Jugo")));
            elModeloDecide(new AssistantDecision.ActuarSobreElGrupo(List.of(
                    new AssistantDecision.CorregirMovimiento("1", null, null, "Mercado", null, null, null, null)),
                    List.of(), List.of(numeros("2"))));

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS));
            assertThat(seAplico().descartar()).containsExactly(segundo);
        }

        @Test
        void unNumeroEscritoComoDecimalEnteroValeComoEseNumero() {
            hayGrupo(trio(), List.of(pendiente(primero, "5000", "Cafe"), pendiente(tercero, "9000", "Jugo")));
            elModeloConfirma(numeros("2.0"));

            respuesta(r -> assertThat(r.intent()).isEqualTo(AssistantIntent.UPDATE_TRANSACTIONS));
            assertThat(seAplico().confirmar()).containsExactly(segundo);
        }

        @Test
        void unNumeroConDecimalesPideCualDeLosNumeros() {
            hayGrupo(trio(), trio());
            elModeloConfirma(numeros("2.5"));

            aclaraSinEscribir("Dime los números de los movimientos. Siguen pendientes: 1, 2, 3.");
        }

        @Test
        void unaSeleccionQueNoDejaNingunoPideAclararConLosQueSiguen() {
            hayGrupo(trio(), trio());
            elModeloConfirma(todosMenos("1", "2", "3"));

            aclaraSinEscribir("Con eso no queda ningún movimiento por confirmar ni descartar. "
                    + "Siguen pendientes: 1, 2, 3.");
        }

        @Test
        void sinCorreccionesNiSeleccionesPideDecirQueCambiar() {
            hayGrupo(trio(), trio());
            elModeloDecide(new AssistantDecision.ActuarSobreElGrupo(List.of(), List.of(), List.of()));

            aclaraSinEscribir("Dime qué cambiar");
        }

        @Test
        void sinGrupoRecordadoDiceQueEstanEnPendientesDeLaWeb() {
            elModeloConfirma(todos());

            aclaraSinEscribir("No tengo movimientos recientes por confirmar o descartar. "
                    + "Los encuentras en Pendientes de la web.");

            verify(grupos, never()).save(any(), any(), any());
            verify(grupos, never()).delete(any(), any());
            verify(conversaciones).delete(USER_ID, WEB_CHAT);
        }

        @Test
        void sinGrupoYConUnaCorreccionDiceQueNoHayQueCorregir() {
            elModeloDecide(new AssistantDecision.ActuarSobreElGrupo(List.of(
                    new AssistantDecision.CorregirMovimiento("1", null, null, "Mercado", null, null, null, null)),
                    List.of(todos()), List.of()));

            aclaraSinEscribir("No tengo movimientos recientes que corregir.");
        }

        @Test
        void unDescarteQueElCoreRechazaPideVolverAIntentarlo() {
            hayGrupo(trio(), trio());
            elModeloDescarta(numeros("2"));
            when(correcciones.apply(eq(USER_ID), any())).thenReturn(Mono.error(new DescarteRechazadoException(
                    new DomainException(ErrorCategory.NOT_FOUND, List.of(DomainError.of(
                            ErrorCodes.NOT_FOUND.getCode(), "error.movimiento.no-encontrado", "ids"))))));

            respuesta(r -> esAclaracion(r, "Uno de los movimientos cambió mientras respondía y no hice nada. "
                    + "Vuelve a intentarlo."));

            verify(grupos).save(eq(USER_ID), eq(WEB_CHAT), any());
        }

        @Test
        void unErrorQueNoEsUnRechazoSaleTalCual() {
            hayGrupo(trio(), trio());
            elModeloConfirma(todos());
            IllegalStateException roto = new IllegalStateException("roto");
            when(correcciones.apply(eq(USER_ID), any())).thenReturn(Mono.error(roto));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).verifyErrorMatches(e -> e == roto);
        }

        @Test
        void confirmarUnaParteRenuevaElPlazoDelGrupo() {
            hayGrupoDeHace(Duration.ofMinutes(8), trio(), sinElPrimero());
            elModeloConfirma(numeros("1"));

            respuesta(r -> assertThat(numerosDe(r)).containsExactly(2, 3));

            verify(grupos).save(eq(USER_ID), eq(WEB_CHAT), guardado.capture());
            assertThat(guardado.getValue().actualizado()).isEqualTo(AHORA);
            assertThat(guardado.getValue().groupId()).isEqualTo(GRUPO_ID);
        }
    }

    /** FIN-236: las fechas y los montos del message siguen el dateFormat y el numberFormat guardados, no el idioma. */
    @Nested
    class Formatos {

        @BeforeEach
        void lecturas() {
            when(reportes.findBaseCurrency(USER_ID)).thenReturn(Mono.just("COP"));
            when(reportes.findMovements(eq(USER_ID), any(), eq(AHORA), anyInt())).thenReturn(Flux.just(
                    unMovimiento(TransactionType.INCOME, "100", "400000"),
                    unMovimiento(TransactionType.EXPENSE, "10", "40000")));
            when(saldos.findSums(eq(USER_ID), any(), any())).thenReturn(Mono.just(AsistenteMother.sumas()));
            when(saldos.findAccounts(USER_ID)).thenReturn(Flux.just(AsistenteMother.saldoDeEfectivo()));
        }

        private void elMessage(AssistantChannel canal, Consumer<String> comprobacion) {
            StepVerifier.create(useCase().atender(USER_ID, canal, MENSAJE).map(AssistantReply::message))
                    .assertNext(comprobacion)
                    .verifyComplete();
        }

        @ParameterizedTest
        @CsvSource({"dmy,01/10/2026,31/10/2026", "mdy,10/01/2026,10/31/2026", "iso,2026-10-01,2026-10-31",
                "dmy-text,01/oct/2026,31/oct/2026"})
        void elSaldoNombraElRangoEnElDateFormat(String formato, String desde, String hasta) {
            elUsuarioTiene("es", DateFormat.of(formato), NumberFormat.DOT_COMMA);
            elModeloDecide(new AssistantDecision.ConsultarSaldo("2026-10-01", "2026-10-31"));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> {
                        assertThat(r.message()).startsWith("Del " + desde + " al " + hasta + ": ingresos");
                        assertThat(r.balance().from()).isEqualTo(LocalDate.of(2026, 10, 1));
                        assertThat(r.balance().to()).isEqualTo(LocalDate.of(2026, 10, 31));
                    })
                    .verifyComplete();
        }

        @ParameterizedTest
        @CsvSource({"dmy,01/10/2026,31/10/2026", "mdy,10/01/2026,10/31/2026", "iso,2026-10-01,2026-10-31",
                "dmy-text,01/oct/2026,31/oct/2026"})
        void losMovimientosNombranElRangoEnElDateFormat(String formato, String desde, String hasta) {
            elUsuarioTiene("es", DateFormat.of(formato), NumberFormat.DOT_COMMA);
            elModeloDecide(new AssistantDecision.ConsultarMovimientos("2026-10-01", "2026-10-31", null, null, null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> {
                        assertThat(r.message()).startsWith("Del " + desde + " al " + hasta + ": 2 movimientos");
                        assertThat(r.report().from()).isEqualTo(LocalDate.of(2026, 10, 1));
                        assertThat(r.report().to()).isEqualTo(LocalDate.of(2026, 10, 31));
                    })
                    .verifyComplete();
        }

        @Test
        void dmyTextEnEspanolEscribeElMesSinPunto() {
            elUsuarioTiene("es", DateFormat.DMY_TEXT, NumberFormat.DOT_COMMA);
            elModeloDecide(new AssistantDecision.ConsultarSaldo("2026-11-02", "2026-11-03"));

            elMessage(WEB_CHAT, m -> assertThat(m).startsWith("Del 02/nov/2026 al 03/nov/2026:"));
        }

        @Test
        void dmyTextEnInglesEscribeElMesConMayuscula() {
            elUsuarioTiene("en", DateFormat.DMY_TEXT, NumberFormat.COMMA_DOT);
            elModeloDecide(new AssistantDecision.ConsultarSaldo("2026-11-02", "2026-11-03"));

            elMessage(WEB_CHAT, m -> assertThat(m).startsWith("From 02/Nov/2026 to 03/Nov/2026:"));
        }

        @Test
        void septiembreEnEspanolNoLlevaPunto() {
            elUsuarioTiene("es", DateFormat.DMY_TEXT, NumberFormat.DOT_COMMA);
            elModeloDecide(new AssistantDecision.ConsultarSaldo("2026-09-01", "2026-09-30"));

            elMessage(WEB_CHAT, m -> assertThat(m).startsWith("Del 01/sept/2026 al 30/sept/2026:"));
        }

        @Test
        void elNumberFormatNoSigueAlIdioma() {
            elUsuarioTiene("en", DateFormat.DMY, NumberFormat.DOT_COMMA);
            elModeloDecide(gasto("20000.5", "Efectivo", "Mercado", "almuerzo", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> {
                        assertThat(r.message()).isEqualTo(
                                "I registered an expense of 20.000,5 COP in Efectivo (Mercado). Confirm or discard it.");
                        assertThat(r.group().transactions().getFirst().amount()).isEqualByComparingTo("20000.5");
                    })
                    .verifyComplete();
        }

        @Test
        void unUsuarioEnEspanolConCommaDotVeElMontoConComaDeMiles() {
            elUsuarioTiene("es", DateFormat.DMY, NumberFormat.COMMA_DOT);
            elModeloDecide(gasto("20000.5", "Efectivo", "Mercado", "almuerzo", null));

            elMessage(WEB_CHAT, m -> assertThat(m).isEqualTo(
                    "Registre un gasto de 20,000.5 COP en Efectivo (Mercado). Confirmalo o descartalo."));
        }

        @Test
        void unRangoInvertidoNombraLasFechasEnElDateFormat() {
            elUsuarioTiene("es", DateFormat.DMY_TEXT, NumberFormat.DOT_COMMA);
            elModeloDecide(new AssistantDecision.ConsultarSaldo("2026-11-03", "2026-11-02"));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> esAclaracion(r, "La fecha inicial (03/nov/2026) es posterior a la fecha final "
                            + "(02/nov/2026)."))
                    .verifyComplete();
            verifyNoInteractions(series, saldos);
        }

        @Test
        void porTelegramLaRespuestaSigueLosMismosFormatos() {
            elUsuarioTiene("es", DateFormat.DMY_TEXT, NumberFormat.COMMA_DOT);
            elModeloDecide(new AssistantDecision.ConsultarSaldo("2026-11-02", "2026-11-03"));

            elMessage(AssistantChannel.TELEGRAM, m -> assertThat(m).isEqualTo("Del 02/nov/2026 al 03/nov/2026: "
                    + "ingresos 3,000,000 COP, gastos 1,200,000 COP, neto 1,800,000 COP. Desde siempre, neto 1,500,000 COP."));
        }
    }

    /** FIN-200: el message sigue el idioma guardado del usuario; lo demas de la respuesta no cambia. */
    @Nested
    class EnIngles {

        private static final String CUENTAS = "Your accounts: Efectivo, Ahorros, Ahorros USD.";

        @BeforeEach
        void ingles() {
            elUsuarioTiene("en", DateFormat.DMY, NumberFormat.COMMA_DOT);
            when(reportes.findBaseCurrency(USER_ID)).thenReturn(Mono.just("COP"));
            when(reportes.findMovements(eq(USER_ID), any(), eq(AHORA), anyInt())).thenReturn(Flux.just(
                    unMovimiento(TransactionType.INCOME, "100", "400000"),
                    unMovimiento(TransactionType.EXPENSE, "10", "40000"),
                    unMovimiento(TransactionType.TRANSFER, "5", "20000")));
            when(saldos.findSums(eq(USER_ID), any(), any())).thenReturn(Mono.just(AsistenteMother.sumas()));
            when(saldos.findAccounts(USER_ID)).thenReturn(Flux.just(AsistenteMother.saldoDeEfectivo()));
        }

        private void respuesta(AssistantChannel canal, String intent, String message) {
            StepVerifier.create(useCase().atender(USER_ID, canal, MENSAJE))
                    .assertNext(r -> {
                        assertThat(r.intent()).hasToString(intent);
                        assertThat(r.message()).isEqualTo(message);
                    })
                    .verifyComplete();
        }

        @Test
        void confirmarYDescartarSeRespondenEnIngles() {
            UUID uno = UUID.fromString("30000000-0000-7000-8000-0000000000a1");
            UUID dos = UUID.fromString("30000000-0000-7000-8000-0000000000a2");
            UUID tres = UUID.fromString("30000000-0000-7000-8000-0000000000a3");
            when(grupos.find(USER_ID, WEB_CHAT)).thenReturn(Mono.just(
                    new RememberedGroup(GRUPO_ID, List.of(uno, dos, tres), AHORA.minus(Duration.ofMinutes(1)))));
            GroupPending pendiente = new GroupPending(tres, TransactionType.EXPENSE, new BigDecimal("9000"), "COP",
                    "Jugo", Instant.parse("2026-10-04T17:00:00Z"), "Efectivo", false, null, "Otros gastos", null);
            GroupPending otro = new GroupPending(uno, TransactionType.EXPENSE, new BigDecimal("5000"), "COP", "Cafe",
                    Instant.parse("2026-10-04T17:00:00Z"), "Efectivo", false, null, "Otros gastos", null);
            GroupPending medio = new GroupPending(dos, TransactionType.EXPENSE, new BigDecimal("7000"), "COP", "Pan",
                    Instant.parse("2026-10-04T17:00:00Z"), "Efectivo", false, null, "Otros gastos", null);
            when(grupos.pendientes(eq(USER_ID), any()))
                    .thenReturn(Flux.just(otro, medio, pendiente), Flux.just(pendiente));
            when(correcciones.apply(eq(USER_ID), any())).thenReturn(Mono.just(new GroupOutcome(List.of())));
            elModeloDecide(new AssistantDecision.ActuarSobreElGrupo(List.of(),
                    List.of(new AssistantDecision.Seleccion(List.of("1"), List.of())),
                    List.of(new AssistantDecision.Seleccion(List.of("2"), List.of()))));

            respuesta(WEB_CHAT, "UPDATE_TRANSACTIONS",
                    "I discarded entry 2. I saved entry 1. Still pending: 3.");
        }

        @Test
        void corregirYDescartarElMismoNumeroSeAclaraEnIngles() {
            UUID uno = UUID.fromString("30000000-0000-7000-8000-0000000000a1");
            UUID dos = UUID.fromString("30000000-0000-7000-8000-0000000000a2");
            when(grupos.find(USER_ID, WEB_CHAT)).thenReturn(Mono.just(
                    new RememberedGroup(GRUPO_ID, List.of(uno, dos), AHORA.minus(Duration.ofMinutes(1)))));
            GroupPending primero = new GroupPending(uno, TransactionType.EXPENSE, new BigDecimal("5000"), "COP", "Cafe",
                    Instant.parse("2026-10-04T17:00:00Z"), "Efectivo", false, null, "Otros gastos", null);
            GroupPending segundo = new GroupPending(dos, TransactionType.EXPENSE, new BigDecimal("7000"), "COP", "Pan",
                    Instant.parse("2026-10-04T17:00:00Z"), "Efectivo", false, null, "Otros gastos", null);
            when(grupos.pendientes(eq(USER_ID), any())).thenReturn(Flux.just(primero, segundo));
            elModeloDecide(new AssistantDecision.ActuarSobreElGrupo(List.of(
                    new AssistantDecision.CorregirMovimiento("2", null, null, "Mercado", null, null, null, null)),
                    List.of(), List.of(new AssistantDecision.Seleccion(List.of("2"), List.of()))));

            respuesta(WEB_CHAT, "NEEDS_CLARIFICATION", "Entry 2 cannot be discarded and also corrected or saved.");
        }

        @Test
        void sinGrupoParaConfirmarPideLaWebEnIngles() {
            elModeloDecide(new AssistantDecision.ActuarSobreElGrupo(List.of(),
                    List.of(new AssistantDecision.Seleccion(List.of(), List.of())), List.of()));

            respuesta(WEB_CHAT, "NEEDS_CLARIFICATION",
                    "I have no recent entries to save or discard. You can find them in Pending on the web.");
        }

        @Test
        void registraEnIngles() {
            elModeloDecide(gasto("20000.5", "Efectivo", "Mercado", "almuerzo", null));

            respuesta(WEB_CHAT, "CREATE_TRANSACTION",
                    "I registered an expense of 20,000.5 COP in Efectivo (Mercado). Confirm or discard it.");
        }

        @Test
        void registraVariosEnIngles() {
            elModeloDecide(gasto("20000.5", "Efectivo", "Mercado", "almuerzo", null),
                    new AssistantDecision.CrearMovimiento("INCOME", "50000", "Ahorros", null, "Salario", "Bono", null),
                    new AssistantDecision.CrearMovimiento("TRANSFER", "1000", "Efectivo", "Ahorros", null, "Paso", null));

            respuesta(WEB_CHAT, "CREATE_TRANSACTION", "I registered 3 transactions: an expense of 20,000.5 COP in "
                    + "Efectivo (Mercado); an income of 50,000 COP in Ahorros (Salario); a transfer of 1,000 COP "
                    + "from Efectivo to Ahorros. Confirm or discard them.");
        }

        @Test
        void pideLaCuentaEnIngles() {
            elModeloDecide(gastoDicho("Efectivo", null));

            respuesta(WEB_CHAT, "NEEDS_CLARIFICATION", "Missing the account. " + CUENTAS);
        }

        @Test
        void elSegundoDeDosEnIngles() {
            elModeloDecide(gasto("20000", "Efectivo", "Mercado", "Almuerzo", null),
                    gasto("15000", "Bancolombia", "Mercado", "Taxi", null));

            respuesta(WEB_CHAT, "NEEDS_CLARIFICATION",
                    "Transaction 2: I could not find the account \"Bancolombia\". " + CUENTAS);
        }

        @Test
        void consultaMovimientosEnIngles() {
            elModeloDecide(new AssistantDecision.ConsultarMovimientos("2026-10-01", "2026-10-08", null, null, null));

            respuesta(WEB_CHAT, "LIST_TRANSACTIONS", "From 01/10/2026 to 08/10/2026: 3 transactions. Income 400,000 "
                    + "COP, expenses 40,000 COP, net 360,000 COP.");
        }

        @Test
        void consultaElSaldoEnIngles() {
            elModeloDecide(new AssistantDecision.ConsultarSaldo(null, null));

            respuesta(WEB_CHAT, "GET_BALANCE", "From 01/10/2026 to 31/10/2026: income 3,000,000 COP, expenses "
                    + "1,200,000 COP, net 1,800,000 COP. All time, net 1,500,000 COP.");
        }

        @Test
        void noSoportadoEnIngles() {
            elModeloDecide(new AssistantDecision.SinFuncion());

            respuesta(WEB_CHAT, "UNSUPPORTED", "I can only record an expense, an income or a transfer, and look up "
                    + "your transactions or your balance.");
        }

        @Test
        void loQueRechazaElAltaEnIngles() {
            when(pendientes.register(eq(USER_ID), any(), any()))
                    .thenReturn(Mono.error(new DomainException(ErrorCategory.INVALID_INPUT, List.of(DomainError.of(
                            ErrorCodes.VALIDATION_ERROR.getCode(), "error.cuenta.desactivada", "[0].accountId")))));
            elModeloDecide(gasto("20000", "Ahorros USD", "Mercado", "Almuerzo", null));

            respuesta(WEB_CHAT, "NEEDS_CLARIFICATION",
                    "I could not complete what you asked: The account is deactivated.");
        }

        @Test
        void fechasInvertidasEnIngles() {
            elModeloDecide(new AssistantDecision.ConsultarMovimientos("2026-10-08", "2026-10-01", null, null, null));

            respuesta(WEB_CHAT, "NEEDS_CLARIFICATION", "The start date (08/10/2026) is after the end date (01/10/2026).");
            verifyNoInteractions(series, reportes);
        }

        @Test
        void elOtrosDelReciboEnIngles() {
            elModeloDecide(producto("4000", "1", "10000", null), producto("5000", "1", "10000", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE)).expectNextCount(1).verifyComplete();

            assertThat(registrados()).extracting(NewMovement::description, NewMovement::amount)
                    .containsExactly(tuple("Producto 4000", new BigDecimal("4000")),
                            tuple("Producto 5000", new BigDecimal("5000")), tuple("Other", new BigDecimal("1000")));
        }

        @Test
        void laDescripcionNoSeTraduce() {
            elModeloDecide(gasto("20000", "Efectivo", "Mercado", "almuerzo", null));

            StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                    .assertNext(r -> {
                        assertThat(r.group().transactions()).extracting(CreatedMovement::description)
                                .containsExactly("almuerzo");
                        assertThat(r.message()).startsWith("I registered an expense of 20,000 COP");
                    })
                    .verifyComplete();

            assertThat(registrados()).extracting(NewMovement::description).containsExactly("almuerzo");
        }

        @Test
        void laAclaracionPorTelegramEnIngles() {
            elModeloDecide(gastoDicho("Efectivo", null));

            respuesta(AssistantChannel.TELEGRAM, "NEEDS_CLARIFICATION", "Missing the account. " + CUENTAS);
        }

        /** El usuario cambia de idioma con una aclaracion en espanol guardada: el alta sale en ingles. */
        @Test
        void completaLaAclaracionTrasCambiarDeIdioma() {
            AssistantConversation pendiente = new AssistantConversation(
                    List.of(gasto("20000", null, "Mercado", "Almuerzo", null)), "Falta la cuenta.", AHORA.minusSeconds(60));
            when(conversaciones.find(USER_ID, WEB_CHAT)).thenReturn(Mono.just(pendiente));
            elModeloDecide(gasto("20000", "Efectivo", "Mercado", "Almuerzo", null));

            respuesta(WEB_CHAT, "CREATE_TRANSACTION",
                    "I registered an expense of 20,000 COP in Efectivo (Mercado). Confirm or discard it.");

            verify(modelo).interpretar(eq(MENSAJE), contexto.capture());
            assertThat(contexto.getValue().pendiente()).isEqualTo(pendiente);
        }

        /** FIN-215: los textos de las aclaraciones que nadie probaba en ingles. */
        @Test
        void ambasFechasEnIngles() {
            elModeloDecide(new AssistantDecision.ConsultarMovimientos("2026-10-01", null, null, null, null));

            respuesta(WEB_CHAT, "NEEDS_CLARIFICATION", "Give both dates of the range, or neither for the current month.");
        }

        @Test
        void diaInvalidoEnIngles() {
            elModeloDecide(gasto("20000", "Efectivo", "Mercado", "Almuerzo", "ayer"));

            respuesta(WEB_CHAT, "NEEDS_CLARIFICATION", "The date \"ayer\" is not a valid day: use YYYY-MM-DD.");
        }

        @Test
        void faltaElTipoEnIngles() {
            elModeloDecide(new AssistantDecision.CrearMovimiento(null, "20000", "Efectivo", null, "Mercado", "Almuerzo",
                    null));

            respuesta(WEB_CHAT, "NEEDS_CLARIFICATION",
                    "The transaction type is missing: an expense, an income or a transfer.");
        }

        @Test
        void tipoDesconocidoEnIngles() {
            elModeloDecide(new AssistantDecision.CrearMovimiento("PRESTAMO", "20000", "Efectivo", null, "Mercado",
                    "Almuerzo", null));

            respuesta(WEB_CHAT, "NEEDS_CLARIFICATION",
                    "I did not understand the transaction type: it can be an expense, an income or a transfer.");
        }

        @Test
        void montoInvalidoEnIngles() {
            elModeloDecide(gasto("0", "Efectivo", "Mercado", "Almuerzo", null));

            respuesta(WEB_CHAT, "NEEDS_CLARIFICATION",
                    "The amount must be a number greater than zero, with up to 4 decimals.");
        }

        @Test
        void descripcionInvalidaEnIngles() {
            elModeloDecide(gasto("20000", "Efectivo", "Mercado", "x".repeat(256), null));

            respuesta(WEB_CHAT, "NEEDS_CLARIFICATION",
                    "The description is required and can have up to 255 characters.");
        }

        @Test
        void variasCuentasEnIngles() {
            elModeloDecide(gastoDicho("Ahorros USD", "usd ahorros"));

            respuesta(WEB_CHAT, "NEEDS_CLARIFICATION",
                    "There are several options for the account \"usd ahorros\"; use the full name. " + CUENTAS);
        }

        @Test
        void cuentaDestinoEnIngles() {
            elModeloDecide(new AssistantDecision.CrearMovimiento("TRANSFER", "100000", "Efectivo", "Ahorros", null,
                    "Ahorro", null, null, null, null, "efectivo", "nequi"));

            respuesta(WEB_CHAT, "NEEDS_CLARIFICATION",
                    "I could not find the destination account \"nequi\". " + CUENTAS);
        }

        @Test
        void categoriaDelFiltroEnIngles() {
            elModeloDecide(new AssistantDecision.ConsultarMovimientos(null, null, null, "Viajes", null));

            respuesta(WEB_CHAT, "NEEDS_CLARIFICATION", "I could not find the category \"Viajes\". Your categories: "
                    + "Mercado, Salario, Reintegros, Otros gastos, Otros ingresos.");
        }

        @Test
        void categoriaDeGastoEnIngles() {
            elModeloDecide(gasto("20000", "Efectivo", "Salario", "Almuerzo", null));

            respuesta(WEB_CHAT, "NEEDS_CLARIFICATION", "I could not find the category \"Salario\". Your expense "
                    + "categories: Mercado, Reintegros, Otros gastos.");
        }

        @Test
        void categoriaDeIngresoEnIngles() {
            elModeloDecide(new AssistantDecision.CrearMovimiento("INCOME", "50000", "Ahorros", null, "Mercado", "Bono",
                    null));

            respuesta(WEB_CHAT, "NEEDS_CLARIFICATION", "I could not find the category \"Mercado\". Your income "
                    + "categories: Salario, Reintegros, Otros ingresos.");
        }
    }

    /** FIN-200: el monto sigue el formato del idioma y lo que dijo el usuario no se traduce. */
    @Test
    void montoEnEspanol() {
        elModeloDecide(gasto("20000.5", "Efectivo", "Mercado", "almuerzo", null));

        StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                .assertNext(r -> assertThat(r.message())
                        .isEqualTo("Registre un gasto de 20.000,5 COP en Efectivo (Mercado). Confirmalo o descartalo."))
                .verifyComplete();
    }

    @Test
    void mensajeEnInglesDeUnUsuarioEnEspanol() {
        elModeloDecide(gasto("20000", "Efectivo", "Mercado", "lunch", null));

        StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT, MENSAJE))
                .assertNext(r -> {
                    assertThat(r.message()).startsWith("Registre un gasto de 20.000 COP");
                    assertThat(r.group().transactions()).extracting(CreatedMovement::description)
                            .containsExactly("lunch");
                })
                .verifyComplete();
    }

    @Test
    void sinFuncionNoEsSoportadoYNoTocaNada() {
        elModeloDecide(new AssistantDecision.SinFuncion());

        StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE))
                .assertNext(r -> {
                    assertThat(r.intent()).isEqualTo(AssistantIntent.UNSUPPORTED);
                    assertThat(r.message()).contains("movimiento", "saldo");
                    assertThat(r.group()).isNull();
                    assertThat(r.report()).isNull();
                    assertThat(r.balance()).isNull();
                })
                .verifyComplete();
        verifyNoInteractions(pendientes, series, reportes, saldos);
    }

    @Test
    void unaFallaDelModeloSalePorElErrorDelPuerto() {
        DomainException caido = new DomainException(ErrorCategory.UPSTREAM_FAILURE, ErrorCodes.EXTERNAL_SERVICE_ERROR,
                "No disponible", "server");
        when(modelo.interpretar(any(), any())).thenReturn(Mono.error(caido));

        StepVerifier.create(useCase().atender(USER_ID, WEB_CHAT,MENSAJE)).verifyErrorMatches(e -> e == caido);
        verifyNoInteractions(pendientes, series, reportes, saldos);
    }
}
