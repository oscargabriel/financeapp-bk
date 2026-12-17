package com.oscargabriel.financeapp.telegram.application.usecase;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.function.IntFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;
import com.oscargabriel.financeapp.compartido.domain.port.out.TextoTraducidoPort;
import com.oscargabriel.financeapp.telegram.domain.model.RespuestaDelAsistente;
import com.oscargabriel.financeapp.telegram.domain.model.RespuestaDelBot;
import com.oscargabriel.financeapp.telegram.domain.model.TecladoDelBot;

/**
 * Los textos con que el bot responde, en el idioma que se le pide (design.md de FIN-61, decision 6, y de FIN-201,
 * decision 5): los que muestran lo que contesto el asistente y las respuestas fijas, cada una con su teclado y
 * los textos de sus botones. Van sin parse_mode, en texto plano: una descripcion con * o < no rompe el envio.
 */
final class TextosDelBot {

    /** El tope de sendMessage. */
    static final int MAX_CARACTERES = 4096;

    static final int MAX_MOVIMIENTOS = 20;

    private final TextoTraducidoPort textos;
    private final Locale idioma;
    private final DateFormat fechas;
    private final NumberFormat numeros;

    /** Sin usuario vinculado: dmy y el separador del idioma de Telegram (design.md de FIN-236, decision 5). */
    TextosDelBot(TextoTraducidoPort textos, Locale idioma) {
        this(textos, idioma, DateFormat.DMY, NumberFormat.forLanguage(idioma.getLanguage()));
    }

    TextosDelBot(TextoTraducidoPort textos, Locale idioma, DateFormat fechas, NumberFormat numeros) {
        this.textos = textos;
        this.idioma = idioma;
        this.fechas = fechas;
        this.numeros = numeros;
    }

    String registro(RespuestaDelAsistente.Registro registro, ZoneId zona) {
        List<RespuestaDelAsistente.Movimiento> movimientos = registro.movimientos();
        List<String> bloques = movimientos.stream().map(m -> bloque(m, zona)).toList();
        String cabecera = movimientos.size() == 1
                ? texto("telegram.registro.uno")
                : texto("telegram.registro.varios", movimientos.size());
        return recortado(cabecera, bloques, bloques.size(), "\n\n", this::faltan,
                "\n\n" + texto("telegram.registro.sin-confirmar"));
    }

    String correccion(RespuestaDelAsistente.Correccion correccion, ZoneId zona) {
        List<String> bloques = correccion.movimientos().stream().map(m -> bloque(m, zona)).toList();
        if (bloques.isEmpty()) {
            return correccion.mensaje();
        }
        return recortado(correccion.mensaje(), bloques, bloques.size(), "\n\n", this::faltan,
                "\n\n" + texto("telegram.registro.sin-confirmar"));
    }

    String saldo(RespuestaDelAsistente.Saldo saldo) {
        String cabecera = rango(saldo.desde(), saldo.hasta()) + ":\n"
                + totales(saldo.ingresos(), saldo.gastos(), saldo.neto(), saldo.moneda())
                + "\n" + texto("telegram.rotulo.neto-historico") + " " + dinero(saldo.netoHistorico(), saldo.moneda())
                + "\n\n" + texto("telegram.rotulo.cuentas");
        List<String> cuentas = saldo.cuentas().stream()
                .map(this::lineaDeCuenta)
                .toList();
        return recortado(cabecera, cuentas, cuentas.size(), "\n", this::faltanYLaWeb, "");
    }

    private String lineaDeCuenta(RespuestaDelAsistente.Cuenta cuenta) {
        if (cuenta.cupoDisponible() != null) {
            return cuenta.nombre() + ": " + texto("telegram.saldo.disponible",
                    dinero(cuenta.cupoDisponible(), cuenta.moneda()));
        }
        return cuenta.nombre() + ": " + dinero(cuenta.saldo(), cuenta.moneda());
    }

    String movimientos(RespuestaDelAsistente.Movimientos consulta, ZoneId zona) {
        List<RespuestaDelAsistente.Movimiento> movimientos = consulta.movimientos();
        String cabecera = rango(consulta.desde(), consulta.hasta()) + ": " + cuantos(movimientos.size()) + ".\n"
                + totales(consulta.ingresos(), consulta.gastos(), consulta.neto(), consulta.moneda()) + "\n";
        List<String> lineas = movimientos.stream().map(m -> linea(m, zona)).toList();
        return recortado(cabecera, lineas, MAX_MOVIMIENTOS, "\n", this::faltanYLaWeb, "");
    }

    String confirmados(int cuantos) {
        return cuantos == 1 ? texto("telegram.confirmados.uno") : texto("telegram.confirmados.varios", cuantos);
    }

    TecladoDelBot confirmarODescartar(UUID grupo) {
        return new TecladoDelBot.ConfirmarODescartar(grupo, texto("telegram.boton.confirmar"),
                texto("telegram.boton.descartar"));
    }

    RespuestaDelBot soloPrivados() {
        return respuesta("telegram.solo-privados", TecladoDelBot.NINGUNO);
    }

    /** Sin boton: el contacto solo vincula con un enlace abierto, y el enlace se pide en la web (FIN-206). */
    RespuestaDelBot sinVincular() {
        return respuesta("telegram.sin-vincular", TecladoDelBot.QUITAR);
    }

    /** El enlace del perfil se abrio: falta compartir el contacto propio. */
    RespuestaDelBot enlaceAceptado() {
        return respuesta("telegram.enlace-aceptado", pedirContacto());
    }

    RespuestaDelBot enlaceInvalido() {
        return respuesta("telegram.enlace-invalido", TecladoDelBot.QUITAR);
    }

    /** El contacto propio no es el phone de la cuenta que pidio el enlace: se puede volver a compartir. */
    RespuestaDelBot numeroDistinto() {
        return respuesta("telegram.numero-distinto", pedirContacto());
    }

    RespuestaDelBot contactoAjeno() {
        return respuesta("telegram.contacto-ajeno", pedirContacto());
    }

    /** El mismo texto para todo motivo: no dice si el telefono esta admitido ni si es de alguien. */
    RespuestaDelBot noVinculado() {
        return respuesta("telegram.no-vinculado", TecladoDelBot.QUITAR);
    }

    /** Quita el boton como noVinculado: tocarlo otra vez no cambiaria nada (FIN-171). */
    RespuestaDelBot sinAccesoTotal() {
        return respuesta("telegram.sin-acceso-total", TecladoDelBot.QUITAR);
    }

    RespuestaDelBot reintentar() {
        return respuesta("telegram.reintentar", TecladoDelBot.NINGUNO);
    }

    RespuestaDelBot cupoAgotado(long segundos) {
        return respuesta("telegram.cupo-agotado", TecladoDelBot.NINGUNO, segundos);
    }

    RespuestaDelBot noAdmitido() {
        return respuesta("telegram.no-admitido", TecladoDelBot.NINGUNO);
    }

    RespuestaDelBot archivoNoAdmitido() {
        return respuesta("telegram.archivo-no-admitido", TecladoDelBot.NINGUNO);
    }

    RespuestaDelBot textoDemasiadoLargo() {
        return respuesta("telegram.texto-largo", TecladoDelBot.NINGUNO);
    }

    RespuestaDelBot yaNoPendiente() {
        return respuesta("telegram.ya-no-pendiente", TecladoDelBot.NINGUNO);
    }

    /** Deja los botones: se puede reintentar o resolver en la web (design.md de FIN-61, decision 5). */
    RespuestaDelBot noGuardado() {
        return respuesta("telegram.no-guardado", TecladoDelBot.NINGUNO);
    }

    RespuestaDelBot descartados() {
        return respuesta("telegram.descartados", TecladoDelBot.NINGUNO);
    }

    RespuestaDelBot confirmarDesvincular() {
        return respuesta("telegram.confirmar-desvincular", new TecladoDelBot.ConfirmarDesvinculacion(
                texto("telegram.boton.desvincular"), texto("telegram.boton.cancelar")));
    }

    RespuestaDelBot sigueVinculado() {
        return respuesta("telegram.sigue-vinculado", TecladoDelBot.NINGUNO);
    }

    /** Sin el boton de compartir el contacto: sin celular no vincularia, y el mensaje siguiente ya lo ofrece. */
    RespuestaDelBot desvinculado() {
        return respuesta("telegram.desvinculado", TecladoDelBot.NINGUNO);
    }

    RespuestaDelBot yaVinculado(String nombre) {
        return respuesta("telegram.ya-vinculado", TecladoDelBot.NINGUNO, nombre);
    }

    RespuestaDelBot recienVinculado(String nombre) {
        return respuesta("telegram.recien-vinculado", TecladoDelBot.QUITAR, nombre);
    }

    private TecladoDelBot pedirContacto() {
        return new TecladoDelBot.PedirContacto(texto("telegram.boton.compartir"));
    }

    private RespuestaDelBot respuesta(String clave, TecladoDelBot teclado, Object... argumentos) {
        return new RespuestaDelBot(texto(clave, argumentos), teclado);
    }

    private String texto(String clave, Object... argumentos) {
        return textos.texto(clave, List.of(argumentos), idioma);
    }

    private String faltan(int faltan) {
        return texto("telegram.faltan", faltan);
    }

    private String faltanYLaWeb(int faltan) {
        return faltan(faltan) + " " + texto("telegram.en-la-web");
    }

    /**
     * La cabecera, hasta {@code tope} elementos mientras quepan junto al aviso de cuantos faltan y el cierre, y el
     * cierre. El aviso solo va si falta alguno.
     */
    private static String recortado(String cabecera, List<String> elementos, int tope, String separador,
            IntFunction<String> faltanTexto, String cierre) {
        StringBuilder cuerpo = new StringBuilder(cabecera);
        int mostrados = 0;
        for (String elemento : elementos.subList(0, Math.min(tope, elementos.size()))) {
            int faltan = elementos.size() - mostrados - 1;
            String aviso = faltan > 0 ? separador + faltanTexto.apply(faltan) : "";
            if (cuerpo.length() + separador.length() + elemento.length() + aviso.length() + cierre.length()
                    > MAX_CARACTERES) {
                break;
            }
            cuerpo.append(separador).append(elemento);
            mostrados++;
        }
        int faltan = elementos.size() - mostrados;
        if (faltan > 0) {
            cuerpo.append(separador).append(faltanTexto.apply(faltan));
        }
        return cuerpo.append(cierre).toString();
    }

    private String bloque(RespuestaDelAsistente.Movimiento m, ZoneId zona) {
        return Stream.of(
                        m.numero() + ". " + tipo(m.tipo()),
                        texto("telegram.rotulo.cuenta") + " " + cuenta(m),
                        m.categoria() == null ? null : texto("telegram.rotulo.categoria") + " " + m.categoria(),
                        texto("telegram.rotulo.monto") + " " + dinero(m.monto(), m.moneda()),
                        m.cuotas() == null || m.cuotas() <= 1
                                ? null : texto("telegram.rotulo.cuotas") + " " + m.cuotas(),
                        m.descripcion() == null ? null : texto("telegram.rotulo.descripcion") + " " + m.descripcion(),
                        texto("telegram.rotulo.fecha") + " " + fecha(m.fecha().atZone(zona).toLocalDate()))
                .filter(Objects::nonNull)
                .collect(Collectors.joining("\n"));
    }

    private String linea(RespuestaDelAsistente.Movimiento m, ZoneId zona) {
        return Stream.of(fecha(m.fecha().atZone(zona).toLocalDate()), tipo(m.tipo()), dinero(m.monto(), m.moneda()),
                        m.descripcion(), cuenta(m), m.categoria())
                .filter(Objects::nonNull)
                .collect(Collectors.joining(" · "));
    }

    private static String cuenta(RespuestaDelAsistente.Movimiento m) {
        return m.cuentaDestino() == null ? m.cuenta() : m.cuenta() + " → " + m.cuentaDestino();
    }

    private String tipo(String tipo) {
        return switch (tipo) {
            case "EXPENSE" -> texto("telegram.tipo.gasto");
            case "INCOME" -> texto("telegram.tipo.ingreso");
            case "TRANSFER" -> texto("telegram.tipo.transferencia");
            default -> tipo;
        };
    }

    private String rango(LocalDate desde, LocalDate hasta) {
        return texto("telegram.rango", fecha(desde), fecha(hasta));
    }

    private String totales(BigDecimal ingresos, BigDecimal gastos, BigDecimal neto, String moneda) {
        return texto("telegram.rotulo.ingresos") + " " + dinero(ingresos, moneda) + "\n"
                + texto("telegram.rotulo.gastos") + " " + dinero(gastos, moneda) + "\n"
                + texto("telegram.rotulo.neto") + " " + dinero(neto, moneda);
    }

    private String cuantos(int cuantos) {
        return cuantos == 1 ? texto("telegram.movimientos.uno") : texto("telegram.movimientos.varios", cuantos);
    }

    private String fecha(LocalDate fecha) {
        return fechas.format(fecha, idioma);
    }

    private String dinero(BigDecimal monto, String moneda) {
        return numeros.format(monto) + " " + moneda;
    }
}
