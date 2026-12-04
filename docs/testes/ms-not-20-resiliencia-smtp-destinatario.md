# Testes — MS-NOT-20 — Falha preexistente do cenário SMTP em `resiliencia-it`

**Data** 2026-12-04. **Branch** `feat/observability`, sem commit.

## Causa raiz

O problema estava no dado do teste. A classificação está correta. `ResilienciaProcessosIT.publicar` montava o evento `RESOLUCAO` com o destinatário `teste@example.test`. O schema do contrato declara `destinatarios.items` com `format: email`, e o `LeitorEventoNotificacao` liga `formatAssertionsEnabled`. O validador de e-mail do networknt confere o TLD com a lista da IANA, e `.test` (reservado pela RFC 2606) não está nela. Por isso cada e-mail virou `EventoInvalidoException`: foi classificado como `DEFINITIVA` e enviado à DLQ na tentativa 1, sem chegar ao SMTP. O Mailpit pausado não teve papel na falha. Os seis descartes aconteceram em cerca de 3 ms no total, e um envio que esperasse o timeout de 500 ms levaria muito mais. Sem nenhuma falha de SMTP registrada, o circuito nunca abriu.

A classificação de timeout foi conferida à parte, com um socket que aceita a conexão e não responde (o comportamento de um container pausado). Com `JavaMailSenderImpl` e timeouts de 500 ms, a cadeia é `MailSendException` → `MessagingException("Exception reading response")` → `SocketTimeoutException`. Para essa cadeia, `ClassificadorFalha` devolve `TEMPORARIA` e `indisponibilidadeSmtp=true`, como esperado. Era uma verificação descartável e não ficou no repositório.

`EscalabilidadeIT` (perfil `escala-it`) tinha o mesmo defeito (`carga-N@example.test`) e recebeu a mesma correção.

| Verificação | Como | Esperado | Obtido | Status |
|---|---|---|---|---|
| Reprodução | `sh mvnw -B -Presiliencia-it verify`, com os logs do container da aplicação | Falha do cenário SMTP | 6× `Falha enviada à DLQ: canal=EMAIL, tentativa=1, categoria=DEFINITIVA` em cerca de 3 ms, sem log de SMTP. 3 de 4 testes passaram. | Reproduzido |
| Regressão do contrato | `LeitorEventoNotificacaoTest.emailComTldReservadoEhInvalido` | `@example.com` aceito; `@example.test` rejeitado | Passou. O teste fixa o comportamento que derrubava o IT. | Passou |
| Correção | Destinatário `teste@example.com` em `ResilienciaProcessosIT` e `@example.com` em `EscalabilidadeIT` | — | — | Aplicada |
| Resiliência | `sh mvnw -B -Presiliencia-it verify` | Quatro cenários verdes | 182 testes unitários e 4 de 4 em `ResilienciaProcessosIT` sem falha. `BUILD SUCCESS`. | Passou |
| Escalabilidade | `sh mvnw -B -Pescala-it verify` | Carga entregue, DLQs vazias | 182 testes unitários e `EscalabilidadeIT` sem falha (486,6 s). `BUILD SUCCESS`. | Passou |

## Observações

- O novo teste unitário passa antes e depois da correção, porque fixa o comportamento do validador. Quem mostra a falha antes da correção e o sucesso depois é o próprio `resiliencia-it`.
- O backend valida e-mails com outra regra, possivelmente sem a lista de TLDs. Um endereço com TLD reservado que o backend aceite será descartado aqui como inválido. Em produção isso não aparece, porque contatos reais usam TLDs registrados.
