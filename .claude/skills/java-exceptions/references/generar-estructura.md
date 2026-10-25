# Generar la estructura completa

## Generar la estructura completa

Recabar el paquete base (ej. `mx.com.miempresa.api`), el sub-paquete de infraestructura donde irá
el handler y los códigos de error propios del dominio. Generar los 6 archivos en este orden:
`ErrorDetail` → `ErrorResponse` → `ErrorCodes` → `BadRequestException` →
`ResourcesWebPropertiesConfig` → `WebExceptionHandler`, adaptados a esos paquetes.

Dependencia requerida (incluye `WebProperties` y WebFlux):

```xml
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-webflux</artifactId>
</dependency>
```

Y `@Order(Ordered.HIGHEST_PRECEDENCE)` en el handler, o el handler por defecto de Spring
intercepta primero.
