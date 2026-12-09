# Testes de [test - 06] Testes de mutação (ms-notifications)

**Data.** 09/12/2026  
**Branch.** `test/mutacao-pit-ci`

## O que é e o que foi configurado

O PIT altera o código de produção (inverte condições, troca `<` por `<=`, remove chamadas, devolve valores fixos) e roda os testes a cada alteração, chamada de mutante. Mutante que derruba algum teste está **morto**; o que passa despercebido **sobreviveu**. O **escore** é a proporção de mutantes mortos.

- **Ferramenta:** PIT (`pitest-maven` 1.30.2 com `pitest-junit5-plugin` 1.2.3), no perfil Maven `mutacao`, que não interfere em `completo-it`, `escala-it` nem `resiliencia-it`.
- **Alvos:** `eventos.ClassificadorFalha` (decide entre nova tentativa e DLQ), `eventos.ProcessadorMensagemNotificacao`, `eventos.ProcessadorEntrega`, `eventos.LeitorEventoNotificacao`, `integracoes.ProtecaoSmtp` e `integracoes.RecuperacaoSmtp`.
- **Testes usados:** os seis `*Test` unitários correspondentes, sem Testcontainers e sem `*IT`.
- **Mutadores:** grupo `DEFAULTS`. `toString`, `equals` e `hashCode` ficam excluídos.
- **Relatório:** HTML e XML em `target/pit-reports/`.

## Como rodar

| Onde | Comando |
| --- | --- |
| Local | `./mvnw -Pmutacao test-compile org.pitest:pitest-maven:mutationCoverage` |
| Limiar | acrescentar `-DmutationThreshold=70`; abaixo disso o build falha |
| CI | workflow `Testes de mutação` (`.github/workflows/mutacao.yml`), **somente manual**, com o campo `limiar` (padrão 70). Publica o artifact `relatorio-mutacao-pit` e o escore por classe no resumo da execução |

## Resultado do baseline

Execução em Linux com Java 21 (OpenJDK 21.0.13), sem alterar nenhum teste. Mortos incluem os encerrados por tempo limite.

| Classe | Mutantes | Mortos | Sobreviventes | Sem cobertura | Escore |
| --- | ---: | ---: | ---: | ---: | ---: |
| `ClassificadorFalha` | 71 | 51 | 18 | 2 | 72% |
| `ProcessadorEntrega` | 32 | 24 | 7 | 1 | 75% |
| `RecuperacaoSmtp` | 19 | 11 | 5 | 3 | 58% |
| `ProtecaoSmtp` | 16 | 11 | 5 | 0 | 69% |
| `LeitorEventoNotificacao` | 12 | 10 | 2 | 0 | 83% |
| `ProcessadorMensagemNotificacao` | 6 | 5 | 1 | 0 | 83% |
| **Total** | **156** | **112** | **38** | **6** | **72%** |

Cobertura de linhas das classes mutadas: 210 de 220 (95%). Foram examinados 6 testes.

**Pendências que o baseline mostra:**

- `ClassificadorFalha.classificar` e `indisponibilidadeSmtp`: condições e limites que separam falha retentável de DLQ sobrevivem; faltam casos de borda.
- `RecuperacaoSmtp.verificarRecuperacao`: as chamadas de sincronização e sondagem não têm asserção (3 sem cobertura, 5 sobreviventes).
- `ProcessadorEntrega.tentativa` e `ProtecaoSmtp.consumoPermitido`: retornos e condições sem teste que os prenda.
- A idempotência (`ProcessadorEventoIdempotente`) só tem teste de integração e ficou fora desta fase.

## O que foi testado

| O que foi testado | Como | Esperado | Obtido | Status |
| --- | --- | --- | --- | --- |
| Baseline nos seis alvos | Comando acima (`sh ./mvnw`, pois o wrapper não tem permissão de execução no checkout) | Relatório com escore por classe | 156 mutantes, escore de 72%, tabela acima | Passou |
| Isolamento do perfil | Perfil `mutacao` separado dos perfis de integração | Nenhum teste de integração executado | Só os seis testes unitários listados foram examinados | Passou |
| Resumo do workflow | `scripts/mutacao/resumo-pit.py` sobre o `mutations.xml` real | Tabela por classe e lista de sobreviventes | Tabela com os mesmos números do PIT | Passou |
| Sintaxe do workflow | Leitura do YAML | Gatilho apenas `workflow_dispatch` | Conferido | Passou |
| Limiar reprova a execução | Mesmo mecanismo do backend (`mutationThreshold`) | Falhar abaixo do limiar | Testado só no backend (`-DmutationThreshold=95` reprovou); neste repositório não foi repetido | Não verificado |
| Execução do workflow no GitHub Actions | Não executado | Rodar no runner | O botão só aparece na aba Actions depois que o arquivo estiver na `main` | Não verificado |
