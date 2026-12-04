# Testes — MS-NOT-19 — Scrape autenticado e limpeza da observabilidade

**Data** 2026-12-03. **Branch** `feat/observability`, sem commit.

| Verificação | Como | Esperado | Obtido | Status |
|---|---|---|---|---|
| Testes locais | `sh mvnw test` | Verdes | 181 testes sem falha, incluindo os três novos de `SegurancaJwtTest` (role de métricas, roles malformadas ou de outro client, audiência do backend). | Passou |
| Quebra controlada | Voltar `/actuator/prometheus` para `permitAll` | Testes novos falham | `SegurancaJwtTest`: 5 falhas (o cenário principal e os 4 casos de role inválida). | Passou |
| Keycloak real | Perfil `keycloak-it` pelo `infra/compose.keycloak-it.yaml`, projeto descartável | Token `client_credentials` do `flowsla-metrics` lê métricas e não acessa a API | `KeycloakJwtIT`: 7 testes sem falha. A suíte local do mesmo container teve 181 testes sem falha. | Passou |
| Scrape central | Stack dev isolada do backend (`flowsla-verificacao`) com o profile `ms` | `up{job="ms-notificacoes"}=1` com token; 401 sem token | Alvo `up` pelo `oauth2` do Prometheus; `curl` sem token em `:8082/actuator/prometheus` retornou 401. | Passou |
| Resiliência e escala | `sh mvnw -B -Presiliencia-it verify` e `-Pescala-it verify`, lendo as métricas com `MetricasTeste` | Todos verdes | Na primeira rodada, 3 de 4 na resiliência: o cenário SMTP falhava também no código original da branch. A causa estava no destinatário `@example.test` dos testes, rejeitado pelo schema ([MS-NOT-20](ms-not-20-resiliencia-smtp-destinatario.md)). Após a correção: `ResilienciaProcessosIT` 4 de 4 e `EscalabilidadeIT` 1 de 1, com as métricas lidas com token. | Passou |
| Compose de produção | `docker compose --env-file <cópia do .env.prod.example> -f compose.prod.yaml config --quiet` | Válido com `logging` | Código `0`. | Passou |

## Observações

- O `mvnw` do repositório está sem permissão de execução (`-rw-r--r--`). Os comandos usaram `sh mvnw`.
