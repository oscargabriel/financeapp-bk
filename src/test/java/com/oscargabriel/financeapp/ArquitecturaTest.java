package com.oscargabriel.financeapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ArquitecturaTest {

	private static final String RAIZ = "com.oscargabriel.financeapp";
	private static final String RAIZ_EJEMPLOS = "com.oscargabriel.ejemplos.arquitectura";

	private static final JavaClasses APLICACION = new ClassFileImporter()
			.withImportOption(new ImportOption.DoNotIncludeTests())
			.importPackages(RAIZ);

	@Test
	void losModulosNoSeImportanEntreSi() {
		ReglasDeArquitectura.modulosAislados(RAIZ).check(APLICACION);
	}

	@Test
	void elDominioNoUsaSpringYLaAplicacionNoUsaLaCapaWeb() {
		ReglasDeArquitectura.capasSinSpringWeb(RAIZ).check(APLICACION);
	}

	@Test
	void cadaControllerDependeDeUnSoloPort() {
		ReglasDeArquitectura.controllersConUnPort(RAIZ).check(APLICACION);
	}

	@Test
	void soloElAdapterDelHasherUsaElPasswordEncoder() {
		ReglasDeArquitectura.soloElHasherUsaElPasswordEncoder(RAIZ).check(APLICACION);
	}

	@Nested
	class Ejemplos {

		private final JavaClasses ejemplos = new ClassFileImporter().importPackages(RAIZ_EJEMPLOS);

		private String violaciones(ArchRule regla) {
			var error = assertThatThrownBy(() -> regla.allowEmptyShould(true).check(ejemplos))
					.isInstanceOf(AssertionError.class);
			return error.actual().getMessage();
		}

		@Test
		void modulosDetectaCoreQueUsaIaYCompartidoQueUsaCore() {
			String mensaje = violaciones(ReglasDeArquitectura.modulosAislados(RAIZ_EJEMPLOS));

			assertThat(mensaje).contains("CoreQueUsaIa", "CompartidoQueUsaCore");
			assertThat(mensaje).doesNotContain("PuenteQueUsaCoreEIa");
		}

		@Test
		void capasDetectaSpringEnElDominioYWebEnLaAplicacion() {
			String mensaje = violaciones(ReglasDeArquitectura.capasSinSpringWeb(RAIZ_EJEMPLOS));

			assertThat(mensaje).contains("DominioConSpring", "AplicacionConWeb");
		}

		@Test
		void passwordEncoderDetectaUnCasoDeUsoQueLoInyecta() {
			String mensaje = violaciones(ReglasDeArquitectura.soloElHasherUsaElPasswordEncoder(RAIZ_EJEMPLOS));

			assertThat(mensaje).contains("AplicacionConPasswordEncoder");
		}

		@Test
		void controllersDetectaDosPortsYUnAdapter() {
			String mensaje = violaciones(ReglasDeArquitectura.controllersConUnPort(RAIZ_EJEMPLOS));

			assertThat(mensaje).contains("ControllerConDosPorts", "ControllerConAdapter");
			assertThat(mensaje).doesNotContain("ControllerConUnPort");
		}
	}
}
