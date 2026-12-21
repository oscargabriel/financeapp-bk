package com.oscargabriel.financeapp.ia.application.usecase;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.text.Normalizer;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.port.out.TextoTraducidoPort;
import com.oscargabriel.financeapp.ia.application.config.ConversacionProperties;
import com.oscargabriel.financeapp.ia.domain.exceptions.CorreccionRechazadaException;
import com.oscargabriel.financeapp.ia.domain.exceptions.DescarteRechazadoException;
import com.oscargabriel.financeapp.ia.domain.model.AssistantBalance;
import com.oscargabriel.financeapp.ia.domain.model.AssistantChannel;
import com.oscargabriel.financeapp.ia.domain.model.AssistantContext;
import com.oscargabriel.financeapp.ia.domain.model.AssistantConversation;
import com.oscargabriel.financeapp.ia.domain.model.AssistantContext.CategoriaConAmbito;
import com.oscargabriel.financeapp.ia.domain.model.AssistantContext.PendienteDelGrupo;
import com.oscargabriel.financeapp.ia.domain.model.FailedConfirmation;
import com.oscargabriel.financeapp.ia.domain.model.GroupChanges;
import com.oscargabriel.financeapp.ia.domain.model.GroupOutcome;
import com.oscargabriel.financeapp.ia.domain.model.GroupPending;
import com.oscargabriel.financeapp.ia.domain.model.RememberedGroup;
import com.oscargabriel.financeapp.ia.domain.model.AssistantDecision;
import com.oscargabriel.financeapp.ia.domain.model.AssistantMessage;
import com.oscargabriel.financeapp.ia.domain.model.AssistantReply;
import com.oscargabriel.financeapp.ia.domain.model.AssistantReport;
import com.oscargabriel.financeapp.ia.domain.model.CategoryScope;
import com.oscargabriel.financeapp.ia.domain.model.CreatedGroup;
import com.oscargabriel.financeapp.ia.domain.model.CreatedMovement;
import com.oscargabriel.financeapp.ia.domain.model.NewMovement;
import com.oscargabriel.financeapp.ia.domain.model.PendingCorrection;
import com.oscargabriel.financeapp.ia.domain.model.PreferenciasDelUsuario;
import com.oscargabriel.financeapp.ia.domain.model.RegisteredMovement;
import com.oscargabriel.financeapp.ia.domain.model.ReportFilter;
import com.oscargabriel.financeapp.ia.domain.model.TransactionType;
import com.oscargabriel.financeapp.ia.domain.model.UserAccount;
import com.oscargabriel.financeapp.ia.domain.model.UserCategory;
import com.oscargabriel.financeapp.ia.domain.port.in.AssistantPort;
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

import lombok.AllArgsConstructor;
import reactor.core.publisher.Mono;

/**
 * Pasa el mensaje al modelo y ejecuta lo que decida (design.md de FA-77). Un archivo no cambia nada aqui: va al
 * modelo con el texto, y lo que decide se resuelve igual (FIN-57). El modelo solo aporta
 * nombres y valores: el usuario sale del token, los nombres se resuelven entre los suyos y el formato
 * se valida aqui, porque el modelo no pasa por ningun DTO. Lo que no se pueda resolver se le pide
 * aclarar, sin crear ni consultar nada.
 *
 * Lee con consultas propias y registra por el core (design.md de FA-148): el alta y la puesta al dia
 * de las series viven alla, y las lecturas copian las reglas de /reports.
 */
@Service
@AllArgsConstructor
public class AssistantUseCase implements AssistantPort {

    private static final int MAX_DESCRIPCION = 255;
    private static final int MAX_DECIMALES = 4;
    private static final int MAX_ENTEROS = 13;
    private static final int MAX_CUOTAS = 48;
    private static final int MAX_MOVIMIENTOS_POR_TURNO = 25;
    private static final int MAX_FILAS_CONSULTA = 500;
    private static final String SUJETO_CUENTA = "asistente.sujeto.cuenta";
    private static final String SIN_CAMBIOS = "asistente.correccion.sin-cambios";
    private static final String DEMASIADOS_MOVIMIENTOS = "asistente.demasiados-movimientos";

    private final AssistantModelPort modelo;
    private final NamesQueryPort nombres;
    private final PreferenciasQueryPort preferencias;
    private final PendingMovementPort pendientes;
    private final GroupChangesPort cambios;
    private final SeriesCatchUpPort series;
    private final ReportQueryPort reportes;
    private final BalanceQueryPort saldos;
    private final ConversationPort conversaciones;
    private final RememberedGroupPort grupos;
    private final Clock clock;
    private final ConversacionProperties conversacion;
    private final TextoTraducidoPort textos;
    private final CupoDeMensajes cupo;

    @Override
    public Mono<AssistantReply> atender(UUID userId, AssistantChannel canal, AssistantMessage mensaje) {
        return Mono.defer(() -> {
            cupo.admitir(userId);
            return procesar(userId, canal, mensaje);
        });
    }

    private Mono<AssistantReply> procesar(UUID userId, AssistantChannel canal, AssistantMessage mensaje) {
        return Mono.zip(nombres.findActiveAccounts(userId).collectList(),
                        nombres.findLiveCategories(userId).collectList(),
                        vigente(userId, canal),
                        preferencias.find(userId).defaultIfEmpty(PreferenciasDelUsuario.POR_DEFECTO),
                        grupoVigente(userId, canal))
                .flatMap(t -> {
                    PreferenciasDelUsuario prefs = t.getT4();
                    Locale idioma = prefs.idioma();
                    DelUsuario suyo = new DelUsuario(t.getT1(), t.getT2(), textos, idioma);
                    // Una foto o un audio no reciben el grupo, que no se toca por eso (design.md de FIN-269, decision 4).
                    List<CreatedMovement> paraElModelo = mensaje.archivos().isEmpty()
                            ? t.getT5().map(GrupoVigente::pendientes).orElse(List.of())
                            : List.of();
                    AssistantConversation aclaracionPendiente = t.getT3().orElse(null);
                    Mono<AssistantDecision> sinElGrupo = paraElModelo.isEmpty() ? Mono.empty()
                            : Mono.defer(() -> modelo.interpretar(mensaje, suyo.contexto(LocalDate.now(clock),
                                    aclaracionPendiente, List.of(), clock.getZone())));
                    // La lectura que verifica el registro repetido (FIN-277) va sin el grupo y sin la aclaracion
                    // pendiente, y su falla no cambia la respuesta: solo verifica.
                    Mono<AssistantDecision> lecturaDelRepetido = paraElModelo.isEmpty() ? Mono.empty()
                            : Mono.defer(() -> modelo.interpretar(mensaje, suyo.contexto(LocalDate.now(clock), null,
                                            List.of(), clock.getZone())))
                                    .onErrorResume(DomainException.class, e -> Mono.empty());
                    return modelo.interpretar(mensaje, suyo.contexto(LocalDate.now(clock), aclaracionPendiente,
                                    paraElModelo, clock.getZone()))
                            .map(decision -> comoSiLaRespuestaFueraSi(decision, aclaracionPendiente, t.getT5()))
                            .flatMap(decision -> atendidaOPregunta(userId, canal, decision, suyo, prefs, t.getT5(),
                                            lecturaDelRepetido)
                                    .flatMap(a -> a.reinterpretable()
                                            ? sinElGrupo
                                                    .filter(AssistantDecision.CrearMovimientos.class::isInstance)
                                                    .flatMap(alta -> atendida(userId, canal, alta, suyo, prefs, t.getT5()))
                                                    .defaultIfEmpty(a)
                                            : Mono.just(a)))
                            .flatMap(a -> recordar(userId, canal, a, t.getT5())
                                    .thenReturn(a.respuesta()));
                });
    }

    /**
     * Con la pregunta del registro repetido pendiente (aclaracion y grupo a la vez), el modelo lee el «si, registralos»
     * como una confirmacion del grupo; se toma como el alta de la aclaracion (design.md de FIN-277, decision 4).
     */
    private static AssistantDecision comoSiLaRespuestaFueraSi(AssistantDecision decision,
            AssistantConversation aclaracionPendiente, Optional<GrupoVigente> grupo) {
        if (aclaracionPendiente != null && grupo.isPresent()
                && decision instanceof AssistantDecision.ActuarSobreElGrupo actuar && actuar.correcciones().isEmpty()
                && actuar.descartes().isEmpty() && !actuar.confirmaciones().isEmpty()) {
            return new AssistantDecision.CrearMovimientos(aclaracionPendiente.movimientos());
        }
        return decision;
    }

    /**
     * La decision que produjo la respuesta, que es la que recuerda {@code recordar} (design.md de FIN-274, decision 4),
     * si la respuesta es la aclaracion de una correccion que no cambia nada, y si es la pregunta del registro repetido
     * (FIN-277), que guarda la conversacion sin olvidar el grupo.
     */
    private record Atendida(AssistantDecision decision, AssistantReply respuesta, boolean sinCambios,
            boolean repetido, boolean sinRecordar) {

        Atendida(AssistantDecision decision, AssistantReply respuesta, boolean sinCambios) {
            this(decision, respuesta, sinCambios, false, false);
        }

        /**
         * El modelo leyo el mensaje como una correccion de la lista que no cambia nada y la decision no trae descartes
         * ni confirmaciones: se lee otra vez sin el grupo, una sola vez (FIN-274). El modelo lee el registro repetido
         * como correccion y la unica salida es dejarlo sin la lista.
         */
        boolean reinterpretable() {
            return sinCambios && decision instanceof AssistantDecision.ActuarSobreElGrupo actuar
                    && actuar.descartes().isEmpty() && actuar.confirmaciones().isEmpty();
        }
    }

    /** Ejecuta la decision y traduce sus aclaraciones y rechazos de validacion en una respuesta. */
    private Mono<Atendida> atendida(UUID userId, AssistantChannel canal, AssistantDecision decision, DelUsuario suyo,
            PreferenciasDelUsuario prefs, Optional<GrupoVigente> grupo) {
        Locale idioma = prefs.idioma();
        return ejecutar(userId, canal, decision, suyo, prefs, grupo)
                .map(respuesta -> new Atendida(decision, respuesta, false))
                .onErrorResume(Aclaracion.class, a -> Mono.just(new Atendida(decision,
                        AssistantReply.aclaracion(a.texto(textos, idioma)), a.esSinCambios(), false, a.sinRecordar())))
                .onErrorResume(AssistantUseCase::esDeValidacion, e -> Mono.just(new Atendida(decision,
                        AssistantReply.aclaracion(descripciones(e, idioma)), false)));
    }

    /**
     * El modelo lee el registro repetido como una correccion que cambia algo y ninguna forma de la llamada lo separa de
     * una correccion real (design.md de FIN-277, decision 2): con correcciones que cambian algo se lee otra vez sin el
     * grupo, y si entonces registra gastos que coinciden con los del grupo, se pregunta sin escribir nada. Si no, se
     * atiende la decision original.
     */
    private Mono<Atendida> atendidaOPregunta(UUID userId, AssistantChannel canal, AssistantDecision decision,
            DelUsuario suyo, PreferenciasDelUsuario prefs, Optional<GrupoVigente> grupo,
            Mono<AssistantDecision> lecturaDelRepetido) {
        Mono<Atendida> comoSiempre = Mono.defer(() -> atendida(userId, canal, decision, suyo, prefs, grupo));
        if (grupo.isEmpty() || !(decision instanceof AssistantDecision.ActuarSobreElGrupo actuar)
                || actuar.correcciones().isEmpty()) {
            return comoSiempre;
        }
        return Mono.fromCallable(() -> cambiaAlgo(actuar, grupo.get(), suyo))
                .onErrorReturn(e -> e instanceof Aclaracion || esDeValidacion(e), false)
                .flatMap(cambia -> cambia ? lecturaDelRepetido : Mono.<AssistantDecision>empty())
                .ofType(AssistantDecision.CrearMovimientos.class)
                .filter(alta -> coincideConElGrupo(alta, grupo.get()))
                .map(alta -> new Atendida(alta, AssistantReply.aclaracion(textos.texto("asistente.repetido.pregunta",
                        List.of(alta.movimientos().size()), prefs.idioma())), false, true, false))
                .switchIfEmpty(comoSiempre);
    }

    /**
     * Si alguna correccion cambia un dato del grupo, sin escribir: reusa {@code resolver}, que quita lo igual. Es falso
     * si {@code actuar} respondera SIN_CAMBIOS para la decision (una llamada sin campos): ahi decide el camino de FIN-274.
     * Cualquier otra aclaracion o rechazo se propaga.
     */
    private boolean cambiaAlgo(AssistantDecision.ActuarSobreElGrupo decision, GrupoVigente grupo, DelUsuario suyo) {
        boolean cambia = false;
        for (AssistantDecision.CorregirMovimiento llamada : decision.correcciones()) {
            try {
                cambia |= !resolver(llamada, grupo, suyo).isEmpty();
            } catch (Aclaracion a) {
                if (a.esSinCambios()) {
                    return false;
                }
                throw a;
            }
        }
        return cambia;
    }

    /**
     * Si cada gasto del alta tiene la descripcion de algun pendiente del grupo, comparada sin tildes, sin mayusculas y con
     * los espacios colapsados (design.md de FIN-277, decision 2). Un gasto sin descripcion no coincide.
     */
    private static boolean coincideConElGrupo(AssistantDecision.CrearMovimientos alta, GrupoVigente grupo) {
        Set<String> delGrupo = grupo.pendientes().stream()
                .map(p -> normalizada(p.description()))
                .collect(Collectors.toSet());
        return !alta.movimientos().isEmpty() && alta.movimientos().stream()
                .allMatch(m -> m.descripcion() != null && delGrupo.contains(normalizada(m.descripcion())));
    }

    private static String normalizada(String descripcion) {
        return Normalizer.normalize(descripcion == null ? "" : descripcion, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ")
                .strip();
    }

    /** La conversacion del canal, si no vencio (design.md de FIN-136, decision 5). */
    private Mono<Optional<AssistantConversation>> vigente(UUID userId, AssistantChannel canal) {
        return conversaciones.find(userId, canal)
                .filter(c -> c.actualizada().plus(conversacion.vence()).isAfter(clock.instant()))
                .map(Optional::of)
                .defaultIfEmpty(Optional.empty());
    }

    /**
     * El ultimo grupo del canal con sus pendientes numerados por su posicion en el registro (design.md de FIN-269,
     * decisiones 1 y 5). Vacio si vencio con el mismo plazo de la conversacion o si ya no queda ninguno; no borra al leer.
     */
    private Mono<Optional<GrupoVigente>> grupoVigente(UUID userId, AssistantChannel canal) {
        return grupos.find(userId, canal)
                .filter(g -> g.actualizado().plus(conversacion.vence()).isAfter(clock.instant()))
                .flatMap(g -> grupos.pendientes(userId, g.transactionIds()).collectList()
                        .map(lista -> new GrupoVigente(g, numerados(g, lista), gastosDeTarjeta(lista))))
                .filter(g -> !g.pendientes().isEmpty())
                .map(Optional::of)
                .defaultIfEmpty(Optional.empty());
    }

    /** Los que siguen pendientes, con el numero de su posicion en el registro (desde 1); los que no vuelven se saltan. */
    private static List<CreatedMovement> numerados(RememberedGroup grupo, List<GroupPending> pendientes) {
        return numerados(grupo, pendientes, Function.identity());
    }

    private static List<CreatedMovement> numerados(RememberedGroup grupo, List<GroupPending> pendientes,
            Function<BigDecimal, BigDecimal> monto) {
        Map<UUID, GroupPending> porId = pendientes.stream()
                .collect(Collectors.toMap(GroupPending::id, Function.identity(), (a, b) -> a));
        return IntStream.range(0, grupo.transactionIds().size())
                .filter(i -> porId.containsKey(grupo.transactionIds().get(i)))
                .mapToObj(i -> {
                    GroupPending p = porId.get(grupo.transactionIds().get(i));
                    return new CreatedMovement(i + 1, p.id(), p.type(), "PENDING", monto.apply(p.amount()), p.currencyCode(),
                            p.description(), p.occurredAt(), p.account(), p.destinationAccount(), p.category(),
                            p.plannedInstallmentCount());
                })
                .toList();
    }

    /**
     * El monto leido de la base trae la escala de la columna (7900.0000); el del registro sale como lo dijo el modelo
     * (7900). En la respuesta de una correccion, sin los ceros finales los dos salen igual, y sin notacion cientifica.
     */
    private static BigDecimal sinCerosDeSobra(BigDecimal monto) {
        BigDecimal limpio = monto.stripTrailingZeros();
        return limpio.scale() < 0 ? limpio.setScale(0) : limpio;
    }

    /** Los gastos pendientes cuya cuenta es una tarjeta de credito: a los unicos que van unas cuotas sin numero. */
    private static Set<UUID> gastosDeTarjeta(List<GroupPending> pendientes) {
        return pendientes.stream()
                .filter(p -> p.tarjeta() && p.type() == TransactionType.EXPENSE)
                .map(GroupPending::id)
                .collect(Collectors.toSet());
    }

    /**
     * Lo que se recuerda tras la respuesta (design.md de FIN-269, decision 5): la aclaracion de un alta guarda la
     * conversacion y olvida el grupo; un alta registrada guarda el grupo nuevo; una correccion, una confirmacion o un
     * descarte, con grupo, renuevan su plazo (o lo olvidan si ya no le queda nada; FIN-270); una consulta o un mensaje
     * sin funcion no tocan el grupo. La conversacion se olvida siempre que no hay aclaracion de un alta. La pregunta del
     * registro repetido (FIN-277) es la aclaracion de un alta que, en vez de olvidar el grupo, renueva su plazo.
     */
    private Mono<Void> recordar(UUID userId, AssistantChannel canal, Atendida atendida, Optional<GrupoVigente> grupo) {
        AssistantDecision decision = atendida.decision();
        AssistantReply respuesta = atendida.respuesta();
        if (decision instanceof AssistantDecision.ActuarSobreElGrupo && grupo.isPresent()) {
            RememberedGroup recordado = grupo.get().recordado();
            boolean sinPendientes = respuesta.intent() == AssistantReply.AssistantIntent.UPDATE_TRANSACTIONS
                    && respuesta.group().transactions().isEmpty();
            return conversaciones.delete(userId, canal)
                    .then(Mono.defer(() -> sinPendientes
                            ? grupos.delete(userId, canal)
                            : grupos.save(userId, canal, renovar(recordado))));
        }
        if (decision instanceof AssistantDecision.CrearMovimientos c) {
            if (respuesta.intent() == AssistantReply.AssistantIntent.NEEDS_CLARIFICATION) {
                if (atendida.sinRecordar()) {
                    return conversaciones.delete(userId, canal);
                }
                Mono<Void> guardada = conversaciones.save(userId, canal,
                        new AssistantConversation(c.movimientos(), respuesta.message(), clock.instant()));
                if (atendida.repetido()) {
                    RememberedGroup recordado = grupo.orElseThrow().recordado();
                    return guardada.then(Mono.defer(() -> grupos.save(userId, canal, renovar(recordado))));
                }
                return guardada.then(grupos.delete(userId, canal));
            }
            return conversaciones.delete(userId, canal)
                    .then(Mono.defer(() -> grupos.save(userId, canal, new RememberedGroup(respuesta.group().id(),
                            respuesta.group().transactions().stream().map(CreatedMovement::id).toList(),
                            clock.instant()))));
        }
        return conversaciones.delete(userId, canal);
    }

    /** El mismo grupo con el plazo contado desde ahora. */
    private RememberedGroup renovar(RememberedGroup recordado) {
        return new RememberedGroup(recordado.groupId(), recordado.transactionIds(), clock.instant());
    }

    /**
     * El grupo recordado y sus pendientes vigentes, numerados; recordado conserva el orden de ids. gastosDeTarjeta son
     * los ids de los pendientes que son gasto en una tarjeta de credito, que CreatedMovement no dice.
     */
    private record GrupoVigente(RememberedGroup recordado, List<CreatedMovement> pendientes,
            Set<UUID> gastosDeTarjeta) {
    }

    private Mono<AssistantReply> ejecutar(UUID userId, AssistantChannel canal, AssistantDecision decision,
            DelUsuario suyo, PreferenciasDelUsuario prefs, Optional<GrupoVigente> grupo) {
        return switch (decision) {
            case AssistantDecision.CrearMovimientos c ->
                    Mono.defer(() -> crear(userId, canal, c.movimientos(), suyo, prefs));
            case AssistantDecision.ActuarSobreElGrupo c ->
                    Mono.defer(() -> actuar(userId, c, grupo, suyo, prefs));
            case AssistantDecision.ConsultarMovimientos q ->
                    Mono.defer(() -> consultarMovimientos(userId, q, suyo, prefs));
            case AssistantDecision.ConsultarSaldo s -> Mono.defer(() -> consultarSaldo(userId, s, prefs));
            case AssistantDecision.SinFuncion ignorada -> Mono.just(AssistantReply.noSoportado(
                    textos.texto("asistente.no-soportado", List.of(), prefs.idioma())));
        };
    }

    /**
     * Todo o nada (FIN-58): se resuelven todos antes de registrar, y el primero que no se pueda pide aclarar sin crear
     * ninguno. Con varios, la aclaracion dice cual por su posicion en el mensaje. Se registran en un solo grupo. Antes de
     * resolver, cada recibo al que le falta para su total recibe su «Otros» (FIN-137), que se resuelve y se numera como
     * cualquier otra llamada.
     */
    private Mono<AssistantReply> crear(UUID userId, AssistantChannel canal,
            List<AssistantDecision.CrearMovimiento> llamadas, DelUsuario suyo, PreferenciasDelUsuario prefs) {
        if (llamadas.size() > MAX_MOVIMIENTOS_POR_TURNO) {
            throw new Aclaracion(DEMASIADOS_MOVIMIENTOS, MAX_MOVIMIENTOS_POR_TURNO);
        }
        Locale idioma = prefs.idioma();
        llamadas = conOtros(llamadas, textos.texto("asistente.recibo.otros", List.of(), idioma));
        if (llamadas.size() > MAX_MOVIMIENTOS_POR_TURNO) {
            throw new Aclaracion(DEMASIADOS_MOVIMIENTOS, MAX_MOVIMIENTOS_POR_TURNO);
        }
        List<Resuelto> resueltos = new ArrayList<>(llamadas.size());
        for (int i = 0; i < llamadas.size(); i++) {
            try {
                resueltos.add(resolver(llamadas.get(i), suyo));
            } catch (Aclaracion a) {
                throw llamadas.size() == 1 ? a : new Aclaracion("asistente.aclaracion.movimiento-n", i + 1,
                        a.texto(textos, idioma));
            }
        }
        return pendientes.register(userId, canal, resueltos.stream().map(Resuelto::nuevo).toList())
                .map(registrado -> AssistantReply.creado(mensaje(resueltos, prefs), new CreatedGroup(registrado.groupId(),
                        IntStream.range(0, resueltos.size())
                                .mapToObj(i -> resueltos.get(i).creado(registrado.movements().get(i), i + 1))
                                .toList())));
    }

    /** Las llamadas en su orden, con el «Otros» de cada recibo justo despues de su ultimo producto. */
    private static List<AssistantDecision.CrearMovimiento> conOtros(List<AssistantDecision.CrearMovimiento> llamadas,
            String descripcionOtros) {
        Map<String, List<AssistantDecision.CrearMovimiento>> recibos = new HashMap<>();
        Map<String, Integer> ultima = new HashMap<>();
        for (int i = 0; i < llamadas.size(); i++) {
            String recibo = recibo(llamadas.get(i));
            if (recibo != null) {
                recibos.computeIfAbsent(recibo, r -> new ArrayList<>()).add(llamadas.get(i));
                ultima.put(recibo, i);
            }
        }
        List<AssistantDecision.CrearMovimiento> resultado = new ArrayList<>(llamadas.size() + recibos.size());
        for (int i = 0; i < llamadas.size(); i++) {
            resultado.add(llamadas.get(i));
            String recibo = recibo(llamadas.get(i));
            if (recibo != null && ultima.get(recibo) == i) {
                otros(recibos.get(recibo), descripcionOtros).ifPresent(resultado::add);
            }
        }
        return resultado;
    }

    private static String recibo(AssistantDecision.CrearMovimiento c) {
        return c.recibo() == null || c.recibo().isBlank() ? null : c.recibo().strip();
    }

    /**
     * La diferencia entre el primer total valido del recibo y la suma de sus productos, con la cuenta y la fecha del
     * primero y la primera categoria del recibo (design.md de FIN-137, decisiones 4 y 5). Siempre sin cuotas (FIN-267,
     * design.md decision 4): a menudo es un redondeo y heredarlas lo dejaria bajo el minimo por cuota. Si ninguna trae
     * categoria, sale sin ella y la resolucion le pone la de respaldo (FIN-145). Nada si no hay total, si un monto no es
     * valido (la resolucion lo va a pedir aclarar) o si no falta nada.
     */
    private static Optional<AssistantDecision.CrearMovimiento> otros(List<AssistantDecision.CrearMovimiento> productos,
            String descripcion) {
        Optional<BigDecimal> total = productos.stream()
                .map(c -> montoValido(c.totalRecibo()))
                .flatMap(Optional::stream)
                .findFirst();
        List<Optional<BigDecimal>> montos = productos.stream().map(c -> montoValido(c.monto())).toList();
        if (total.isEmpty() || montos.stream().anyMatch(Optional::isEmpty)) {
            return Optional.empty();
        }
        BigDecimal falta = total.get().subtract(montos.stream().map(Optional::orElseThrow)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        if (falta.signum() <= 0) {
            return Optional.empty();
        }
        AssistantDecision.CrearMovimiento primero = productos.getFirst();
        String categoria = productos.stream()
                .map(AssistantDecision.CrearMovimiento::categoriaRecibo)
                .filter(nombre -> nombre != null && !nombre.isBlank())
                .findFirst()
                .orElse(primero.categoria());
        return Optional.of(new AssistantDecision.CrearMovimiento(TransactionType.EXPENSE.name(), falta.toPlainString(),
                primero.cuenta(), null, categoria, descripcion, primero.fecha(), null, null, null, primero.cuentaDicha(),
                null, null));
    }

    private Resuelto resolver(AssistantDecision.CrearMovimiento c, DelUsuario suyo) {
        TransactionType tipo = tipo(c.tipo(), true);
        BigDecimal monto = monto(c.monto());
        String descripcion = descripcion(c.descripcion());
        Integer cuotas = cuotas(c.cuotas());
        UserAccount cuenta = suyo.cuenta(c.cuenta(), c.cuentaDicha(), SUJETO_CUENTA);
        UserAccount destino = tipo == TransactionType.TRANSFER
                ? suyo.cuenta(c.cuentaDestino(), c.cuentaDestinoDicha(), "asistente.sujeto.cuenta-destino") : null;
        UserCategory categoria = tipo == TransactionType.TRANSFER ? null
                : suyo.categoriaPara(tipo, c.categoria() == null || c.categoria().isBlank()
                        ? c.categoriaRecibo() : c.categoria());
        return new Resuelto(tipo, monto, descripcion, cuenta, destino, categoria, instante(c.fecha()), cuotas);
    }

    private String mensaje(List<Resuelto> resueltos, PreferenciasDelUsuario prefs) {
        if (resueltos.size() == 1) {
            return textos.texto("asistente.registro.uno", List.of(resueltos.getFirst().frase(prefs, textos)),
                    prefs.idioma());
        }
        return textos.texto("asistente.registro.varios", List.of(resueltos.size(),
                resueltos.stream().map(r -> r.frase(prefs, textos)).collect(Collectors.joining("; "))), prefs.idioma());
    }

    /**
     * Corrige, descarta y confirma pendientes del ultimo grupo por su numero (design.md de FIN-269, decision 3, y de
     * FIN-270, decisiones 4 y 5). Se resuelve todo antes de escribir, y lo primero que no se pueda pide aclarar sin
     * tocar nada; el puerto aplica en orden corregir, descartar y confirmar. Las reglas que dependen del movimiento
     * guardado las aplica el core: lo que rechaza al corregir vuelve como aclaracion con el numero del movimiento, y un
     * descarte rechazado, como «cambio en medio». Lo que el core no confirma sigue pendiente y el mensaje dice por que.
     * La respuesta sale de volver a leer lo que sigue pendiente.
     */
    private Mono<AssistantReply> actuar(UUID userId, AssistantDecision.ActuarSobreElGrupo decision,
            Optional<GrupoVigente> grupo, DelUsuario suyo, PreferenciasDelUsuario prefs) {
        GrupoVigente vigente = grupo.orElseThrow(() -> new Aclaracion(decision.correcciones().isEmpty()
                ? "asistente.grupo.sin-grupo" : "asistente.correccion.sin-grupo"));
        List<Corregido> resueltas = decision.correcciones().stream()
                .flatMap(llamada -> resolver(llamada, vigente, suyo).stream())
                .toList();
        List<CreatedMovement> descartados = seleccionados(decision.descartes(), vigente);
        List<CreatedMovement> confirmados = seleccionados(decision.confirmaciones(), vigente);
        if (resueltas.isEmpty() && descartados.isEmpty() && confirmados.isEmpty()) {
            throw new Aclaracion(SIN_CAMBIOS);
        }
        Set<Integer> aDescartar = descartados.stream().map(CreatedMovement::number).collect(Collectors.toSet());
        Set<Integer> chocan = Stream.concat(resueltas.stream().map(Corregido::numero),
                confirmados.stream().map(CreatedMovement::number)).collect(Collectors.toSet());
        chocan.retainAll(aDescartar);
        if (!chocan.isEmpty()) {
            throw new Aclaracion("asistente.grupo.ambos", Collections.min(chocan));
        }
        RememberedGroup recordado = vigente.recordado();
        return cambios.apply(userId, new GroupChanges(resueltas.stream().map(Corregido::correccion).toList(),
                        descartados.stream().map(CreatedMovement::id).toList(),
                        confirmados.stream().map(CreatedMovement::id).toList()))
                .onErrorMap(CorreccionRechazadaException.class,
                        e -> rechazo(e, resueltas.get(e.posicion()).numero(), vigente, suyo.idioma()))
                .onErrorMap(DescarteRechazadoException.class, e -> new Aclaracion("asistente.grupo.cambio-en-medio"))
                .flatMap(resultado -> grupos.pendientes(userId, recordado.transactionIds()).collectList()
                        .map(leidos -> {
                            List<CreatedMovement> siguen = numerados(recordado, leidos,
                                    AssistantUseCase::sinCerosDeSobra);
                            return AssistantReply.corregido(
                                    mensaje(resueltas, descartados, confirmados, resultado, siguen, prefs.idioma()),
                                    new CreatedGroup(recordado.groupId(), siguen));
                        }));
    }

    /**
     * Los pendientes que nombran las llamadas de confirmar o de descartar, sin repetir y en el orden del registro: cada
     * llamada es sus numeros (todos los que siguen pendientes, si no trae) menos los de excepto. Un numero que no se lee
     * o que no esta pendiente pide aclarar, y una llamada que no deja ninguno tambien.
     */
    private static List<CreatedMovement> seleccionados(List<AssistantDecision.Seleccion> llamadas, GrupoVigente grupo) {
        Set<Integer> elegidos = new HashSet<>();
        for (AssistantDecision.Seleccion llamada : llamadas) {
            Set<Integer> numeros = new LinkedHashSet<>();
            if (llamada.numeros().isEmpty()) {
                grupo.pendientes().forEach(p -> numeros.add(p.number()));
            }
            for (String dicho : llamada.numeros()) {
                int numero = numero(dicho).orElseThrow(() -> cualDeLosNumeros(grupo));
                if (grupo.pendientes().stream().noneMatch(p -> p.number() == numero)) {
                    throw noPendiente(numero, numerosPendientes(grupo, numero));
                }
                numeros.add(numero);
            }
            for (String dicho : llamada.excepto()) {
                numeros.remove(numero(dicho).orElseThrow(() -> cualDeLosNumeros(grupo)));
            }
            if (numeros.isEmpty()) {
                throw new Aclaracion("asistente.grupo.ninguno", numerosPendientes(grupo, 0));
            }
            elegidos.addAll(numeros);
        }
        return grupo.pendientes().stream().filter(p -> elegidos.contains(p.number())).toList();
    }

    private static Aclaracion cualDeLosNumeros(GrupoVigente grupo) {
        return new Aclaracion("asistente.grupo.cual", numerosPendientes(grupo, 0));
    }

    /** Un movimiento corregido: su numero en el grupo y lo que cambia. */
    private record Corregido(int numero, PendingCorrection correccion) {
    }

    /**
     * Una llamada a corregir_movimiento ya resuelta contra el grupo y el usuario: una correccion por movimiento al que
     * va, con solo los campos que cambian: uno igual al del pendiente se quita, y el movimiento que se queda sin campos
     * no sale (design.md de FIN-269, decision 3). Un error de un campo lleva «Movimiento N:» si la llamada es de un solo
     * movimiento.
     */
    private List<Corregido> resolver(AssistantDecision.CorregirMovimiento llamada, GrupoVigente grupo, DelUsuario suyo) {
        boolean cuenta = !vacio(llamada.cuenta()) || !vacio(llamada.cuentaDicha());
        if (llamada.sinCambios()) {
            throw new Aclaracion(SIN_CAMBIOS);
        }
        List<CreatedMovement> objetivos = objetivos(llamada, grupo);
        try {
            UserAccount cuentaDicha = cuenta ? suyo.cuenta(llamada.cuenta(), llamada.cuentaDicha(), SUJETO_CUENTA) : null;
            UserCategory categoriaDicha = vacio(llamada.categoria()) ? null : categoriaCorregida(objetivos.getFirst(),
                    llamada.categoria(), suyo);
            BigDecimal montoDicho = vacio(llamada.monto()) ? null : monto(llamada.monto());
            String descripcionDicha = vacio(llamada.descripcion()) ? null : descripcion(llamada.descripcion());
            LocalDate diaDicho = vacio(llamada.fecha()) ? null : dia(llamada.fecha());
            Integer cuotasDichas = vacio(llamada.cuotas()) ? null : cuotasCorregidas(llamada.cuotas());
            String fechaDicha = diaDicho == null ? null : instanteCorregido(llamada.fecha());
            return objetivos.stream()
                    .map(o -> new Corregido(o.number(), new PendingCorrection(o.id(),
                            cuentaDicha == null || cuentaDicha.name().equals(o.account()) ? null : cuentaDicha.id(),
                            categoriaDicha == null || categoriaDicha.name().equals(o.category()) ? null
                                    : categoriaDicha.id(),
                            montoDicho == null || montoDicho.compareTo(o.amount()) == 0 ? null : montoDicho,
                            descripcionDicha == null || descripcionDicha.equals(o.description()) ? null
                                    : descripcionDicha,
                            diaDicho == null || diaDicho.equals(o.occurredAt().atZone(clock.getZone()).toLocalDate())
                                    ? null : fechaDicha,
                            cuotasDichas == null || cuotasDichas == cuotasDe(o) ? null : cuotasDichas)))
                    .filter(c -> !c.correccion().sinCampos())
                    .toList();
        } catch (Aclaracion a) {
            throw objetivos.size() == 1 ? new Aclaracion("asistente.aclaracion.movimiento-n", objetivos.getFirst().number(),
                    a.texto(textos, suyo.idioma())) : a;
        }
    }

    /**
     * A cual movimiento va: el que dice el numero; sin numero, todos los gastos de tarjeta si solo trae cuotas, o el unico
     * que queda.
     */
    private List<CreatedMovement> objetivos(AssistantDecision.CorregirMovimiento llamada, GrupoVigente grupo) {
        if (!vacio(llamada.numero())) {
            int numero = numero(llamada.numero()).orElseThrow(() -> cual(grupo));
            return List.of(grupo.pendientes().stream()
                    .filter(p -> p.number() == numero)
                    .findFirst()
                    .orElseThrow(() -> noPendiente(numero, numerosPendientes(grupo, numero))));
        }
        if (llamada.soloCuotas()) {
            List<CreatedMovement> tarjetas = grupo.pendientes().stream()
                    .filter(p -> grupo.gastosDeTarjeta().contains(p.id()))
                    .toList();
            if (tarjetas.isEmpty()) {
                throw new Aclaracion("asistente.correccion.sin-tarjeta");
            }
            return tarjetas;
        }
        if (grupo.pendientes().size() == 1) {
            return grupo.pendientes();
        }
        throw cual(grupo);
    }

    private static Optional<Integer> numero(String valor) {
        try {
            return Optional.of(new BigDecimal(valor.strip()).intValueExact());
        } catch (NumberFormatException | ArithmeticException e) {
            return Optional.empty();
        }
    }

    private static Aclaracion cual(GrupoVigente grupo) {
        return new Aclaracion("asistente.correccion.cual", numerosPendientes(grupo, 0));
    }

    private static Aclaracion noPendiente(int numero, String siguen) {
        return new Aclaracion("asistente.correccion.no-pendiente", numero, siguen);
    }

    /** Los numeros que siguen pendientes, separados por coma, sin el que se dice (0 no es ninguno). */
    private static String numerosPendientes(GrupoVigente grupo, int salvo) {
        return grupo.pendientes().stream()
                .map(CreatedMovement::number)
                .filter(n -> n != salvo)
                .map(String::valueOf)
                .collect(Collectors.joining(", "));
    }

    /** La categoria del tipo del pendiente, como en el alta; una transferencia no lleva. */
    private static UserCategory categoriaCorregida(CreatedMovement objetivo, String nombre, DelUsuario suyo) {
        if (objetivo.type() == TransactionType.TRANSFER) {
            throw new Aclaracion("asistente.correccion.transferencia");
        }
        return suyo.categoriaPara(objetivo.type(), nombre);
    }

    /** Sin cuotas guardadas es una sola: null y 1 son lo mismo para comparar. */
    private static int cuotasDe(CreatedMovement movimiento) {
        return movimiento.plannedInstallmentCount() == null ? 1 : movimiento.plannedInstallmentCount();
    }

    /**
     * Lo que el core rechazo, en lenguaje del usuario: un 400 o un 409 es una aclaracion con el motivo, y un pendiente
     * que se descarto en medio, la del numero que ya no esta. Otro error sale como llego.
     */
    private Throwable rechazo(CorreccionRechazadaException e, int numero, GrupoVigente grupo, Locale idioma) {
        return switch (e.causa().getCategory()) {
            case INVALID_INPUT, CONFLICT -> new Aclaracion("asistente.aclaracion.movimiento-n", numero,
                    descripciones(e.causa(), idioma));
            case NOT_FOUND -> noPendiente(numero, numerosPendientes(grupo, numero));
            default -> e.causa();
        };
    }

    /**
     * El mensaje por partes, separadas por un espacio (design.md de FIN-270, decision 5): lo corregido, lo descartado, lo
     * guardado, cada uno que el core no confirmo con sus motivos y, si hubo confirmar o descartar, lo que sigue pendiente.
     */
    private String mensaje(List<Corregido> corregidos, List<CreatedMovement> descartados,
            List<CreatedMovement> confirmados, GroupOutcome resultado, List<CreatedMovement> siguen, Locale idioma) {
        Map<UUID, List<DomainError>> fallidos = resultado.failed().stream()
                .collect(Collectors.toMap(FailedConfirmation::transactionId, FailedConfirmation::errors, (a, b) -> a));
        List<String> partes = new ArrayList<>();
        if (!corregidos.isEmpty()) {
            partes.add(frase("asistente.correccion.uno", "asistente.correccion.varios",
                    corregidos.stream().map(Corregido::numero).distinct().sorted().toList(), idioma));
        }
        if (!descartados.isEmpty()) {
            partes.add(frase("asistente.grupo.descartado-uno", "asistente.grupo.descartado-varios",
                    descartados.stream().map(CreatedMovement::number).toList(), idioma));
        }
        List<Integer> guardados = confirmados.stream().filter(c -> !fallidos.containsKey(c.id()))
                .map(CreatedMovement::number).toList();
        if (!guardados.isEmpty()) {
            partes.add(frase("asistente.grupo.confirmado-uno", "asistente.grupo.confirmado-varios", guardados, idioma));
        }
        confirmados.stream().filter(c -> fallidos.containsKey(c.id())).forEach(c -> partes.add(textos.texto(
                "asistente.grupo.no-confirmado", List.of(c.number(), motivos(fallidos.get(c.id()), idioma)), idioma)));
        if (!confirmados.isEmpty() || !descartados.isEmpty()) {
            partes.add(siguen.isEmpty()
                    ? textos.texto("asistente.grupo.nada-pendiente", List.of(), idioma)
                    : textos.texto("asistente.grupo.siguen", List.of(siguen.stream().map(s -> String.valueOf(s.number()))
                            .collect(Collectors.joining(", "))), idioma));
        }
        return String.join(" ", partes);
    }

    /** El texto «uno» con el numero solo, o el «varios» con los numeros separados por coma. */
    private String frase(String uno, String varios, List<Integer> numeros, Locale idioma) {
        return numeros.size() == 1
                ? textos.texto(uno, List.of(numeros.getFirst()), idioma)
                : textos.texto(varios, List.of(numeros.stream().map(String::valueOf)
                        .collect(Collectors.joining(", "))), idioma);
    }

    /** Los textos de los errores del core unidos con «; », sin el punto final de cada uno: la frase pone el suyo. */
    private String motivos(List<DomainError> errores, Locale idioma) {
        return errores.stream()
                .map(e -> textos.texto(e.clave(), e.argumentos(), idioma).strip())
                .map(t -> t.endsWith(".") ? t.substring(0, t.length() - 1) : t)
                .distinct()
                .collect(Collectors.joining("; "));
    }

    private static boolean vacio(String valor) {
        return valor == null || valor.isBlank();
    }

    /** Las series se ponen al dia despues de validar: una consulta que pide aclaracion no escribe nada. */
    private Mono<AssistantReply> consultarMovimientos(UUID userId, AssistantDecision.ConsultarMovimientos q,
            DelUsuario suyo, PreferenciasDelUsuario prefs) {
        Rango rango = rango(q.desde(), q.hasta(), prefs);
        if (rango.desde().plusYears(1).isBefore(rango.hasta())) {
            throw new Aclaracion("asistente.rango.max-un-anio");
        }
        TransactionType tipo = tipo(q.tipo(), false);
        Set<UUID> categoria = q.categoria() == null ? Set.of() : Set.of(suyo.categoria(q.categoria()).id());
        Set<UUID> cuenta = q.cuenta() == null ? Set.of() : Set.of(suyo.cuenta(q.cuenta(), SUJETO_CUENTA).id());
        ReportFilter filtro = new ReportFilter(rango.desde(), rango.hasta(), categoria, cuenta,
                tipo == null ? Set.of() : Set.of(tipo));
        return series.catchUp(userId)
                .then(Mono.defer(() -> Mono.zip(reportes.findBaseCurrency(userId),
                        reportes.findMovements(userId, filtro, clock.instant(), MAX_FILAS_CONSULTA + 1)
                                .collectList())))
                .map(t -> {
                    List<AssistantReport.Item> filas = t.getT2();
                    boolean truncado = filas.size() > MAX_FILAS_CONSULTA;
                    List<AssistantReport.Item> visibles = truncado ? filas.subList(0, MAX_FILAS_CONSULTA) : filas;
                    AssistantReport reporte = AssistantReport.of(rango.desde(), rango.hasta(), t.getT1(), visibles);
                    return AssistantReply.reporte(resumen(reporte, prefs, truncado), reporte);
                });
    }

    private Mono<AssistantReply> consultarSaldo(UUID userId, AssistantDecision.ConsultarSaldo s,
            PreferenciasDelUsuario prefs) {
        Rango rango = rango(s.desde(), s.hasta(), prefs);
        return series.catchUp(userId)
                .then(Mono.defer(() -> Mono.zip(saldos.findSums(userId, rango.desde(), rango.hasta()),
                        saldos.findAccounts(userId).collectList())))
                .map(t -> AssistantBalance.of(rango.desde(), rango.hasta(), t.getT1(), t.getT2()))
                .map(b -> AssistantReply.saldo(resumen(b, prefs), b));
    }

    /** Sin rango, el mes en curso, como el resto de los reportes; las mismas reglas que /reports. */
    private Rango rango(String desde, String hasta, PreferenciasDelUsuario prefs) {
        LocalDate inicio = dia(desde);
        LocalDate fin = dia(hasta);
        if ((inicio == null) != (fin == null)) {
            throw new Aclaracion("asistente.ambas-fechas");
        }
        if (inicio == null) {
            YearMonth mes = YearMonth.now(clock);
            return new Rango(mes.atDay(1), mes.atEndOfMonth());
        }
        if (inicio.isAfter(fin)) {
            throw new Aclaracion("asistente.rango.invertido", fecha(inicio, prefs), fecha(fin, prefs));
        }
        return new Rango(inicio, fin);
    }

    /** Sin fecha o con la de hoy, el instante de la peticion; otro dia, a mediodia para que ningun corte de zona lo mueva. */
    private String instante(String fecha) {
        LocalDate dia = dia(fecha);
        if (dia == null || dia.equals(LocalDate.now(clock))) {
            return null;
        }
        return mediodia(dia);
    }

    /**
     * Como instante, pero hoy no es null: en el PATCH vacio significa «no cambia», asi que hoy va como el instante actual
     * (design.md de FIN-269, decision 3).
     */
    private String instanteCorregido(String fecha) {
        LocalDate dia = dia(fecha);
        return dia.equals(LocalDate.now(clock))
                ? clock.instant().atZone(clock.getZone()).toOffsetDateTime().toString()
                : mediodia(dia);
    }

    private String mediodia(LocalDate dia) {
        return dia.atTime(12, 0).atZone(clock.getZone()).toOffsetDateTime().toString();
    }

    private static LocalDate dia(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(valor.strip());
        } catch (DateTimeParseException e) {
            throw new Aclaracion("asistente.dia.invalido", valor.strip());
        }
    }

    private static TransactionType tipo(String valor, boolean obligatorio) {
        if (valor == null || valor.isBlank()) {
            if (obligatorio) {
                throw new Aclaracion("asistente.tipo.falta");
            }
            return null;
        }
        try {
            return TransactionType.valueOf(valor.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new Aclaracion("asistente.tipo.desconocido");
        }
    }

    private static BigDecimal monto(String valor) {
        return montoValido(valor).orElseThrow(() -> new Aclaracion("asistente.monto", MAX_DECIMALES));
    }

    /**
     * De 1 a MAX_CUOTAS: solo se valida el formato, el resto de las reglas las aplica el alta (design.md de FIN-267,
     * decision 1). Una cuota es un gasto normal (decision 2), asi que 1 y vacio salen como null.
     */
    private static Integer cuotas(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        int cuotas = cuotasCorregidas(valor);
        return cuotas == 1 ? null : cuotas;
    }

    /** De 1 a MAX_CUOTAS, y 1 se conserva: en el PATCH es lo que devuelve el gasto a una sola cuota (FIN-269). */
    private static Integer cuotasCorregidas(String valor) {
        int cuotas;
        try {
            cuotas = Integer.parseInt(valor.strip());
        } catch (NumberFormatException e) {
            throw new Aclaracion("asistente.cuotas");
        }
        if (cuotas < 1 || cuotas > MAX_CUOTAS) {
            throw new Aclaracion("asistente.cuotas");
        }
        return cuotas;
    }

    /** Las mismas reglas que CreateTransactionRequest le pone al monto del alta. */
    private static Optional<BigDecimal> montoValido(String valor) {
        BigDecimal monto;
        try {
            monto = new BigDecimal(valor == null ? "" : valor.strip());
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
        if (monto.signum() <= 0 || monto.scale() > MAX_DECIMALES || monto.precision() - monto.scale() > MAX_ENTEROS) {
            return Optional.empty();
        }
        return Optional.of(monto);
    }

    private static String descripcion(String valor) {
        String texto = valor == null ? "" : valor.strip();
        if (texto.isEmpty() || texto.length() > MAX_DESCRIPCION) {
            throw new Aclaracion("asistente.descripcion", MAX_DESCRIPCION);
        }
        return texto;
    }

    private String resumen(AssistantReport r, PreferenciasDelUsuario prefs, boolean truncado) {
        String base = textos.texto("asistente.resumen.movimientos", List.of(fecha(r.from(), prefs), fecha(r.to(), prefs),
                r.transactions().size(), dinero(r.income(), r.currencyCode(), prefs),
                dinero(r.expense(), r.currencyCode(), prefs), dinero(r.net(), r.currencyCode(), prefs)), prefs.idioma());
        if (!truncado) {
            return base;
        }
        return base + " " + textos.texto("asistente.resumen.movimientos-truncados",
                List.of(MAX_FILAS_CONSULTA), prefs.idioma());
    }

    private String resumen(AssistantBalance b, PreferenciasDelUsuario prefs) {
        return textos.texto("asistente.resumen.saldo", List.of(fecha(b.from(), prefs), fecha(b.to(), prefs),
                dinero(b.income(), b.currencyCode(), prefs), dinero(b.expense(), b.currencyCode(), prefs),
                dinero(b.net(), b.currencyCode(), prefs), dinero(b.allTimeNet(), b.currencyCode(), prefs)),
                prefs.idioma());
    }

    /** La fecha en el dateFormat del usuario (FIN-236); el idioma solo nombra el mes de dmy-text. */
    private static String fecha(LocalDate fecha, PreferenciasDelUsuario prefs) {
        return prefs.fechas().format(fecha, prefs.idioma());
    }

    /** El monto con el numberFormat del usuario, sin importar su idioma (FIN-236). */
    private static String dinero(BigDecimal monto, String moneda, PreferenciasDelUsuario prefs) {
        return prefs.numeros().format(monto) + " " + moneda;
    }

    /** Lo que rechaza el alta se le explica al usuario; un 502 del modelo no es de este tipo. */
    private static boolean esDeValidacion(Throwable e) {
        return e instanceof DomainException bre && bre.getCategory() == ErrorCategory.INVALID_INPUT;
    }

    private String descripciones(Throwable e, Locale idioma) {
        return textos.texto("asistente.descripciones", List.of(((DomainException) e).getErrors()
                .stream().map(error -> textos.texto(error.clave(), error.argumentos(), idioma))
                .distinct()
                .collect(Collectors.joining("; "))), idioma);
    }

    private record Rango(LocalDate desde, LocalDate hasta) {
    }

    /**
     * Un movimiento con los nombres ya resueltos a los del usuario; fecha es la de NewMovement y cuotas, null o de 2 a
     * MAX_CUOTAS.
     */
    private record Resuelto(TransactionType tipo, BigDecimal monto, String descripcion, UserAccount cuenta,
            UserAccount destino, UserCategory categoria, String fecha, Integer cuotas) {

        NewMovement nuevo() {
            return new NewMovement(tipo, cuenta.id(), destino == null ? null : destino.id(),
                    categoria == null ? null : categoria.id(), monto, cuenta.currencyCode(), descripcion, fecha, cuotas);
        }

        CreatedMovement creado(RegisteredMovement r, int number) {
            return new CreatedMovement(number, r.id(), tipo, r.status(), monto, cuenta.currencyCode(), descripcion,
                    r.occurredAt(), cuenta.name(), destino == null ? null : destino.name(),
                    categoria == null ? null : categoria.name(), cuotas);
        }

        String frase(PreferenciasDelUsuario prefs, TextoTraducidoPort textos) {
            Locale idioma = prefs.idioma();
            String cuanto = dinero(monto, cuenta.currencyCode(), prefs);
            return switch (tipo) {
                case EXPENSE -> cuotas == null
                        ? textos.texto("asistente.frase.gasto", List.of(cuanto, cuenta.name(), categoria.name()), idioma)
                        : textos.texto("asistente.frase.gasto-cuotas",
                                List.of(cuanto, cuenta.name(), categoria.name(), cuotas), idioma);
                case INCOME -> textos.texto("asistente.frase.ingreso", List.of(cuanto, cuenta.name(), categoria.name()),
                        idioma);
                case TRANSFER -> textos.texto("asistente.frase.transferencia",
                        List.of(cuanto, cuenta.name(), destino.name()), idioma);
            };
        }
    }

    /**
     * Lo que el asistente no pudo resolver; sale como NEEDS_CLARIFICATION con el mensaje en el idioma del usuario
     * (design.md de FIN-200, decision 3): lleva la clave y sus argumentos, y se resuelve al volverse respuesta.
     */
    private static final class Aclaracion extends RuntimeException {

        private final transient String clave;
        private final transient List<Object> argumentos;

        Aclaracion(String clave, Object... argumentos) {
            super(clave, null, false, false);
            this.clave = clave;
            this.argumentos = List.of(argumentos);
        }

        boolean esSinCambios() {
            return SIN_CAMBIOS.equals(clave);
        }

        boolean sinRecordar() {
            return DEMASIADOS_MOVIMIENTOS.equals(clave);
        }

        String texto(TextoTraducidoPort textos, Locale idioma) {
            return textos.texto(clave, argumentos, idioma);
        }
    }

    /**
     * Las cuentas activas y las categorias vivas del usuario: lo unico entre lo que se resuelven nombres. Lleva los
     * textos y el idioma para nombrar el sujeto y los titulos de sus aclaraciones.
     */
    private record DelUsuario(List<UserAccount> cuentas, List<UserCategory> categorias, TextoTraducidoPort textos,
            Locale idioma) {

        private String texto(String clave) {
            return textos.texto(clave, List.of(), idioma);
        }

        AssistantContext contexto(LocalDate hoy, AssistantConversation pendiente, List<CreatedMovement> grupo,
                ZoneId zona) {
            return new AssistantContext(hoy, cuentas.stream().map(UserAccount::name).toList(),
                    cuentas.stream().filter(UserAccount::tarjeta).map(UserAccount::name).toList(),
                    categorias.stream().map(c -> new CategoriaConAmbito(c.name(), c.appliesTo())).toList(), pendiente,
                    grupo.stream().map(m -> new PendienteDelGrupo(m.number(), m.type().name(),
                            m.amount().toPlainString(), m.currencyCode(), m.account(), m.destinationAccount(),
                            m.category(), m.description(), m.occurredAt().atZone(zona).toLocalDate(),
                            m.plannedInstallmentCount())).toList());
        }

        /** Para filtrar una consulta: sin lo dicho, porque una consulta no escribe nada (FIN-160). */
        UserAccount cuenta(String nombre, String sujeto) {
            return resolver(cuentas, UserAccount::name, nombre, sujeto, "asistente.titulo.cuentas");
        }

        /**
         * La cuenta del movimiento (design.md de FIN-160): sin lo dicho falta la cuenta aunque venga un nombre, y la
         * elegida por el modelo solo vale si lo dicho la nombra. Con el nombre vacio, la aclaracion nombra lo dicho.
         */
        UserAccount cuenta(String nombre, String dicho, String sujeto) {
            String titulo = "asistente.titulo.cuentas";
            String lista = cuentas.stream().map(UserAccount::name).collect(Collectors.joining(", "));
            if (dicho == null || dicho.isBlank()) {
                throw new Aclaracion("asistente.aclaracion.falta", texto(sujeto), texto(titulo), lista);
            }
            UserAccount elegida = resolver(cuentas, UserAccount::name, nombre == null || nombre.isBlank() ? dicho : nombre,
                    sujeto, titulo);
            return switch (new ResolutorDeNombres<>(cuentas, UserAccount::name).nombrado(dicho)) {
                case ResolutorDeNombres.Unico<UserAccount> unico when unico.valor().equals(elegida) -> elegida;
                case ResolutorDeNombres.Varios<UserAccount> varios -> throw new Aclaracion(
                        "asistente.aclaracion.varias", texto(sujeto), dicho.strip(), texto(titulo), lista);
                default -> throw new Aclaracion("asistente.aclaracion.no-encontre", texto(sujeto), dicho.strip(),
                        texto(titulo), lista);
            };
        }

        UserCategory categoria(String nombre) {
            return resolver(categorias, UserCategory::name, nombre, "asistente.sujeto.categoria",
                    "asistente.titulo.categorias");
        }

        /** Sin nombre, la de respaldo del tipo (FIN-145); la de respaldo nunca es BOTH, asi que se compara exacto. */
        UserCategory categoriaPara(TransactionType tipo, String nombre) {
            CategoryScope alcance = tipo == TransactionType.EXPENSE ? CategoryScope.EXPENSE : CategoryScope.INCOME;
            List<UserCategory> validas = categorias.stream()
                    .filter(c -> alcance.compatibles().contains(c.appliesTo())).toList();
            String para = tipo == TransactionType.EXPENSE ? "asistente.titulo.categorias-gasto"
                    : "asistente.titulo.categorias-ingreso";
            String sujeto = "asistente.sujeto.categoria";
            if (nombre == null || nombre.isBlank()) {
                return validas.stream()
                        .filter(c -> c.fallback() && c.appliesTo() == alcance)
                        .findFirst()
                        .orElseGet(() -> resolver(validas, UserCategory::name, nombre, sujeto, para));
            }
            return resolver(validas, UserCategory::name, nombre, sujeto, para);
        }

        /** El sujeto y el titulo son claves de messages*.properties: se resuelven al armar la aclaracion. */
        private <T> T resolver(List<T> elementos, Function<T, String> nombre, String buscado, String sujeto,
                String titulo) {
            String lista = elementos.stream().map(nombre).collect(Collectors.joining(", "));
            if (buscado == null || buscado.isBlank()) {
                throw new Aclaracion("asistente.aclaracion.falta", texto(sujeto), texto(titulo), lista);
            }
            return switch (new ResolutorDeNombres<>(elementos, nombre).buscar(buscado)) {
                case ResolutorDeNombres.Unico<T> unico -> unico.valor();
                case ResolutorDeNombres.Ninguno<T> ninguno -> throw new Aclaracion("asistente.aclaracion.no-encontre",
                        texto(sujeto), buscado.strip(), texto(titulo), lista);
                case ResolutorDeNombres.Varios<T> varios -> throw new Aclaracion("asistente.aclaracion.varias",
                        texto(sujeto), buscado.strip(), texto(titulo), lista);
            };
        }
    }
}
