# Operação do ms-notificacoes

## Inicialização e integração

Siga os [pré-requisitos e comandos Docker](../README.md#ambiente-docker--ms-not-03). Configure credenciais próprias no `.env` local e preserve os volumes existentes. Em execução direta, exporte as variáveis do [.env.example](../.env.example): o Spring não carrega `.env` automaticamente. O serviço aplica migrations Flyway ao iniciar; para mudança de schema, acrescente uma migration e preserve as já aplicadas.

O app-principal deve publicar eventos persistentes com publisher confirms e retorno de mensagens não roteadas na exchange direta `notificacoes`, usando `email` ou `interna`. O [contrato de eventos](contratos/eventos.md) define os campos e destinatários. No ambiente compartilhado, a outbox do backend publica no mesmo broker e usa a topologia provisionada pelo backend.

O frontend envia JWT Bearer do Keycloak para a [API OpenAPI](openapi.json). Configure o issuer público exato, o endereço JWKS acessível ao serviço, a audiência e as origens CORS. Os papéis de realm `TECNICO` e `GESTOR` autorizam a API; o destinatário vem do `sub` validado. Consulte os detalhes e exemplos no [guia JWT e API](../README.md#jwt-do-keycloak--ms-not-10).

## Implantação em produção

Use [compose.prod.yaml](../compose.prod.yaml) com um `.env.prod` baseado no [.env.prod.example](../.env.prod.example). Inicie antes PostgreSQL, RabbitMQ e Keycloak no Compose compartilhado do backend e confirme que a rede externa existe. O nome padrão é `flowsla-prod`. Configure `FLOWSLA_NETWORK_NAME` com o nome da rede do ambiente quando ele for diferente. O MS usa `postgres:5432/notificacoes`, `rabbitmq:5672` no vhost `/` e o JWKS do Keycloak pela rede interna. Use as credenciais do banco e do broker provisionados pelo backend e configure o SMTP do deploy nas variáveis `MAIL_*`.

O proxy deve alcançar `ms-notificacoes:8081` e preservar o caminho e o Bearer JWT em `/notificacoes` e seus subcaminhos. A porta `8081` fica na rede interna. Mantenha `/actuator/prometheus` fora das rotas públicas do proxy. O Prometheus central o coleta pela rede Docker com o token do client `flowsla-metrics`.

## Coleta central e transição do monitoramento

1. Carregue a nova configuração no Prometheus do backend, recriando somente o serviço `prometheus` do ambiente com o volume existente. Na tela **Status → Targets**, confira o alvo `ms-notificacoes` com estado **UP** e erro vazio. Consulte `up{job="ms-notificacoes"}` e espere valor `1` para cada réplica em execução.
2. Depois de confirmar a coleta central, identifique os dois containers antigos no projeto Compose local do MS. Substitua `ms-notificacoes` no comando abaixo se o projeto antigo foi iniciado com outro nome.
3. Pare somente os dois containers identificados usando `docker stop <container-prometheus> <container-grafana>`. Preserve os containers parados e seus volumes para manter o histórico. A coleta central começa a gravar suas próprias amostras após a descoberta.

```bash
docker ps --filter label=com.docker.compose.project=ms-notificacoes \
  --filter label=com.docker.compose.service=prometheus
docker ps --filter label=com.docker.compose.project=ms-notificacoes \
  --filter label=com.docker.compose.service=grafana
```

Reproduza a coleta, a falha SMTP e a recuperação na seção 3E de `backend/docs/plano-testes-manuais.md`.

## Diagnóstico

1. Confira `docker compose ps` e os logs de `ms-notificacoes`, `rabbitmq` e `postgres`. No Compose local, consulte a porta HTTP com `docker compose port ms-notificacoes 8081`. Em produção, use a rede interna e consulte os serviços compartilhados no projeto do backend.
2. Consulte `/actuator/health/liveness` para a saúde do processo e `/actuator/health` para dependências. SMTP indisponível pode afetar a saúde agregada enquanto a liveness continua UP. O endpoint `/actuator/prometheus` exige o token do client `flowsla-metrics`. Se `up{job="ms-notificacoes"}` ficar em 0 com erro 401 em **Targets**, confira no Keycloak o mapper de audiência `ms-notificacoes` do client.
3. No RabbitMQ Management, examine profundidade, mensagens não confirmadas, consumidores, filas de retry e DLQs para cada canal. Consulte os contadores por canal e os estados do circuito no Prometheus central. Veja a [lista de métricas](../README.md#observabilidade--ms-not-13).
4. Se SMTP falhar, verifique configuração, conectividade e circuito; o consumidor de e-mail pausa e a sondagem retoma o consumo após a recuperação. O canal interno permanece independente. Veja [recuperação SMTP](tasks/ms-not-09-recuperacao-smtp.md).

## DLQ e reprocessamento

As filas `notificacoes.email.dlq` e `notificacoes.interna.dlq` possuem TTL de sete dias. Investigue a categoria e a causa antes da expiração. Ao inspecionar uma mensagem no Management, use a opção que a devolve à fila; a leitura com confirmação a remove. Evite expor payloads e endereços em logs ou chamados.

Após corrigir a causa, use um cliente AMQP com ACK manual para receber a mensagem da DLQ e republique o corpo original na exchange `notificacoes` com a routing key do canal, mensagem persistente e o mesmo `eventoId`. Remova os headers `x-notificacoes-tentativa` e `x-notificacoes-categoria` para iniciar uma nova cadeia. Use publisher confirms e mandatory/returns; confirme a publicação e o roteamento antes do ACK da mensagem da DLQ. Na falha de publicação, feche o canal sem ACK para que a origem seja devolvida à DLQ. Uma falha entre confirmação da cópia e ACK da origem pode duplicar a mensagem; monitore a fila e preserve os marcadores. Não faça purge ou remova volumes para resolver uma falha.

## Decisões e limites

O PostgreSQL coordena o evento por `(eventoId, canal)` com lock transacional e marcador de sucesso; o ACK ocorre após o commit. Em e-mail há uma janela entre aceitação SMTP e commit, e envios parciais a vários destinatários também podem resultar em duplicações após falha. Veja [idempotência](tasks/ms-not-05-idempotencia-concorrencia.md) e [retries/DLQ](tasks/ms-not-08-retries-dlq.md).

O expurgo remove notificações internas anteriores ao limite de 90 dias em lotes e mantém marcadores de processamento. E-mails e payloads não são persistidos nas tabelas do serviço. A DLQ tem política distinta de sete dias; a retenção não substitui controles de acesso e minimização de logs. Veja [retenção](tasks/ms-not-12-retencao-minimizacao.md).

Resultados e limites dos testes reproduzíveis: [recuperação e isolamento](testes/ms-not-15-recuperacao-isolamento.md) e [escala com uma e quatro instâncias](testes/ms-not-16-escalabilidade.md).
