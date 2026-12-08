# BE-17 — Poda de Relatórios e Geração de Relatórios

Branch: `test/test-coverage-improvements` (alinhada à `develop` por merge com estratégia *ours*, sem force push).

## 1. Diagnóstico e mutantes em risco

Linha de base: **61 casos executados** nos dois módulos (log `target/be17-quota-final-tests.log`, parte dos 359 da suíte geral).

| Classe de teste | Casos |
|---|---:|
| ReportServiceTest | 28 |
| ReportControllerTest | 7 |
| ReportValidationTest | 6 |
| GenerationControllerTest | 10 |
| GenerationServiceTest | 6 |
| GenerationOutboxRelayTest | 2 |
| GenerationResultConsumerTest | 1 |
| GenerationPublisherTest | 1 |

Redundâncias encontradas:

- Matrizes parametrizadas de entradas que exercitam a mesma regra, como janela do formulário, ownership e formulário fechado.
- Testes de controller que repetiam regras de domínio já validadas no serviço.
- Um caso de download XLSX separado do fluxo de download.

PIT da linha de base: 169 mutantes, 141 mortos, 1 por timeout, **21 sobreviventes** e **6 sem cobertura**. Os mutantes em risco eram:

| Local | Mutante | Causa |
|---|---|---|
| `ReportService:80, 92, 200` | lambdas `orElseThrow` sem cobertura | formulário, Bethel ou relatório inexistentes nunca testados |
| `ReportService:158` | filtro de resposta preenchida trocado por `true` | nenhuma submissão com resposta em branco |
| `ReportService:152` | remoção de `requireEditable` em `submit` | ressubmissão nunca testada |
| `ReportService:231` (2×) | condicionais negadas | prazo de reabertura expirado nunca testado |
| `ReportService:144, 169, 190` | remoção de `setUpdatedAt` | `updatedAt` não verificado (ou mascarado por chamada anterior) |
| `GenerationService:103, 108, 145` | remoção de `requireAccess` | nenhum acesso a Bethel de terceiro em status, listagem e download |
| `GenerationService:80, 81, 140` | remoção de `setCreatedAt`/`setUpdatedAt` | timestamps não verificados |
| `GenerationService:72, 120, 127` | sem cobertura | usuário inexistente, sobrecarga de 3 argumentos e solicitação inexistente |
| `GenerationPublisher:33` | remoção de `waitForConfirm` | NACK, mensagem não roteada e falha de confirmação nunca testados |
| `GenerationService:95, 96` | remoção de `setAttempts(0)` e `setPublished(false)` | **equivalentes** (ver seção 3) |

## 2. Plano de poda e consolidação

**Removido**
- As matrizes `@ParameterizedTest` de `ReportServiceTest`: janela do formulário (3 entradas), ownership (2) e formulário fechado (2).
- A matriz `@EnumSource` de `GenerationServiceTest` (4 entradas).
- O `@CsvSource` de `ReportValidationTest` (4 entradas).
- Os testes isolados `listsReports` e `downloadsXlsxWithSpreadsheetHeaders`.
- Casos HTTP de regras de domínio que os testes de serviço já validam.

**Consolidado**
- `rejectsCreatingReportsForMissingFormOrBethelAndOutsidePublishedWindow`: formulário ou Bethel inexistente, rascunho, antes da abertura e depois do encerramento. Cada entrada usa um formulário novo.
- `rejectsChangesWithoutOwnershipOrAfterFormClosed`: ownership em salvar e submeter, mais formulário fechado manualmente ou por data.
- `appliesOnlyAllowedWorkerTransitionsForEachStatus`: as 10 transições do worker num único `assertAll`, com uma entidade nova por transição.
- `rejectsInvalidRepresentationOfEachTypedField`: os 4 tipos, com isolamento por `assertAll`.
- Controller de relatórios: ciclo de vida e listagem num só contrato HTTP.
- Controller de geração: escopo, status, download de PDF e de XLSX num só fluxo.
- `GenerationPublisherTest`: ACK, NACK, mensagem não roteada e falha de confirmação.

**Fortalecido**
- Mensagens exatas de `EntityNotFoundException` para formulário, Bethel e relatório.
- Submissão com resposta em branco, ressubmissão e prazo de reabertura expirado.
- `updatedAt` verificado em salvar, submeter e reabrir, com reset antes de cada operação.
- HTTP 403 para Bethel de terceiro nas três rotas de leitura da geração.
- `Content-Type` do PDF verificado.
- Timestamps da solicitação, `updatedAt` na transição, usuário inexistente e sobrecarga `updateStatus(id, status, reason)`.

## 3. Mini-relatório por módulo

| Módulo / tipo | Antes | Depois |
|---|---:|---:|
| Relatórios — unitário (serviço + validação) | 34 | 10 |
| Relatórios — web/contrato | 7 | 2 |
| Geração — unitário (serviço, relay, consumer, publisher) | 10 | 5 |
| Geração — web/contrato | 10 | 3 |
| **Total combinado** | **61** | **20** |

JaCoCo, com escopo isolado (somente testes dos dois módulos):

| Pacote | Linhas antes → depois | Ramos antes → depois |
|---|---|---|
| `reports` | 95,28% → **95,67%** | 81,72% → **83,87%** |
| `reportgeneration` | 94,25% → **97,35%** | 85,51% → **89,86%** |

*O "antes" do JaCoCo foi medido com os testes da `develop` (64 casos, versão muito próxima da linha de base de 61) sobre o mesmo código de produção.*

PIT nos dois módulos:

| Medição | Mortos | Timeout | Sobreviventes | Sem cobertura | Cobertura de linhas |
|---|---:|---:|---:|---:|---:|
| Antes (61) | 141 | 1 | 21 | 6 | 304/315 |
| Intermediário (34) | 146 | 1 | 16 | 6 | — |
| **Depois (20)** | **166** | **1** | **2** | **0** | **312/315** |

Mutantes equivalentes comprovados:

- `GenerationService.java:95` `outbox.setAttempts(0)`: `GenerationOutbox.attempts` é um `int` sem inicializador (`GenerationOutbox.java:58`), então o valor padrão já é 0 num objeto recém-criado.
- `GenerationService.java:96` `outbox.setPublished(false)`: `published` é um `boolean` sem inicializador (`GenerationOutbox.java:61`), então o valor padrão já é `false`.

Nos dois casos, remover a chamada não muda nenhum estado observável. Eles só podem morrer se as linhas forem retiradas do código de produção.

## 4. Placar global

| | Unit + web | Integração | Keycloak SPI | **Total** |
|---|---:|---:|---:|---:|
| Antes | 349 | 8 | 2 | **359** |
| Depois | 308 | 8 | 2 | **318** |

- Cortes nesta etapa: **41**. Faltam **68** para o teto de 250.
- Testes dos módulos: 20/20 aprovados. Checkstyle e PMD aprovados. O Spotless acusa só 3 arquivos de etapas anteriores (`FormServiceTest`, `EmailPublisherTest`, `PaginationTest`), nenhum desta poda.
- Cobertura global da linha de base: 87,91% de linhas e 85,73% de ramos (JaCoCo `be17-quota-final`). A suíte completa com Docker ainda não foi reexecutada depois desta poda. Como a cobertura dos dois módulos subiu, não se espera queda, mas isso ainda não foi verificado.

### Próximos cortes recomendados (≥ 68)

| Classe | Hoje | Meta | Corte | Estratégia |
|---|---:|---:|---:|---|
| PublicationRulesTest | 21 | 6 | 15 | Matriz única vira contratos por regra (datas, status, anexos) |
| UploadPolicyTest | 22 | 8 | 14 | Agrupar valores-limite por regra (tamanho, nome, assinatura) |
| HttpSecurityContractTest | 22 | 8 | 14 | Um caso por política de rota, não por rota |
| UserServiceTest | 23 | 13 | 10 | Fundir filtros e validações do mesmo fluxo |
| TransactionControllerTest | 18 | 8 | 10 | Remover regras de domínio repetidas no HTTP |
| GlobalExceptionHandlerTest | 11 | 3 | 8 | Agrupar traduções por status HTTP |
| AdministratorServiceTest | 16 | 9 | 7 | Unir negativas pelo mesmo motivo |
| **Total previsto** | | | **78** | Total final estimado: **240** |

Integração: unir `TransactionRepositoryTest` (2) e `UserRepositoryTest` (3) em um fluxo cada daria −3 de folga. Manter os 2 do SPI.

### Resumo para PR/Task (BE-17)

- Relatórios e Geração de Relatórios reduzidos de **61 para 20 casos**, e a suíte geral de **359 para 318**.
- PIT dos módulos: de 21 sobreviventes e 6 sem cobertura para **0 sobreviventes não equivalentes** (167/169, força 99%). Os 2 equivalentes estão documentados.
- Linhas e ramos do JaCoCo subiram nos dois pacotes. Nenhuma alteração em código de produção.
