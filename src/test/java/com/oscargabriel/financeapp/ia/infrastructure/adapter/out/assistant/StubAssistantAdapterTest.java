package com.oscargabriel.financeapp.ia.infrastructure.adapter.out.assistant;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.ia.domain.model.AssistantContext;
import com.oscargabriel.financeapp.ia.domain.model.AssistantConversation;
import com.oscargabriel.financeapp.ia.domain.model.AssistantDecision;
import com.oscargabriel.financeapp.ia.domain.model.AssistantFile;
import com.oscargabriel.financeapp.ia.domain.model.AssistantFileType;
import com.oscargabriel.financeapp.ia.domain.model.AssistantMessage;
import com.oscargabriel.financeapp.ia.domain.port.out.AssistantModelPort;

import reactor.test.StepVerifier;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class StubAssistantAdapterTest {

    private static final AssistantContext CONTEXTO = new AssistantContext(LocalDate.of(2026, 10, 8), List.of(),
            List.of(), List.of(), null, List.of());

    private static final AssistantContext CON_GRUPO = new AssistantContext(LocalDate.of(2026, 10, 8), List.of(),
            List.of(), List.of(), null, List.of(new AssistantContext.PendienteDelGrupo(1, "EXPENSE", "5000", "COP",
                    "Efectivo", null, "Mercado", "Cafe", LocalDate.of(2026, 10, 7), null)));

    private final StubAssistantAdapter stub = new StubAssistantAdapter(JsonMapper.builder().build());

    @Test
    void entiendeUnaFuncionConSusArgumentos() {
        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto("""
                        crear_movimiento {"tipo":"EXPENSE","monto":20000,"cuenta":"nequi","cuenta_dicha":"nequi","categoria":"mercado",
                        "descripcion":"Mercado"}"""), CONTEXTO))
                .expectNext(new AssistantDecision.CrearMovimientos(List.of(new AssistantDecision.CrearMovimiento(
                        "EXPENSE", "20000", "nequi", null, "mercado", "Mercado", null))))
                .verifyComplete();
    }

    /** FIN-160: lo que el usuario dijo viaja aparte de la cuenta de la lista. */
    @Test
    void leeLoQueDijoElUsuarioDeLaCuentaYLaCuentaDestino() {
        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto("""
                        crear_movimiento {"tipo":"TRANSFER","monto":20000,"cuenta":"Efectivo","cuenta_dicha":"el efectivo",
                        "cuenta_destino":"Ahorros","cuenta_destino_dicha":"ahorros"}"""), CONTEXTO))
                .expectNext(new AssistantDecision.CrearMovimientos(List.of(new AssistantDecision.CrearMovimiento(
                        "TRANSFER", "20000", "Efectivo", "Ahorros", null, null, null, null, null, null,
                        "el efectivo", "ahorros"))))
                .verifyComplete();
    }

    /** FIN-267: cuotas viaja como texto, igual que el monto. */
    @Test
    void leeLasCuotasDelGasto() {
        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto("""
                        crear_movimiento {"tipo":"EXPENSE","monto":30000,"cuenta":"Visa","cuenta_dicha":"Visa","cuotas":3}"""),
                        CONTEXTO))
                .expectNext(new AssistantDecision.CrearMovimientos(List.of(new AssistantDecision.CrearMovimiento(
                        "EXPENSE", "30000", "Visa", null, null, null, null, null, null, null, "Visa", null, "3"))))
                .verifyComplete();
    }

    @Test
    void completarConservaLasCuotasDelMovimientoPendiente() {
        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto("completar {\"cuenta\":\"Visa\",\"cuenta_dicha\":\"Visa\"}"),
                        conPendiente(new AssistantDecision.CrearMovimiento("EXPENSE", "20000", "Efectivo", null,
                                "mercado", "Libro", null, null, null, null, "Efectivo", null, "3"))))
                .expectNext(new AssistantDecision.CrearMovimientos(List.of(new AssistantDecision.CrearMovimiento(
                        "EXPENSE", "20000", "Visa", null, "mercado", "Libro", null, null, null, null, "Visa", null,
                        "3"))))
                .verifyComplete();
    }

    @Test
    void sinLoQueDijoElUsuarioLlegaNull() {
        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto("""
                        crear_movimiento {"tipo":"EXPENSE","monto":20000,"cuenta":"Efectivo","categoria":"mercado"}"""),
                        CONTEXTO))
                .expectNext(new AssistantDecision.CrearMovimientos(List.of(new AssistantDecision.CrearMovimiento(
                        "EXPENSE", "20000", "Efectivo", null, "mercado", null, null, null, null, null, null, null))))
                .verifyComplete();
    }

    /** FIN-58: una llamada por linea, como Gemini devuelve varias partes functionCall. */
    @Test
    void entiendeVariasLlamadasUnaPorLinea() {
        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto("""
                        crear_movimiento {"tipo":"EXPENSE","monto":20000,"cuenta":"nequi","cuenta_dicha":"nequi","categoria":"mercado",
                        "descripcion":"Almuerzo"}
                        crear_movimiento {"tipo":"EXPENSE","monto":15000,"cuenta":"nequi","cuenta_dicha":"nequi","descripcion":"Taxi"}
                        consultar_saldo"""), CONTEXTO))
                .expectNext(new AssistantDecision.CrearMovimientos(List.of(
                        new AssistantDecision.CrearMovimiento("EXPENSE", "20000", "nequi", null, "mercado", "Almuerzo",
                                null),
                        new AssistantDecision.CrearMovimiento("EXPENSE", "15000", "nequi", null, null, "Taxi", null))))
                .verifyComplete();
    }

    /** FIN-269: corregir_movimiento viaja con los mismos campos que declara funciones.json, una llamada por linea. */
    @Test
    void entiendeLaLineaCorregirMovimiento() {
        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto("""
                        corregir_movimiento {"numero":1,"categoria":"Mercado"}
                        corregir_movimiento {"numero":2,"cuenta":"Visa","cuenta_dicha":"Visa","monto":5000,
                        "descripcion":"Pan","fecha":"2026-10-07","cuotas":3}
                        corregir_movimiento {"cuotas":3}"""), CONTEXTO))
                .expectNext(new AssistantDecision.ActuarSobreElGrupo(List.of(
                        new AssistantDecision.CorregirMovimiento("1", null, null, "Mercado", null, null, null, null),
                        new AssistantDecision.CorregirMovimiento("2", "Visa", "Visa", null, "5000", "Pan",
                                "2026-10-07", "3"),
                        new AssistantDecision.CorregirMovimiento(null, null, null, null, null, null, null, "3")),
                        List.of(), List.of()))
                .verifyComplete();
    }

    /** FIN-274: la linea --- sin grupo --- separa la respuesta con grupo en el contexto de la respuesta sin grupo. */
    @Test
    void laLineaSinGrupoElijeLaRespuestaSegunElGrupoDelContexto() {
        String texto = """
                corregir_movimiento {"numero":1,"categoria":"Mercado"}
                --- sin grupo ---
                crear_movimiento {"tipo":"EXPENSE","monto":20000,"cuenta":"nequi","cuenta_dicha":"nequi","categoria":"mercado"}""";

        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto(texto), CON_GRUPO))
                .expectNext(new AssistantDecision.ActuarSobreElGrupo(List.of(
                        new AssistantDecision.CorregirMovimiento("1", null, null, "Mercado", null, null, null, null)),
                        List.of(), List.of()))
                .verifyComplete();
        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto(texto), CONTEXTO))
                .expectNext(new AssistantDecision.CrearMovimientos(List.of(new AssistantDecision.CrearMovimiento(
                        "EXPENSE", "20000", "nequi", null, "mercado", null, null))))
                .verifyComplete();
    }

    @Test
    void sinLaLineaSinGrupoResponderLoMismoConYSinGrupo() {
        String texto = "crear_movimiento {\"tipo\":\"EXPENSE\",\"monto\":20000,\"cuenta\":\"nequi\",\"cuenta_dicha\":\"nequi\"}";
        var esperada = new AssistantDecision.CrearMovimientos(List.of(new AssistantDecision.CrearMovimiento(
                "EXPENSE", "20000", "nequi", null, null, null, null)));

        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto(texto), CON_GRUPO))
                .expectNext(esperada).verifyComplete();
        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto(texto), CONTEXTO))
                .expectNext(esperada).verifyComplete();
    }

    /** FIN-270: confirmar_movimientos con numeros y descartar_movimientos con excepto. */
    @Test
    void entiendeConfirmarYDescartarMovimientos() {
        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto(
                "confirmar_movimientos {\"numeros\":[1,3]}"), CONTEXTO))
                .expectNext(new AssistantDecision.ActuarSobreElGrupo(List.of(),
                        List.of(new AssistantDecision.Seleccion(List.of("1", "3"), List.of())), List.of()))
                .verifyComplete();
        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto(
                "descartar_movimientos {\"excepto\":[2]}"), CONTEXTO))
                .expectNext(new AssistantDecision.ActuarSobreElGrupo(List.of(), List.of(),
                        List.of(new AssistantDecision.Seleccion(List.of(), List.of("2")))))
                .verifyComplete();
    }

    @Test
    void unNumeroSueltoCuentaComoListaDeUno() {
        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto(
                "confirmar_movimientos {\"numeros\":2}"), CONTEXTO))
                .expectNext(new AssistantDecision.ActuarSobreElGrupo(List.of(),
                        List.of(new AssistantDecision.Seleccion(List.of("2"), List.of())), List.of()))
                .verifyComplete();
    }

    @Test
    void unNullEnElArregloDeNumerosSeSalta() {
        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto(
                "confirmar_movimientos {\"numeros\":[1,null]}"), CONTEXTO))
                .expectNext(new AssistantDecision.ActuarSobreElGrupo(List.of(),
                        List.of(new AssistantDecision.Seleccion(List.of("1"), List.of())), List.of()))
                .verifyComplete();
    }

    @Test
    void confirmarSinArgumentosEsTodosLosPendientes() {
        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto("confirmar_movimientos {}"), CONTEXTO))
                .expectNext(new AssistantDecision.ActuarSobreElGrupo(List.of(),
                        List.of(new AssistantDecision.Seleccion(List.of(), List.of())), List.of()))
                .verifyComplete();
    }

    @Test
    void unaCorreccionYUnaConfirmacionDanUnaSolaDecision() {
        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto("""
                        corregir_movimiento {"numero":2,"categoria":"Mercado"}
                        confirmar_movimientos {}"""), CONTEXTO))
                .expectNext(new AssistantDecision.ActuarSobreElGrupo(List.of(
                        new AssistantDecision.CorregirMovimiento("2", null, null, "Mercado", null, null, null, null)),
                        List.of(new AssistantDecision.Seleccion(List.of(), List.of())), List.of()))
                .verifyComplete();
    }

    @Test
    void conCrearMovimientoYConfirmarMovimientosGanaElAlta() {
        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto("""
                        confirmar_movimientos {}
                        crear_movimiento {"tipo":"EXPENSE","monto":20000,"cuenta":"nequi","cuenta_dicha":"nequi","categoria":"mercado",
                        "descripcion":"Almuerzo"}"""), CONTEXTO))
                .expectNext(new AssistantDecision.CrearMovimientos(List.of(new AssistantDecision.CrearMovimiento(
                        "EXPENSE", "20000", "nequi", null, "mercado", "Almuerzo", null))))
                .verifyComplete();
    }

    @Test
    void conCrearMovimientoYCorregirMovimientoGanaElAlta() {
        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto("""
                        corregir_movimiento {"numero":1,"categoria":"mercado"}
                        crear_movimiento {"tipo":"EXPENSE","monto":20000,"cuenta":"nequi","cuenta_dicha":"nequi","categoria":"mercado",
                        "descripcion":"Almuerzo"}"""), CONTEXTO))
                .expectNext(new AssistantDecision.CrearMovimientos(List.of(new AssistantDecision.CrearMovimiento(
                        "EXPENSE", "20000", "nequi", null, "mercado", "Almuerzo", null))))
                .verifyComplete();
    }

    @Test
    void entiendeUnaFuncionSinArgumentos() {
        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto("  consultar_saldo  "), CONTEXTO))
                .expectNext(new AssistantDecision.ConsultarSaldo(null, null))
                .verifyComplete();
    }

    @Test
    void cualquierOtroTextoEsSinFuncion() {
        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto("cuentame un chiste"), CONTEXTO))
                .expectNext(new AssistantDecision.SinFuncion())
                .verifyComplete();
    }

    /** FIN-57: el stub no mira el archivo; sin texto no hay funcion, como Gemini ante algo que no entiende. */
    @Test
    void unArchivoSinTextoEsSinFuncion() {
        AssistantFile recibo = new AssistantFile(AssistantFileType.JPEG,
                new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x01});

        StepVerifier.create(stub.interpretar(new AssistantMessage(null, List.of(recibo)), CONTEXTO))
                .expectNext(new AssistantDecision.SinFuncion())
                .verifyComplete();
    }

    @Test
    void conArchivoInterpretaSoloElTexto() {
        AssistantFile recibo = new AssistantFile(AssistantFileType.JPEG,
                new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x01});

        StepVerifier.create(stub.interpretar(new AssistantMessage("consultar_saldo", List.of(recibo)), CONTEXTO))
                .expectNext(new AssistantDecision.ConsultarSaldo(null, null))
                .verifyComplete();
    }

    /** FIN-136: completar simula lo que Gemini hace con la aclaracion pendiente de la instruccion. */
    private static AssistantContext conPendiente(AssistantDecision.CrearMovimiento... movimientos) {
        return new AssistantContext(CONTEXTO.hoy(), List.of(), List.of(), List.of(), new AssistantConversation(
                List.of(movimientos), "Falta la cuenta.", Instant.parse("2026-10-08T15:00:00Z")), List.of());
    }

    @Test
    void completarLeDaLaCuentaAlMovimientoPendiente() {
        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto("completar {\"cuenta\":\"Efectivo\",\"cuenta_dicha\":\"Efectivo\"}"),
                        conPendiente(new AssistantDecision.CrearMovimiento("EXPENSE", "20000", null, null, "mercado",
                                "Almuerzo", null))))
                .expectNext(new AssistantDecision.CrearMovimientos(List.of(new AssistantDecision.CrearMovimiento(
                        "EXPENSE", "20000", "Efectivo", null, "mercado", "Almuerzo", null))))
                .verifyComplete();
    }

    @Test
    void completarLeDaLaCuentaATodosLosMovimientosPendientes() {
        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto("completar {\"cuenta\":\"Efectivo\",\"cuenta_dicha\":\"Efectivo\"}"),
                        conPendiente(
                                new AssistantDecision.CrearMovimiento("EXPENSE", "20000", null, null, null, "Almuerzo",
                                        null),
                                new AssistantDecision.CrearMovimiento("EXPENSE", "15000", "", null, null, "Taxi",
                                        "2026-10-07"))))
                .expectNext(new AssistantDecision.CrearMovimientos(List.of(
                        new AssistantDecision.CrearMovimiento("EXPENSE", "20000", "Efectivo", null, null, "Almuerzo",
                                null),
                        new AssistantDecision.CrearMovimiento("EXPENSE", "15000", "Efectivo", null, null, "Taxi",
                                "2026-10-07"))))
                .verifyComplete();
    }

    @Test
    void completarSobrescribeLosCamposQueYaTenia() {
        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto("""
                        completar {"cuenta":"Ahorros","cuenta_dicha":"Ahorros","cuenta_destino":"Nequi","cuenta_destino_dicha":"Nequi","monto":30000}"""),
                        conPendiente(new AssistantDecision.CrearMovimiento("TRANSFER", "20000", "Bancolombia",
                                "Efectivo", null, null, null))))
                .expectNext(new AssistantDecision.CrearMovimientos(List.of(new AssistantDecision.CrearMovimiento(
                        "TRANSFER", "30000", "Ahorros", "Nequi", null, null, null))))
                .verifyComplete();
    }

    @Test
    void completarSinArgumentosRepiteLosMovimientosPendientes() {
        AssistantDecision.CrearMovimiento almuerzo = new AssistantDecision.CrearMovimiento("EXPENSE", "20000", null,
                null, null, "Almuerzo", null);

        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto(" completar "), conPendiente(almuerzo)))
                .expectNext(new AssistantDecision.CrearMovimientos(List.of(almuerzo)))
                .verifyComplete();
    }

    /** FIN-137: el «Otros» se recalcula al completar, asi que los datos del recibo tienen que sobrevivir. */
    @Test
    void completarConservaLosDatosDelRecibo() {
        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto("completar {\"cuenta\":\"Efectivo\",\"cuenta_dicha\":\"Efectivo\"}"),
                        conPendiente(new AssistantDecision.CrearMovimiento("EXPENSE", "28000", null, null, "mercado",
                                "Bandeja paisa", null, "1", "38500", "mercado"))))
                .expectNext(new AssistantDecision.CrearMovimientos(List.of(new AssistantDecision.CrearMovimiento(
                        "EXPENSE", "28000", "Efectivo", null, "mercado", "Bandeja paisa", null, "1", "38500",
                        "mercado"))))
                .verifyComplete();
    }

    @Test
    void completarSinAclaracionPendienteEsSinFuncion() {
        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto("completar {\"cuenta\":\"Efectivo\",\"cuenta_dicha\":\"Efectivo\"}"),
                        CONTEXTO))
                .expectNext(new AssistantDecision.SinFuncion())
                .verifyComplete();
    }

    /** Igual que un cuerpo ilegible de Gemini: Bruno puede ejercer el 502 sin Google. */
    @Test
    void argumentosQueNoSonJsonSonUn502() {
        StepVerifier.create(stub.interpretar(AssistantMessage.deTexto("crear_movimiento {no es json"), CONTEXTO))
                .verifyErrorSatisfies(error -> assertThat(error).isInstanceOfSatisfying(DomainException.class,
                        bre -> {
                            assertThat(bre.getCategory()).isEqualTo(ErrorCategory.UPSTREAM_FAILURE);
                            assertThat(bre.getErrors().getFirst().clave()).isEqualTo("error.asistente.no-disponible");
                        }));
    }

    /** El conversor de Boot, que en la app lee "20s" como Duration y el runner no trae. */
    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withInitializer(ctx -> ctx.getBeanFactory()
                    .setConversionService(ApplicationConversionService.getSharedInstance()))
            .withUserConfiguration(StubAssistantAdapter.class, GeminiAssistantAdapter.class)
            .withBean(ObjectMapper.class, () -> JsonMapper.builder().build())
            .withPropertyValues("asistente.gemini.api-key=clave", "asistente.gemini.model=modelo",
                    "asistente.gemini.base-url=http://localhost:65535", "asistente.gemini.timeout=1s",
                    "asistente.gemini.timeout-intento=1s");

    @Test
    void fueraDeProdElProveedorStubUsaElStub() {
        contexto.withPropertyValues("spring.profiles.active=local", "asistente.proveedor=stub")
                .run(ctx -> assertThat(ctx).getBean(AssistantModelPort.class).isInstanceOf(StubAssistantAdapter.class));
    }

    /** En Cloud Run no hay stub aunque alguien ponga la variable: sin adapter, el contexto no arranca. */
    @Test
    void enProdElProveedorStubNoDejaNingunAdapter() {
        contexto.withPropertyValues("spring.profiles.active=prod", "asistente.proveedor=stub")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(AssistantModelPort.class));
    }

    @Test
    void elProveedorGeminiUsaGemini() {
        contexto.withPropertyValues("spring.profiles.active=prod", "asistente.proveedor=gemini")
                .run(ctx -> assertThat(ctx).getBean(AssistantModelPort.class)
                        .isInstanceOf(GeminiAssistantAdapter.class));
    }
}
