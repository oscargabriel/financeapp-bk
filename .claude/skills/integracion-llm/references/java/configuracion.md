# Configuración del modelo (Spring Boot 4)

## `application.yaml`

```yaml
llm:
  proveedor: ${LLM_PROVEEDOR:gemini}
  api-key: ${LLM_API_KEY}
  modelo: ${LLM_MODELO}
  base-url: ${LLM_BASE_URL:https://generativelanguage.googleapis.com}
  timeout: ${LLM_TIMEOUT:20s}
```

| Propiedad | Default | Por qué |
|---|---|---|
| `api-key` | Ninguno | Un secreto no tiene default; sin él, no arranca |
| `modelo` | Ninguno | Es una decisión de costo: el despliegue la toma a sabiendas |
| `base-url` | La del proveedor | Es configuración, nunca entrada del usuario: no hay superficie de SSRF. Los tests la apuntan al servidor falso |
| `timeout` | Medido | `modelo-y-costos.md`. Se sube por variable sin desplegar código |
| `proveedor` | El real | El stub se pide a sabiendas y no existe en `prod` (`stub.md`) |

La clave y el modelo son obligatorios **aunque el proveedor sea el stub**: una propiedad que solo se
exige a veces se descubre tarde, en el primer despliegue con el proveedor real.

## Propiedades validadas al arrancar

```java
@ConfigurationProperties("llm")
@Validated
public record LlmProperties(
        @NotBlank String apiKey,
        @NotBlank @Pattern(regexp = "[A-Za-z0-9._-]+") String modelo,
        @NotBlank String baseUrl,
        @NotNull Duration timeout,
        @NotBlank String proveedor) {

    @Override
    public String toString() {
        return "LlmProperties[modelo=" + modelo + ", baseUrl=" + baseUrl + ", timeout=" + timeout
                + ", proveedor=" + proveedor + "]";
    }
}
```

- Se registra con `@EnableConfigurationProperties(LlmProperties.class)` o
  `@ConfigurationPropertiesScan`, y necesita `spring-boot-starter-validation`. Como se liga siempre,
  sin importar qué adaptador cargue, la falta de la clave o del modelo tumba el arranque con un
  mensaje que nombra la propiedad.
- `@Pattern` en el modelo: va dentro de la ruta de la URL.
- `toString` sin la clave: el `toString` por defecto de un record la imprimiría en cualquier log o
  mensaje de error que lo incluya.
- Si el proyecto ya lee con `@Value("${llm.api-key}")` sin default, el efecto es parecido (falla si
  la propiedad no existe), pero solo en los beans que se crean y sin validar el formato.

## Dónde vive cada valor

| Entorno | Clave | Modelo |
|---|---|---|
| Producción | Secret store del hosting, inyectado como variable | Variable de entorno, documentada con fecha y motivo |
| Local | Archivo de configuración local ignorado por git, o variable del shell | Igual, puede diferir del de producción (se anota) |
| Tests | Constante ficticia en el test | Constante ficticia |
| Colección de API con stub | Valor ficticio que pasa el script | Valor ficticio |

El documento de despliegue del proyecto lista cada variable con su valor o su origen, y el riesgo de
promover sin crearla: con la clave sin default, un despliegue sin el secreto no arranca.

## Tests de arranque

```java
class ArranqueDelModeloTest {

    @Configuration
    @EnableConfigurationProperties(LlmProperties.class)
    static class ConfigDelModelo {
    }

    record ConsumidorDelPuerto(ModeloPort modelo) {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(ConfigDelModelo.class, GeminiModeloAdapter.class, StubModeloAdapter.class)
            .withBean(ObjectMapper.class, () -> JsonMapper.builder().build())
            .withBean(ConsumidorDelPuerto.class);

    @Test
    void sinClaveNoArranca() {
        runner.withPropertyValues("llm.proveedor=gemini", "llm.modelo=modelo-de-pruebas",
                        "llm.base-url=http://localhost", "llm.timeout=5s")
                .run(contexto -> assertThat(contexto).hasFailed());
    }

    @Test
    void elStubNoExisteEnProd() {
        runner.withInitializer(contexto -> contexto.getEnvironment().setActiveProfiles("prod"))
                .withPropertyValues("llm.proveedor=stub", "llm.api-key=x", "llm.modelo=modelo-de-pruebas",
                        "llm.base-url=http://localhost", "llm.timeout=5s")
                .run(contexto -> assertThat(contexto).hasFailed());
    }

    @Test
    void conElStubFueraDeProdArrancaSinElAdaptadorReal() {
        runner.withPropertyValues("llm.proveedor=stub", "llm.api-key=x", "llm.modelo=modelo-de-pruebas",
                        "llm.base-url=http://localhost", "llm.timeout=5s")
                .run(contexto -> assertThat(contexto).hasSingleBean(StubModeloAdapter.class)
                        .doesNotHaveBean(GeminiModeloAdapter.class));
    }
}
```

`ConsumidorDelPuerto` hace de caso de uso: sin un `ModeloPort`, el contexto no puede crearlo. Más
casos: modelo con `/` o `?` → falla; sin modelo → falla.
