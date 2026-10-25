# Sintaxis `.bru` (esencial)

## Sintaxis `.bru` (esencial)

Bloques `keyword { ... }`. Interpolación `{{var}}` desde el environment o runtime (`bru.setVar`).

| Bloque | Uso |
|---|---|
| `meta { name, type, seq }` | Nombre, tipo (`http`), orden. |
| `get/post/put/delete { url, body, auth }` | Método + URL; declara tipo de body y modo de auth. |
| `headers { }` / `query { }` | Headers y query params, `clave: valor` por línea. |
| `body:json { }` / `body:form-urlencoded { }` / `body:text { }` | Cuerpo del request. |
| `auth:basic { username / password }` / `auth:bearer { token }` | Credenciales del request. |
| `vars:pre-request { }` / `vars:post-response { }` | Variables declarativas. |
| `script:pre-request { }` / `script:post-response { }` | JS con la API `bru`, `req`, `res`. |
| `assert { }` | Aserciones: `res.status: eq 201`, `res.body.id: isDefined`. |
| `tests { }` | Tests JS estilo `test("…", () => expect(res.getStatus()).to.equal(200))`. |
| `docs { }` | Documentación markdown. |

```
meta {
  name: crear-recibo 201
  type: http
  seq: 1
}

post {
  url: {{baseUrl}}/recibos
  body: json
  auth: basic
}

auth:basic {
  username: {{user}}
  password: {{pass}}
}

body:json {
  {
    "folio": "PD-20260622000123"
  }
}

assert {
  res.status: eq 201
}
```

El environment `.bru` es un único bloque `vars { clave: valor }`.

Detalle completo de cada bloque, operadores de `assert`, `body:*`, `auth:*` y la API de scripts:
`references/bru-lang.md`.
