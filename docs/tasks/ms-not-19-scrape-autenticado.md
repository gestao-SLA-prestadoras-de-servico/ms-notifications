# MS-NOT-19 — Scrape autenticado e limpeza da observabilidade

Acompanha a [observabilidade-09](https://github.com/gestao-SLA-prestadoras-de-servico/backend/blob/feat/observability/docs/tasks/observabilidade/observabilidade-09-correcoes-revisao.md) do backend.

| Critério | Implementação |
|---|---|
| Métricas com token | `/actuator/prometheus` exige a autoridade `metrics.read`, concedida só pela role de client `resource_access.flowsla-metrics.roles`. Antes, o endpoint era `permitAll` e a proteção dependia só da rede e do proxy. |
| Separação de acessos | Papéis do realm (`TECNICO`, `GESTOR`) continuam valendo só para `/notificacoes`. A conta de métricas recebe 403 na API, e um gestor recebe 403 nas métricas. |
| Validação do token | A mesma do resto da API: emissor, JWKS, audiência `ms-notificacoes`, `sub` e `exp`. O client `flowsla-metrics` do realm do backend ganhou o mapper dessa audiência. |
| Testes de carga e resiliência | `EscalabilidadeIT` e `ResilienciaProcessosIT` leem as métricas com um token assinado por `MetricasTeste`, que serve o JWKS no próprio container pelo `jdk.httpserver` do JRE, sem Keycloak nem container extra. |
| Keycloak real | O realm de teste ganhou o client `flowsla-metrics`. `KeycloakJwtIT` obtém um token `client_credentials` e confere 200 nas métricas e 403 na API. |
| Compose de produção | Rotação de logs (`json-file`, 10 MB × 5). O healthcheck continua o do Dockerfile. |
| Limpeza | Removido `infra/observabilidade/notificacoes.json`, substituído pelo dashboard central do backend. |

## Decisões

| Tema | Decisão | Motivo |
|---|---|---|
| Credencial | Reusar o client `flowsla-metrics` do backend | O Prometheus central já tem o segredo e o bloco `oauth2`. Um client por serviço não traria isolamento útil, porque o coletor é o mesmo. |
| Papel aceito | Só a role do client `flowsla-metrics` | Segue a regra do backend. Roles de outros clients e papéis de realm não liberam métricas. |
| JWKS nos testes em container | `java -m jdk.httpserver` dentro do container da aplicação | Usa a imagem já baixada e não muda o código de produção. |

## Atenção ao atualizar

- Suba primeiro o Prometheus do backend com o `oauth2` no job `ms-notificacoes` e o mapper de audiência no realm, e só depois o MS novo. Na ordem inversa, o job fica em 401 até o Prometheus ser atualizado.
- O `compose.yaml` local não tem mais coletor próprio. Para ler as métricas localmente, obtenha um token do client `flowsla-metrics` no Keycloak do ambiente.

Evidências: [testes](../testes/ms-not-19-scrape-autenticado.md).
