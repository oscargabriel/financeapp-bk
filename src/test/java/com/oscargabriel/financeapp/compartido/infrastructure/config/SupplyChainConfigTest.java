package com.oscargabriel.financeapp.compartido.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

class SupplyChainConfigTest {

    private static final Path WORKFLOW_PATH = Path.of(".github/workflows/verificacion.yml");
    private static final Path DEPENDABOT_PATH = Path.of(".github/dependabot.yml");
    private static final Path DOCKERFILE_PATH = Path.of("deployment/Dockerfile");
    private static final Path CLOUDBUILD_PATH = Path.of("deployment/cloudbuild.yaml");

    private static final Pattern FROM_PATTERN = Pattern.compile("^\\s*FROM\\s+(?:--platform=\\S+\\s+)?(\\S+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern DOCKERFILE_IMAGE_DIGEST_PATTERN = Pattern.compile("^[^\\s:@]+:[^\\s@]+@sha256:[0-9a-f]{64}$");
    private static final Pattern IMAGE_DIGEST_PATTERN = Pattern.compile("^[^\\s@]+@sha256:[0-9a-f]{64}$");
    private static final Pattern USES_LINE_PATTERN = Pattern.compile("^\\s*(?:-\\s*)?uses:\\s*(.+?)\\s*$");
    private static final Pattern WORKFLOW_USES_PATTERN = Pattern.compile("^[a-zA-Z0-9_.-]+/[a-zA-Z0-9_.-]+(?:/[a-zA-Z0-9_.-]+)*@[0-9a-f]{40}\\s+#\\s+v\\d+(?:\\.\\d+)*.*$");

    @BeforeEach
    void omitirDentroDeDockerBuild() {
        assumeTrue(Files.exists(WORKFLOW_PATH), "Omitido dentro de docker build donde .dockerignore excluye .github/ y deployment/");
    }

    @Test
    void dockerfileFijaTodasLasImagenesBasePorDigest() throws IOException {
        List<String> imagenesFrom = Files.readAllLines(DOCKERFILE_PATH).stream()
                .map(FROM_PATTERN::matcher)
                .filter(Matcher::find)
                .map(m -> m.group(1))
                .toList();

        assertThat(imagenesFrom).isNotEmpty();
        assertThat(imagenesFrom).allSatisfy(imagen ->
                assertThat(imagen).matches(DOCKERFILE_IMAGE_DIGEST_PATTERN));
    }

    @Test
    @SuppressWarnings("unchecked")
    void cloudBuildFijaTodasLasImagenesPorDigest() throws IOException {
        Map<String, Object> config = new Yaml().load(Files.readString(CLOUDBUILD_PATH));
        List<Map<String, Object>> steps = (List<Map<String, Object>>) config.get("steps");

        assertThat(steps).isNotEmpty();
        assertThat(steps).allSatisfy(step -> {
            String name = (String) step.get("name");
            assertThat(name).isNotNull().matches(IMAGE_DIGEST_PATTERN);
        });
    }

    @Test
    void workflowFijaTodasLasActionsPorCommitShaConComentario() throws IOException {
        List<String> acciones = Files.readAllLines(WORKFLOW_PATH).stream()
                .filter(linea -> !linea.stripLeading().startsWith("#"))
                .map(USES_LINE_PATTERN::matcher)
                .filter(Matcher::find)
                .map(m -> m.group(1))
                .toList();

        assertThat(acciones).isNotEmpty();
        assertThat(acciones).allSatisfy(accion ->
                assertThat(accion).matches(WORKFLOW_USES_PATTERN));
    }

    @Test
    @SuppressWarnings("unchecked")
    void workflowIncluyeJobTrivyConSeveridadEIgnoreUnfixed() throws IOException {
        Map<String, Object> workflow = new Yaml().load(Files.readString(WORKFLOW_PATH));
        Map<String, Object> jobs = (Map<String, Object>) workflow.get("jobs");
        assertThat(jobs).containsKey("seguridad");

        Map<String, Object> jobSeguridad = (Map<String, Object>) jobs.get("seguridad");
        List<Map<String, Object>> steps = (List<Map<String, Object>>) jobSeguridad.get("steps");
        assertThat(steps).isNotEmpty();

        int bootJarIndex = -1;
        int trivyIndex = -1;
        Map<String, Object> trivyStep = null;

        for (int i = 0; i < steps.size(); i++) {
            Map<String, Object> step = steps.get(i);
            Object run = step.get("run");
            if (run instanceof String runCmd && runCmd.contains("./gradlew bootJar")) {
                bootJarIndex = i;
            }
            Object uses = step.get("uses");
            if (uses instanceof String usesStr && usesStr.startsWith("aquasecurity/trivy-action@")) {
                trivyIndex = i;
                trivyStep = step;
            }
        }

        assertThat(bootJarIndex).isGreaterThanOrEqualTo(0);
        assertThat(trivyIndex).isGreaterThan(bootJarIndex);
        assertThat(trivyStep).isNotNull();

        Map<String, Object> with = (Map<String, Object>) trivyStep.get("with");
        assertThat(with)
                .containsEntry("scan-type", "fs")
                .containsEntry("scan-ref", "build/libs")
                .containsEntry("scanners", "vuln")
                .containsEntry("severity", "CRITICAL,HIGH")
                .containsEntry("ignore-unfixed", true)
                .containsEntry("exit-code", "1");
    }

    @Test
    @SuppressWarnings("unchecked")
    void dependabotConfiguraGithubActionsYDockerSinGradle() throws IOException {
        assertThat(DEPENDABOT_PATH).exists();
        assertThat(Path.of("gradle.lockfile")).doesNotExist();

        Map<String, Object> config = new Yaml().load(Files.readString(DEPENDABOT_PATH));
        assertThat(config.get("version")).isEqualTo(2);

        List<Map<String, Object>> updates = (List<Map<String, Object>>) config.get("updates");
        assertThat(updates).isNotEmpty();
        assertThat(updates)
                .extracting(update -> update.get("package-ecosystem"))
                .doesNotContain("gradle")
                .containsExactlyInAnyOrder("github-actions", "docker");

        assertThat(updates).anySatisfy(update -> {
            assertThat(update.get("package-ecosystem")).isEqualTo("github-actions");
            assertThat(update.get("directory")).isEqualTo("/");
            assertThat(update.get("target-branch")).isEqualTo("dev");
            assertThat((Map<String, Object>) update.get("schedule")).containsEntry("interval", "weekly");
        });

        assertThat(updates).anySatisfy(update -> {
            assertThat(update.get("package-ecosystem")).isEqualTo("docker");
            assertThat(update.get("directory")).isEqualTo("/deployment");
            assertThat(update.get("target-branch")).isEqualTo("dev");
            assertThat((Map<String, Object>) update.get("schedule")).containsEntry("interval", "weekly");
        });
    }
}
