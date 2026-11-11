package com.oscargabriel.financeapp;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.oscargabriel.financeapp.compartido.domain.port.out.TextoTraducidoPort;
import com.oscargabriel.financeapp.core.domain.port.in.DescribeSharingPort;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.tngtech.archunit.lang.CompositeArchRule;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.RestController;

final class ReglasDeArquitectura {

	// Tipos que un controller puede tener ademas de su port de entrada, cada uno con su motivo.
	// Los primitivos tambien se permiten: son un valor de configuracion con @Value.
	private static final Map<Class<?>, String> PERMITIDOS = Map.of(
			DescribeSharingPort.class,
			"transversal, decision del epic del 26-10-2026; no cuenta para el maximo de un port",
			Clock.class,
			"la respuesta de un movimiento se arma con el instante actual y AGENTS.md pide inyectar el Clock",
			TextoTraducidoPort.class,
			"el 200 del lote de aprobacion lleva los errores de cada pendiente no aprobado, "
					+ "que no pasan por WebExceptionHandler, en el idioma de la peticion");

	private ReglasDeArquitectura() {
	}

	static ArchRule modulosAislados(String raiz) {
		return CompositeArchRule
				.of(sinDependencias(raiz, "core", "ia", "telegram", "reportes", "puente"))
				.and(sinDependencias(raiz, "ia", "core", "telegram", "reportes", "puente"))
				.and(sinDependencias(raiz, "telegram", "core", "ia", "reportes", "puente"))
				.and(sinDependencias(raiz, "reportes", "core", "ia", "telegram", "puente"))
				.and(sinDependencias(raiz, "compartido", "core", "ia", "telegram", "reportes", "puente"));
	}

	private static ArchRule sinDependencias(String raiz, String modulo, String... prohibidos) {
		String[] paquetes = new String[prohibidos.length];
		for (int i = 0; i < prohibidos.length; i++) {
			paquetes[i] = raiz + "." + prohibidos[i] + "..";
		}
		return noClasses().that().resideInAPackage(raiz + "." + modulo + "..")
				.should().dependOnClassesThat().resideInAnyPackage(paquetes)
				.as("el modulo " + modulo + " no depende de " + String.join(", ", prohibidos));
	}

	static ArchRule capasSinSpringWeb(String raiz) {
		return CompositeArchRule
				.of(noClasses().that().resideInAPackage(raiz + "..domain..")
						.should().dependOnClassesThat().resideInAPackage("org.springframework..")
						.as("domain no depende de Spring"))
				.and(noClasses().that().resideInAPackage(raiz + "..application..")
						.should().dependOnClassesThat()
						.resideInAnyPackage("org.springframework.http..", "org.springframework.web..")
						.as("application no depende de la capa web de Spring"));
	}

	static ArchRule soloElHasherUsaElPasswordEncoder(String raiz) {
		return noClasses().that().resideInAPackage(raiz + "..")
				.and().resideOutsideOfPackages("..infrastructure.adapter.out.security..", "..infrastructure.config..")
				.should().dependOnClassesThat()
				.haveFullyQualifiedName("org.springframework.security.crypto.password.PasswordEncoder")
				.as("solo el adapter del hasher usa el PasswordEncoder");
	}

	static ArchRule controllersConUnPort(String raiz) {
		return classes().that().areAnnotatedWith(RestController.class).and().resideInAPackage(raiz + "..")
				.should(dependerDeUnSoloPort())
				.as("cada controller depende de un solo port de entrada");
	}

	private static ArchCondition<JavaClass> dependerDeUnSoloPort() {
		return new ArchCondition<>("depender de un solo port de entrada") {
			@Override
			public void check(JavaClass controller, ConditionEvents events) {
				List<String> ports = new ArrayList<>();
				for (JavaField campo : controller.getFields()) {
					if (campo.getModifiers().contains(JavaModifier.STATIC)) {
						continue;
					}
					JavaClass tipo = campo.getRawType();
					if (tipo.isPrimitive() || PERMITIDOS.keySet().stream().anyMatch(tipo::isEquivalentTo)) {
						continue;
					}
					if (tipo.getPackageName().endsWith(".domain.port.in")) {
						ports.add(tipo.getSimpleName());
					} else {
						events.add(SimpleConditionEvent.violated(campo, "%s: el campo %s es de tipo %s, que no es un "
								.formatted(controller.getSimpleName(), campo.getName(), tipo.getName())
								+ "port de entrada ni esta en PERMITIDOS"));
					}
				}
				if (ports.size() > 1) {
					events.add(SimpleConditionEvent.violated(controller, "%s depende de %d ports de entrada: %s"
							.formatted(controller.getSimpleName(), ports.size(), ports)));
				}
			}
		};
	}
}
