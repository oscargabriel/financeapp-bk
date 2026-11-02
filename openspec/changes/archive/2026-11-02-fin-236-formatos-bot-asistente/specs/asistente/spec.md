# Spec Delta

## ADDED Requirements

### Requirement: Formato de las fechas de la respuesta
Las fechas dentro de `message`, también los `from` y `to` de una consulta y las de la aclaración de un
rango invertido, SHALL salir en el `dateFormat` guardado del usuario, leído en cada petición: `dmy`
como `dd/MM/yyyy`, `mdy` como `MM/dd/yyyy`, `iso` como `yyyy-MM-dd` y `dmy-text` como `dd/MMM/yyyy`,
con el mes en el idioma del usuario y sin punto. Las fechas de `group`, `report` y `balance` SHALL NOT
cambiar. La misma regla SHALL valer en el chat web y en Telegram.

#### Scenario: Rango con dmy
- **WHEN** un usuario con idioma `es` y `dateFormat` `dmy` consulta el saldo del 2026-10-01 al 2026-10-31
- **THEN** `message` empieza por «Del 01/10/2026 al 31/10/2026:» y `balance.from` es `2026-10-01`

#### Scenario: Rango con mdy
- **WHEN** un usuario con `dateFormat` `mdy` consulta sus movimientos del 2026-10-01 al 2026-10-31
- **THEN** `message` nombra `10/01/2026` y `10/31/2026` y `report.from` es `2026-10-01`

#### Scenario: Rango con iso
- **WHEN** un usuario con `dateFormat` `iso` consulta el saldo del 2026-10-01 al 2026-10-31
- **THEN** `message` nombra `2026-10-01` y `2026-10-31`

#### Scenario: Mes en texto en español
- **WHEN** un usuario con idioma `es` y `dateFormat` `dmy-text` consulta el saldo del 2026-11-02 al 2026-11-03
- **THEN** `message` empieza por «Del 02/nov/2026 al 03/nov/2026:»

#### Scenario: Mes en texto en inglés
- **WHEN** un usuario con idioma `en` y `dateFormat` `dmy-text` consulta el saldo del 2026-11-02 al 2026-11-03
- **THEN** `message` empieza por «From 02/Nov/2026 to 03/Nov/2026:»

#### Scenario: Ningún mes lleva punto
- **WHEN** un usuario con idioma `es` y `dateFormat` `dmy-text` consulta un rango de septiembre
- **THEN** el mes de `message` no lleva punto

#### Scenario: Rango invertido
- **WHEN** un usuario con `dateFormat` `dmy-text` e idioma `es` pide un rango del 2026-11-03 al 2026-11-02
- **THEN** la aclaración nombra `03/nov/2026` y `02/nov/2026`

#### Scenario: Cambiar el formato vale desde la petición siguiente
- **WHEN** un usuario cambia su `dateFormat` con `PATCH /api/users/me` y después consulta el saldo
- **THEN** `message` sale con el formato nuevo

#### Scenario: La misma respuesta por Telegram
- **WHEN** un usuario con `dateFormat` `dmy-text` escribe por su chat vinculado un mensaje con un rango invertido
- **THEN** el bot envía la aclaración con las fechas en ese formato

## MODIFIED Requirements

### Requirement: Formato de los montos de la respuesta
Los montos dentro de `message` SHALL salir con el `numberFormat` guardado del usuario, leído en cada
petición y sin importar su idioma: `dot-comma` como `1.234.567,89` y `comma-dot` como `1,234,567.89`,
con hasta cuatro decimales y seguidos del código de la moneda. Los montos de `group`, `report` y
`balance` SHALL NOT cambiar.

#### Scenario: Monto de un usuario en español
- **WHEN** un usuario con idioma `es` y `numberFormat` `dot-comma` registra un gasto de 20000.5 en COP
- **THEN** `message` nombra «20.000,5 COP» y el `amount` del movimiento es 20000.5

#### Scenario: Monto de un usuario en inglés
- **WHEN** un usuario con idioma `en` y `numberFormat` `comma-dot` registra un gasto de 20000.5 en COP
- **THEN** `message` nombra «20,000.5 COP» y el `amount` del movimiento es 20000.5

#### Scenario: El formato no sigue al idioma
- **WHEN** un usuario con idioma `en` y `numberFormat` `dot-comma` registra un gasto de 20000.5 en COP
- **THEN** `message` sale en inglés y nombra «20.000,5 COP»

#### Scenario: Usuario sin preferencias guardadas
- **WHEN** no se encuentran las preferencias del usuario al atender un mensaje
- **THEN** `message` sale en español, con `dmy` y `dot-comma`
