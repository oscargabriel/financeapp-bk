package com.oscargabriel.financeapp.ia.infrastructure.adapter.out.assistant;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.ia.domain.model.AssistantContext;
import com.oscargabriel.financeapp.ia.domain.model.AssistantDecision;
import com.oscargabriel.financeapp.ia.domain.model.AssistantMessage;
import com.oscargabriel.financeapp.ia.domain.port.out.AssistantModelPort;

import lombok.AllArgsConstructor;
import reactor.core.publisher.Mono;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * El modelo de mentira con el que bruno/ ejerce todo lo que va despues de Gemini (design.md de FA-77,
 * decision 7). Entiende "<funcion> <json de argumentos>", una llamada por linea como las varias partes functionCall de
 * Gemini (FIN-58); el json puede seguir en las lineas siguientes. Un texto que no empieza por una funcion es una
 * respuesta sin funcion. Con el perfil prod no existe aunque se pida, y entonces no hay adapter y no arranca.
 *
 * "completar <json>" simula lo que Gemini hace con la aclaracion pendiente (design.md de FIN-136, decision 7): repite
 * los movimientos guardados con los campos del json sobrescritos en cada uno, con los nombres de funciones.json. Sin
 * aclaracion pendiente es una respuesta sin funcion. No es una funcion del modelo: va sola, sin otras lineas.
 *
 * Una linea "--- sin grupo ---" parte el texto en dos respuestas (design.md de FIN-274, decision 5): lo de antes responde
 * cuando el contexto trae un grupo recordado y lo de despues cuando no lo trae. Sin la linea responde lo mismo en los dos
 * casos.
 *
 * El archivo de un mensaje no lo mira (design.md de FIN-57, decision 6): solo el texto, y sin texto no hay funcion. Lo
 * que el modelo real hace con un audio o una imagen esta en docs/verificaciones-manuales.md.
 */
@Component
@Profile("!prod")
@ConditionalOnProperty(name = "asistente.proveedor", havingValue = "stub")
@AllArgsConstructor
public class StubAssistantAdapter implements AssistantModelPort {

    private static final String COMPLETAR = "completar";
    private static final String SIN_GRUPO = "--- sin grupo ---";

    private final ObjectMapper json;

    @Override
    public Mono<AssistantDecision> interpretar(AssistantMessage mensaje, AssistantContext contexto) {
        if (mensaje.texto() == null) {
            return Mono.just(new AssistantDecision.SinFuncion());
        }
        return Mono.fromCallable(() -> decision(mensaje.texto().strip(), contexto)).onErrorMap(e -> new DomainException(ErrorCategory.UPSTREAM_FAILURE, ErrorCodes.EXTERNAL_SERVICE_ERROR,
                "error.asistente.no-disponible", "server", e));
    }

    private AssistantDecision decision(String textoCompleto, AssistantContext contexto) {
        String texto = segunElGrupo(textoCompleto, contexto);
        if (!texto.startsWith(COMPLETAR)) {
            return FuncionesDelAsistente.decision(llamadas(texto));
        }
        if (contexto.pendiente() == null) {
            return new AssistantDecision.SinFuncion();
        }
        String args = texto.substring(COMPLETAR.length());
        ObjectNode cambios = args.isBlank() ? json.createObjectNode() : (ObjectNode) json.readTree(args);
        return new AssistantDecision.CrearMovimientos(contexto.pendiente().movimientos().stream()
                .map(movimiento -> {
                    ObjectNode completo = json.valueToTree(FuncionesDelAsistente.argumentos(movimiento));
                    completo.setAll(cambios);
                    return FuncionesDelAsistente.movimiento(completo);
                })
                .toList());
    }

    /** Con la linea separadora, lo de antes responde si el contexto trae grupo y lo de despues si no (FIN-274). */
    private static String segunElGrupo(String texto, AssistantContext contexto) {
        String[] partes = texto.split("(?m)^\\s*" + SIN_GRUPO + "\\s*$", 2);
        if (partes.length < 2) {
            return texto;
        }
        return (contexto.grupo().isEmpty() ? partes[1] : partes[0]).strip();
    }

    /** Una linea que empieza por una funcion abre una llamada; las demas siguen el json de la anterior. */
    private List<FuncionesDelAsistente.Llamada> llamadas(String texto) {
        List<String[]> abiertas = new ArrayList<>();
        for (String linea : texto.strip().split("\\R")) {
            String[] partes = linea.strip().split("\\s+", 2);
            if (FuncionesDelAsistente.existe(partes[0])) {
                abiertas.add(new String[] {partes[0], partes.length > 1 ? partes[1] : ""});
            } else if (abiertas.isEmpty()) {
                return List.of();
            } else {
                String[] ultima = abiertas.getLast();
                ultima[1] = ultima[1] + "\n" + linea;
            }
        }
        return abiertas.stream()
                .map(l -> new FuncionesDelAsistente.Llamada(l[0],
                        l[1].isBlank() ? json.createObjectNode() : json.readTree(l[1])))
                .toList();
    }
}
