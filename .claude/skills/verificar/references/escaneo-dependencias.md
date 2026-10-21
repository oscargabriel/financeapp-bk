# Escaneo de dependencias (opcional — OWASP A06)

## Escaneo de dependencias (opcional — OWASP A06)

Correr SOLO cuando el usuario lo pida o al agregar dependencias nuevas, no en cada verificación (la
primera corrida descarga la base NVD y tarda varios minutos). Requiere el plugin
`org.owasp.dependencycheck` en `build.gradle`:

```
.\gradlew.bat dependencyCheckAnalyze
```

(umbral en el build script: `dependencyCheck { failBuildOnCVSS = 7 }`)

- Para corridas frecuentes, configurar una API key de NVD (`nvd.api.key`); sin ella el rate limit
  hace la actualización muy lenta.
- Reportar: dependencias con CVEs ≥ 7, versión afectada y versión corregida sugerida.
- Los falsos positivos se suprimen con un `suppression.xml` referenciado en la config del plugin.
