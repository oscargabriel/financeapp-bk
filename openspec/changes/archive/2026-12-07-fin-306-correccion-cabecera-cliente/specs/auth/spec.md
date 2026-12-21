## MODIFIED Requirements

### Requirement: La IP del límite es la que ve la plataforma
El cliente del límite SHALL identificarse por la cabecera `X-Financeapp-Cliente` si llega una sola
vez con 43 caracteres base64url sin relleno (`[A-Za-z0-9_-]`). Si falta, viene repetida o está mal
formada, SHALL ignorarse sin error y usar el último valor de `X-Forwarded-For`, o la dirección remota
de la conexión si esa cabecera no viene. Los valores anteriores de `X-Forwarded-For` MUST NOT cambiar
el identificador.

#### Scenario: Cabecera de cliente válida detrás de la misma IP
- **WHEN** un correo acumula cinco fallos con una `X-Forwarded-For` y un valor válido de `X-Financeapp-Cliente`, y luego intenta el mismo correo con la misma `X-Forwarded-For` pero otro valor válido de `X-Financeapp-Cliente`
- **THEN** el primer cliente recibe 429 y el segundo recibe 401 con `INVALID_CREDENTIALS`

#### Scenario: Cabecera de cliente mal formada o repetida cae a la IP
- **WHEN** un correo acumula cinco fallos con una `X-Forwarded-For` y una cabecera `X-Financeapp-Cliente` mal formada (longitud distinta de 43, caracteres fuera de base64url, en blanco o repetida) y vuelve a intentar con la misma `X-Forwarded-For` sin `X-Financeapp-Cliente`
- **THEN** la cabecera mal formada se ignora sin error 400 y el sexto intento recibe 429

#### Scenario: Cabecera con valores del cliente
- **WHEN** llegan cinco fallos del mismo correo sin `X-Financeapp-Cliente`, con `X-Forwarded-For` de primer valor distinto cada vez y el mismo último valor, y un sexto intento
- **THEN** el sexto recibe 429

#### Scenario: Sin la cabecera
- **WHEN** llegan cinco fallos del mismo correo sin `X-Financeapp-Cliente` ni `X-Forwarded-For` desde la misma conexión, y un sexto intento
- **THEN** el sexto recibe 429
