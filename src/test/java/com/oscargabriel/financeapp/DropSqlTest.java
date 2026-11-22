package com.oscargabriel.financeapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class DropSqlTest {

	private static final Path SCHEMA = Path.of("docs/database/schema.sql");
	private static final Path DROP = Path.of("docs/database/drop.sql");

	private static final Pattern COMENTARIO = Pattern.compile("--[^\\r\\n]*");
	private static final Pattern CREA = Pattern.compile(
			"CREATE\\s+(?:OR\\s+REPLACE\\s+)?(TABLE|VIEW|FUNCTION)\\s+finance\\.(\\w+)",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern BORRA = Pattern.compile(
			"DROP\\s+(TABLE|VIEW|FUNCTION)\\s+IF\\s+EXISTS\\s+finance\\.(\\w+)",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern CASCADE = Pattern.compile("\\bCASCADE\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern DROP_SCHEMA = Pattern.compile(
			"DROP\\s+SCHEMA\\s+IF\\s+EXISTS\\s+finance\\s*;", Pattern.CASE_INSENSITIVE);

	@Test
	void borraLasMismasTablasVistasYFuncionesQueCreaElEsquema() throws IOException {
		assumirScripts();

		List<String> creados = objetos(CREA, sinComentarios(SCHEMA));
		List<String> borrados = objetos(BORRA, sinComentarios(DROP));

		assertThat(creados).anyMatch(o -> o.startsWith("TABLE "));
		assertThat(creados).anyMatch(o -> o.startsWith("VIEW "));
		assertThat(creados).anyMatch(o -> o.startsWith("FUNCTION "));
		assertThat(borrados).containsExactlyInAnyOrderElementsOf(creados);
	}

	@Test
	void borraElEsquemaSinCascade() throws IOException {
		assumirScripts();

		String drop = sinComentarios(DROP);

		assertThat(DROP_SCHEMA.matcher(drop).find()).as("DROP SCHEMA IF EXISTS finance;").isTrue();
		assertThat(CASCADE.matcher(drop).find()).as("CASCADE fuera de los comentarios").isFalse();
	}

	private static void assumirScripts() {
		assumeTrue(Files.exists(SCHEMA), "docs/ no está en este contexto (docker build)");
		assumeTrue(Files.exists(DROP), "drop.sql es personal y no se versiona: no está en un clon limpio");
	}

	private static String sinComentarios(Path archivo) throws IOException {
		return COMENTARIO.matcher(Files.readString(archivo, StandardCharsets.UTF_8)).replaceAll("");
	}

	private static List<String> objetos(Pattern patron, String sql) {
		List<String> objetos = new ArrayList<>();
		Matcher m = patron.matcher(sql);
		while (m.find()) {
			objetos.add(m.group(1).toUpperCase() + " " + m.group(2).toLowerCase());
		}
		return objetos;
	}
}
