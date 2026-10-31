package com.oscargabriel.financeapp.compartido.infrastructure.adapter.out;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Los textos existen en los dos idiomas (FIN-189, FIN-215). Si falla, el mensaje nombra la clave, el
 * archivo y la linea: una clave en una sola de las dos listas, un {n} que no coincide, un texto vacio,
 * una clave {@code error.*}, {@code asistente.*}, {@code telegram.*} o {@code reporte.*} de src/main/java que no esta en
 * messages.properties (sin contar los nombres de {@code @ConfigurationProperties} y
 * {@code @ConditionalOnProperty}), una clave que no es de error y que nadie usa salvo la lista blanca, o
 * un literal en las constraints y en los validadores.
 */
class TextosTraducidosTest {

    private static final Path FUENTES = Path.of("src/main/java");

    private static final Pattern ARGUMENTO = Pattern.compile("\\{(\\d+)");

    private static final Pattern CLAVE_EN_EL_CODIGO = Pattern.compile("\"((?:error|asistente|telegram|reporte)\\.[a-z0-9][a-z0-9.-]*)\"");

    private static final Pattern PROPIEDAD_DE_CONFIGURACION =
            Pattern.compile("@ConfigurationProperties|@ConditionalOnProperty");

    /**
     * Claves que no son de error y que el codigo arma en tiempo de ejecucion, sin literal. Cada entrada lleva
     * su porque.
     */
    private static final Set<String> CLAVES_SIN_LITERAL = Set.of();

    /** El texto de una constraint: {@code message = "..."} en una anotacion o {@code default "..."} en la propia. */
    private static final Pattern TEXTO_DE_CONSTRAINT = Pattern.compile("\\b(?:message\\s*=|default)\\\s*\"([^\"]*)\"");

    /**
     * El texto que un validador entrega a buildConstraintViolationWithTemplate: directo, como tercer argumento
     * del auxiliar {@code error(context, campo, texto)} o como retorno de un metodo que lo calcula.
     */
    private static final Pattern TEXTO_DE_VIOLACION = Pattern.compile(
            "buildConstraintViolationWithTemplate\\(\\s*\"([^\"]*)\""
                    + "|\\berror\\(\\s*context\\s*,\\s*[^,]+,\\s*\"([^\"]*)\""
                    + "|\\breturn\\s+\"([^\"]*)\"");

    private static final Pattern ES_UNA_CLAVE = Pattern.compile("error\\.[a-z0-9][a-z0-9.-]*");

    private final Properties espanol = cargar("messages.properties");

    private final Properties ingles = cargar("messages_en.properties");

    @Test
    void losDosArchivosTienenLasMismasClaves() {
        Set<String> soloEnEspanol = new TreeSet<>(espanol.stringPropertyNames());
        soloEnEspanol.removeAll(ingles.stringPropertyNames());
        Set<String> soloEnIngles = new TreeSet<>(ingles.stringPropertyNames());
        soloEnIngles.removeAll(espanol.stringPropertyNames());

        assertThat(soloEnEspanol).as("claves que faltan en messages_en.properties").isEmpty();
        assertThat(soloEnIngles).as("claves que faltan en messages.properties").isEmpty();
    }

    @Test
    void ningunaClaveTieneElTextoVacio() {
        assertThat(vacias(espanol)).as("claves vacias en messages.properties").isEmpty();
        assertThat(vacias(ingles)).as("claves vacias en messages_en.properties").isEmpty();
    }

    @Test
    void cadaClaveLlevaLosMismosArgumentosEnLosDosIdiomas() {
        List<String> distintas = new ArrayList<>();
        for (String clave : new TreeSet<>(espanol.stringPropertyNames())) {
            if (ingles.containsKey(clave)
                    && !argumentos(espanol.getProperty(clave)).equals(argumentos(ingles.getProperty(clave)))) {
                distintas.add(clave + ": es" + argumentos(espanol.getProperty(clave))
                        + " en" + argumentos(ingles.getProperty(clave)));
            }
        }

        assertThat(distintas).as("claves con distintos {n} en los dos idiomas").isEmpty();
    }

    @Test
    void todaClaveDelCodigoExisteEnLosDosIdiomas() throws IOException {
        List<String> faltantes = new ArrayList<>();
        clavesDelCodigo().forEach((clave, sitios) -> {
            if (!espanol.containsKey(clave) || !ingles.containsKey(clave)) {
                for (String sitio : sitios) {
                    faltantes.add(clave + " (" + sitio + ")"
                            + (espanol.containsKey(clave) ? " falta en messages_en.properties"
                                    : " falta en messages.properties"));
                }
            }
        });

        assertThat(faltantes).as("claves usadas en el codigo sin texto").isEmpty();
    }

    @Test
    void todaClaveQueNoEsDeErrorSeUsaEnElCodigo() throws IOException {
        Set<String> sinUso = new TreeSet<>();
        for (String clave : espanol.stringPropertyNames()) {
            if (!clave.startsWith("error.")) {
                sinUso.add(clave);
            }
        }
        sinUso.removeAll(clavesDelCodigo().keySet());
        sinUso.removeAll(CLAVES_SIN_LITERAL);

        assertThat(sinUso).as("claves de messages.properties que ningun literal del codigo usa").isEmpty();
    }

    /**
     * Cada clave literal de src/main/java con los {@code archivo:linea} donde aparece. Se saltan las lineas con
     * {@code @ConfigurationProperties} o {@code @ConditionalOnProperty}: ahi el literal es el nombre de una propiedad.
     */
    private static Map<String, List<String>> clavesDelCodigo() throws IOException {
        Map<String, List<String>> claves = new TreeMap<>();
        try (Stream<Path> archivos = Files.walk(FUENTES)) {
            for (Path archivo : archivos.filter(p -> p.toString().endsWith(".java")).toList()) {
                List<String> lineas = Files.readAllLines(archivo, StandardCharsets.UTF_8);
                for (int i = 0; i < lineas.size(); i++) {
                    if (PROPIEDAD_DE_CONFIGURACION.matcher(lineas.get(i)).find()) {
                        continue;
                    }
                    Matcher m = CLAVE_EN_EL_CODIGO.matcher(lineas.get(i));
                    while (m.find()) {
                        claves.computeIfAbsent(m.group(1), k -> new ArrayList<>()).add(archivo + ":" + (i + 1));
                    }
                }
            }
        }
        return claves;
    }

    /** Un texto que se quedo en espanol dentro de una constraint: no tiene idioma ni traduccion. */
    @Test
    void ningunTextoDeConstraintQuedaSinConvertirEnClave() throws IOException {
        List<String> literales = new ArrayList<>();
        try (Stream<Path> archivos = Files.walk(FUENTES)) {
            for (Path archivo : archivos.filter(p -> p.toString().endsWith(".java")).toList()) {
                String contenido = Files.readString(archivo, StandardCharsets.UTF_8);
                Matcher m = TEXTO_DE_CONSTRAINT.matcher(contenido);
                while (m.find()) {
                    if (!ES_UNA_CLAVE.matcher(m.group(1)).matches()) {
                        int linea = contenido.substring(0, m.start()).split("\n", -1).length;
                        literales.add("\"" + m.group(1) + "\" (" + archivo + ":" + linea + ")");
                    }
                }
            }
        }

        assertThat(literales).as("message o default de una constraint que no es una clave error.…").isEmpty();
    }

    /** Un literal que llega a buildConstraintViolationWithTemplate sin ser clave: sale en espanol en cualquier idioma. */
    @Test
    void ningunaViolacionDeUnValidadorLlevaUnLiteralQueNoSeaClave() throws IOException {
        List<String> literales = new ArrayList<>();
        try (Stream<Path> archivos = Files.walk(FUENTES)) {
            for (Path archivo : archivos.filter(p -> p.toString().endsWith(".java")).toList()) {
                String contenido = Files.readString(archivo, StandardCharsets.UTF_8);
                if (!contenido.contains("buildConstraintViolationWithTemplate(")) {
                    continue;
                }
                Matcher m = TEXTO_DE_VIOLACION.matcher(contenido);
                while (m.find()) {
                    for (int grupo = 1; grupo <= 3; grupo++) {
                        String texto = m.group(grupo);
                        if (texto != null && !ES_UNA_CLAVE.matcher(texto).matches()) {
                            int linea = contenido.substring(0, m.start(grupo)).split("\n", -1).length;
                            literales.add("\"" + texto + "\" (" + archivo + ":" + linea + ")");
                        }
                    }
                }
            }
        }

        assertThat(literales).as("texto de una violacion que no es una clave error.…").isEmpty();
    }

    private static List<String> vacias(Properties textos) {
        return textos.stringPropertyNames().stream()
                .filter(clave -> textos.getProperty(clave).isBlank())
                .sorted()
                .toList();
    }

    private static Set<String> argumentos(String texto) {
        Set<String> indices = new TreeSet<>();
        Matcher m = ARGUMENTO.matcher(texto);
        while (m.find()) {
            indices.add(m.group(1));
        }
        return indices;
    }

    private static Properties cargar(String nombre) {
        Properties propiedades = new Properties();
        try (InputStream entrada = TextosTraducidosTest.class.getClassLoader().getResourceAsStream(nombre);
                Reader lector = new InputStreamReader(entrada, StandardCharsets.UTF_8)) {
            propiedades.load(lector);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo leer " + nombre, e);
        }
        return propiedades;
    }
}
