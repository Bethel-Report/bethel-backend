# BE-17 — Lote final e fechamento

Branch: `test/test-coverage-improvements`. Base desta etapa: **318 casos executados**, sendo 308 unitários e web, 8 de integração e 2 do Keycloak SPI.

## 1. Podas por classe

| Classe | Antes → Depois | O que mudou |
|---|---:|---|
| PublicationRulesTest | 21 → 5 | A matriz única foi dividida em 5 contratos por regra: audiências permitidas, conselho local fora do próprio Bethel, formatos incompatíveis e janela de exibição, destinatários inválidos e Bethels-alvo inválidos. Os 21 cenários foram mantidos. Cada um é rotulado no `assertAll`, com mensagem, tipo da exceção e estado preservado (título, conteúdo e `updatedAt`). |
| UploadPolicyTest | 22 → 7 | Configuração ausente ou não suportada, limite de bytes e nome de 255/256 caracteres seguem como antes. Assinaturas foram agrupadas em imagens e mídia/Office, com os 9 MIMEs exatos e a troca de cada byte de assinatura. Rejeições foram agrupadas em vazio/fora da lista e assinatura incompatível, com mensagens exatas. |
| HttpSecurityContractTest | 22 → 6 | As 20 requisições negadas foram agrupadas por política: 401 sem autenticação, 403 sem perfil ativo, 403 de membro em rota administrativa e 403 de conselho local fora do escopo. Cada requisição mantém status, `error`, `message` e a ausência de chamadas aos serviços de negócio. |
| UserServiceTest | 23 → 12 | Criação junto com e-mail duplicado. Rollback junto com falha de persistência. Listagem com 3 escopos. Leitura com inexistente e acesso negado. Atualização com o mesmo e-mail e com e-mail em uso. Exclusão sem JWT ou sem conta. Perfil com e sem permissão. **Fortalecido:** todos os campos anonimizados (data, cidade, endereço e 4 flags). |
| TransactionControllerTest | 18 → 7 | CRUD num fluxo só. Payload inválido (5 entradas), valores (3 × criação e atualização) e filtros (4) em contratos únicos. **Fortalecido:** 403 para Bethel de terceiro em listagem, leitura e exclusão. |
| GlobalExceptionHandlerTest | 11 → 3 | As traduções foram agrupadas em segurança, domínio e requisição, com o JSON comparado em modo estrito. **Fortalecido:** `handleValidation` com mensagem nula e campo duplicado. |
| AdministratorServiceTest | 16 → 6 | As 5 rejeições de criação viraram uma sequência, os 3 papéis não autorizados um laço rotulado, e a listagem existente/vazia/inexistente um contrato. **Fortalecido:** promoção de usuário inativo é rejeitada com mensagem exata, rebaixamento é permitido e altera o papel, e `activate` valida usuário inativo com Bethel ativo. |
| MinioStorageTest | 1 → 1 | **Fortalecido:** credencial de acesso ou chave secreta em branco resulta em 503 "Armazenamento de arquivos não configurado.". |
| **Total do lote** | **133 → 46** | **−87** |

### PIT

Escopo: publications, storage, users, transactions, permissions e exceptions. São 546 mutantes, mesmo escopo antes e depois.

| Medição | Mortos | Timeout | Sobreviventes | Sem cobertura |
|---|---:|---:|---:|---:|
| Antes (318 casos) | 491 | 1 | 18 | 36 |
| Depois do lote | 506 | 0 | 4 | 36 |
| Depois das correções (PermissionService e MinioStorage reexecutados) | — | — | **2 (equivalentes)** | 35 |

Os 35 mutantes sem cobertura são os mesmos da linha de base, menos o `MinioStorage:29`, que agora morre. Eles estão em código coberto só por testes de integração, que o `pom` exclui do PIT (`MinioStorage`, `TransactionFilters`), ou em rotas que nunca tiveram teste unitário (`PermissionController.activate/deactivate/delete/findById/findByUserId/update`, `PermissionService.findByUserId/deactivateBy*`, `UserController.deleteOwnAccount`). Nenhum foi introduzido por esta poda.

## 2. Spotless e mutantes equivalentes

- `spotless:apply` foi executado no projeto todo, incluindo os 3 arquivos de etapas anteriores (`FormServiceTest`, `EmailPublisherTest`, `PaginationTest`).
- `spotless:check`, Checkstyle e PMD passaram em seguida.

Mutantes equivalentes conhecidos:

| Local | Mutante | Motivo |
|---|---|---|
| `GenerationService.java:95` | remove `outbox.setAttempts(0)` | `GenerationOutbox.attempts` é um `int` sem inicializador, então já vale 0. |
| `GenerationService.java:96` | remove `outbox.setPublished(false)` | `published` é um `boolean` sem inicializador, então já vale `false`. |
| `AdmissionService.java:45` | troca o retorno por `false` | O `return Boolean.TRUE.equals(emailVerified)` fica dentro de `if (!Boolean.TRUE.equals(emailVerified))`, então sempre devolve `false`. |
| `AdmissionService.java:78` | remove `permission.setActive(true)` | `Permission.active` já é inicializado com `true` (`Permission.java:46`). |

## 3. Fechamento

| | Unit + web | Integração | Keycloak SPI | **Total** |
|---|---:|---:|---:|---:|
| Início da BE-17 (Relatórios) | 349 | 8 | 2 | **359** |
| Depois de Relatórios | 308 | 8 | 2 | **318** |
| **Final** | **221** | **8** | **2** | **231** |

- **Teto de 250 atingido:** 231 casos, 19 abaixo do teto. Na BE-17 foram 128 cortes desde 359.
- **Suíte completa com Docker:** PostgreSQL, RabbitMQ e MinIO, imagem `bethel-minio:RELEASE.2025-10-15T17-29-55Z`. Foram 229 casos aprovados, 0 falhas. O Keycloak SPI teve 2 aprovados.
- **Cobertura global** (JaCoCo, mesmo conjunto de 82 classes da linha de base):
  - Linhas: 87,82% → **92,38%**. Pelo contador do relatório antigo, a linha de base era 87,91%.
  - Ramos: 85,73% → **90,68%**.
  - Nenhuma classe regrediu.
  - Parte do ganho vem de a rodada final incluir os testes de integração, que a medição antiga não tinha (`TransactionFilters`, `MinioStorage`, `AuditContextEntityListener`). O resto vem dos testes fortalecidos (`GenerationPublisher`, `GenerationService`, `ReportService`, `PermissionService`, `GlobalExceptionHandler`).
  - Com o relatório padrão, que tem 175 classes porque inclui DTOs, entidades e mappers gerados, os números são 91,57% de linhas e 84,28% de ramos. Esse escopo não existia na linha de base.

Reprodução:

```powershell
.\mvnw.cmd org.jacoco:jacoco-maven-plugin:0.8.13:prepare-agent '-Djacoco.append=false' '-Dminio.test.image=bethel-minio:RELEASE.2025-10-15T17-29-55Z' verify org.jacoco:jacoco-maven-plugin:0.8.13:report
.\mvnw.cmd -f keycloak-spi/pom.xml test
```

### Resumo para PR/Task (BE-17)

- Suíte reduzida de **359 para 231 casos executados**, abaixo do teto de 250, contando cada entrada parametrizada.
- Matrizes parametrizadas foram consolidadas em contratos por regra ou política. Cada entrada continua isolada e rotulada no `assertAll`, com mensagens, status HTTP, estado e efeitos colaterais preservados.
- PIT: de 18 para **0 sobreviventes não equivalentes** nos pacotes do lote. Os 4 equivalentes estão documentados com linha e motivo.
- JaCoCo no mesmo escopo: linhas 87,82% → 92,38% e ramos 85,73% → 90,68%, sem regressão por classe.
- Spotless aplicado no projeto todo. Checkstyle e PMD passaram. Nesta etapa, nenhum código de produção foi alterado (a refatoração de `Pagination` e serviços relacionados veio das etapas anteriores da branch).
