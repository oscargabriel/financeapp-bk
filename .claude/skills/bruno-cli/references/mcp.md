# El MCP oficial de Bruno (todavía no se usa)

## El MCP oficial (todavía no se usa)

Existe `usebruno/bruno-mcp` en la organización oficial: paquete `@usebruno/mcp` 0.1.0, MIT.
Verificado el 21-09-2026 — **no está publicado en npm**, 0 releases, 2 commits, sin tests. Se
instala clonando y compilando (`npm run build`, apuntar al `dist/index.js`). Empaqueta
`@usebruno/cli` 4.0.0, una minor por detrás del CLI instalado.

Expone cuatro herramientas, todas de lectura o ejecución: `list_collections`, `list_requests`,
`get_request`, `execute_request`. Reconoce `opencollection.yml`, así que el formato YAML lo entiende.

No sustituye a esta skill, por dos razones:

- **No escribe.** Ninguna herramienta crea ni edita requests. La sintaxis y las convenciones de las
  secciones siguientes siguen siendo trabajo de archivo.
- **`execute_request` corre un request por llamada**, cada una en su propio proceso `bru run`. Las
  variables de runtime no sobreviven entre llamadas: una colección que encadena con `bru.setVar`
  —financeapp-bk saca `accessToken` de `auth/login` y lo hereda en la raíz— responde 401 salvo que
  se le pase el token a mano por el parámetro `variables`. Tampoco hay equivalente de `bru run . -r`,
  ni `--bail`, ni reporters, ni tags.

Revisitar cuando publiquen `@usebruno/mcp` en npm o corten el primer tag.
