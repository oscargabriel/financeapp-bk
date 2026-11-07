package com.oscargabriel.financeapp.ia.application.usecase;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.springframework.stereotype.Service;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.port.out.TextoTraducidoPort;
import com.oscargabriel.financeapp.ia.application.config.ConversacionProperties;
import com.oscargabriel.financeapp.ia.domain.model.AssistantBalance;
import com.oscargabriel.financeapp.ia.domain.model.AssistantChannel;
import com.oscargabriel.financeapp.ia.domain.model.AssistantContext;
import com.oscargabriel.financeapp.ia.domain.model.AssistantConversation;
import com.oscargabriel.financeapp.ia.domain.model.AssistantContext.CategoriaConAmbito;
import com.oscargabriel.financeapp.ia.domain.model.AssistantDecision;
import com.oscargabriel.financeapp.ia.domain.model.AssistantMessage;
import com.oscargabriel.financeapp.ia.domain.model.AssistantReply;
import com.oscargabriel.financeapp.ia.domain.model.AssistantReport;
import com.oscargabriel.financeapp.ia.domain.model.CategoryScope;
import com.oscargabriel.financeapp.ia.domain.model.CreatedGroup;
import com.oscargabriel.financeapp.ia.domain.model.CreatedMovement;
import com.oscargabriel.financeapp.ia.domain.model.NewMovement;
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
import com.oscargabriel.financeapp.ia.domain.port.out.PendingMovementPort;
import com.oscargabriel.financeapp.ia.domain.port.out.PreferenciasQueryPort;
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
    private static final String SUJETO_CUENTA = "asistente.sujeto.cuenta";

    private final AssistantModelPort modelo;
    private final NamesQueryPort nombres;
    private final PreferenciasQueryPort preferencias;
    private final PendingMovementPort pendientes;
    private final SeriesCatchUpPort series;
    private final ReportQueryPort reportes;
    private final BalanceQueryPort saldos;
    private final ConversationPort conversaciones;
    private final Clock clock;
    private final ConversacionProperties conversacion;
    private final TextoTraducidoPort textos;

    @Override
    public Mono<AssistantReply> atender(UUID userId, AssistantChannel canal, AssistantMessage mensaje) {
        return Mono.zip(nombres.findActiveAccounts(userId).collectList(),
                        nombres.findLiveCategories(userId).collectList(),
                        vigente(userId, canal),
                        preferencias.find(userId).defaultIfEmpty(PreferenciasDelUsuario.POR_DEFECTO))
                .flatMap(t -> {
                    PreferenciasDelUsuario prefs = t.getT4();
                    Locale idioma = prefs.idioma();
                    DelUsuario suyo = new DelUsuario(t.getT1(), t.getT2(), textos, idioma);
                    return modelo.interpretar(mensaje, suyo.contexto(LocalDate.now(clock), t.getT3().orElse(null)))
                            .flatMap(decision -> ejecutar(userId, canal, decision, suyo, prefs)
                                    .onErrorResume(Aclaracion.class,
                                            a -> Mono.just(AssistantReply.aclaracion(a.texto(textos, idioma))))
                                    .onErrorResume(AssistantUseCase::esDeValidacion,
                                            e -> Mono.just(AssistantReply.aclaracion(descripciones(e, idioma))))
                                    .flatMap(respuesta -> recordar(userId, canal, decision, respuesta)
                                            .thenReturn(respuesta)));
                });
    }

    /** La conversacion del canal, si no vencio (design.md de FIN-136, decision 5). */
    private Mono<Optional<AssistantConversation>> vigente(UUID userId, AssistantChannel canal) {
        return conversaciones.find(userId, canal)
                .filter(c -> c.actualizada().plus(conversacion.vence()).isAfter(clock.instant()))
                .map(Optional::of)
                .defaultIfEmpty(Optional.empty());
    }

    /** Solo la aclaracion de un alta se recuerda; cualquier otra respuesta la olvida (decision 2). */
    private Mono<Void> recordar(UUID userId, AssistantChannel canal, AssistantDecision decision,
            AssistantReply respuesta) {
        if (decision instanceof AssistantDecision.CrearMovimientos c
                && respuesta.intent() == AssistantReply.AssistantIntent.NEEDS_CLARIFICATION) {
            return conversaciones.save(userId, canal,
                    new AssistantConversation(c.movimientos(), respuesta.message(), clock.instant()));
        }
        return conversaciones.delete(userId, canal);
    }

    private Mono<AssistantReply> ejecutar(UUID userId, AssistantChannel canal, AssistantDecision decision,
            DelUsuario suyo, PreferenciasDelUsuario prefs) {
        return switch (decision) {
            case AssistantDecision.CrearMovimientos c ->
                    Mono.defer(() -> crear(userId, canal, c.movimientos(), suyo, prefs));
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
        Locale idioma = prefs.idioma();
        llamadas = conOtros(llamadas, textos.texto("asistente.recibo.otros", List.of(), idioma));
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

    /** Las series se ponen al dia despues de validar: una consulta que pide aclaracion no escribe nada. */
    private Mono<AssistantReply> consultarMovimientos(UUID userId, AssistantDecision.ConsultarMovimientos q,
            DelUsuario suyo, PreferenciasDelUsuario prefs) {
        Rango rango = rango(q.desde(), q.hasta(), prefs);
        TransactionType tipo = tipo(q.tipo(), false);
        Set<UUID> categoria = q.categoria() == null ? Set.of() : Set.of(suyo.categoria(q.categoria()).id());
        Set<UUID> cuenta = q.cuenta() == null ? Set.of() : Set.of(suyo.cuenta(q.cuenta(), SUJETO_CUENTA).id());
        ReportFilter filtro = new ReportFilter(rango.desde(), rango.hasta(), categoria, cuenta,
                tipo == null ? Set.of() : Set.of(tipo));
        return series.catchUp(userId)
                .then(Mono.defer(() -> Mono.zip(reportes.findBaseCurrency(userId),
                        reportes.findMovements(userId, filtro, clock.instant()).collectList())))
                .map(t -> AssistantReport.of(rango.desde(), rango.hasta(), t.getT1(), t.getT2()))
                .map(r -> AssistantReply.reporte(resumen(r, prefs), r));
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
        int cuotas;
        try {
            cuotas = Integer.parseInt(valor.strip());
        } catch (NumberFormatException e) {
            throw new Aclaracion("asistente.cuotas");
        }
        if (cuotas < 1 || cuotas > MAX_CUOTAS) {
            throw new Aclaracion("asistente.cuotas");
        }
        return cuotas == 1 ? null : cuotas;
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

    private String resumen(AssistantReport r, PreferenciasDelUsuario prefs) {
        return textos.texto("asistente.resumen.movimientos", List.of(fecha(r.from(), prefs), fecha(r.to(), prefs),
                r.transactions().size(), dinero(r.income(), r.currencyCode(), prefs),
                dinero(r.expense(), r.currencyCode(), prefs), dinero(r.net(), r.currencyCode(), prefs)), prefs.idioma());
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

        AssistantContext contexto(LocalDate hoy, AssistantConversation pendiente) {
            return new AssistantContext(hoy, cuentas.stream().map(UserAccount::name).toList(),
                    cuentas.stream().filter(UserAccount::tarjeta).map(UserAccount::name).toList(),
                    categorias.stream().map(c -> new CategoriaConAmbito(c.name(), c.appliesTo())).toList(), pendiente);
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
