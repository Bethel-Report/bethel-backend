# BE-17 — Revisão da suíte de testes do back-end

Comparei a revisão `4912551` com a suíte refatorada da aplicação Spring Boot e do módulo Maven independente `keycloak-spi`. As mudanças de código estão na suíte JUnit. Os testes HTTP foram preservados quando verificam roteamento, validação, segurança ou tradução de exceções distinta da regra exercitada no serviço.

## Métricas por módulo

| Módulo | Métodos antes → depois | Execuções antes → depois | Linhas e Δ | Ramos e Δ |
|---|---:|---:|---:|---:|
| Bethel | 39 → 39 | 39 → 39 | 95,24% → 95,24% (+0,00 pp) | 76,92% → 76,92% (+0,00 pp) |
| Bootstrap | 6 → 6 | 6 → 6 | 100,00% → 100,00% (+0,00 pp) | 91,67% → 91,67% (+0,00 pp) |
| Formulários | 27 → 26 | 27 → 27 | 96,53% → 96,53% (+0,00 pp) | 71,15% → 71,15% (+0,00 pp) |
| Convites | 32 → 30 | 32 → 30 | 94,68% → 94,68% (+0,00 pp) | 75,00% → 75,00% (+0,00 pp) |
| Keycloak na aplicação | 0 → 0 | 0 → 0 | 24,24% → 24,24% (+0,00 pp) | 0,00% → 0,00% (+0,00 pp) |
| Mensageria | 1 → 1 | 1 → 1 | 75,86% → 75,86% (+0,00 pp) | 50,00% → 50,00% (+0,00 pp) |
| Permissões | 49 → 44 | 54 → 58 | 78,01% → 78,53% (+0,52 pp) | 71,05% → 73,68% (+2,63 pp) |
| Publicações | 23 → 23 | 23 → 23 | 95,19% → 95,19% (+0,00 pp) | 77,51% → 77,51% (+0,00 pp) |
| Relatórios | 43 → 41 | 43 → 48 | 91,46% → 94,72% (+3,25 pp) | 70,79% → 77,53% (+6,74 pp) |
| Segurança | 0 → 0 | 0 → 0 | 100,00% → 100,00% (+0,00 pp) | 100,00% → 100,00% (+0,00 pp) |
| Exceções | 0 → 0 | 0 → 0 | 93,10% → 93,10% (+0,00 pp) | 50,00% → 50,00% (+0,00 pp) |
| Armazenamento | 6 → 9 | 6 → 10 | 80,00% → 81,43% (+1,43 pp) | 54,67% → 68,00% (+13,33 pp) |
| Transações | 15 → 16 | 29 → 30 | 94,37% → 94,37% (+0,00 pp) | 75,00% → 75,00% (+0,00 pp) |
| Usuários e admissão | 58 → 57 | 58 → 58 | 88,42% → 93,05% (+4,63 pp) | 69,23% → 70,51% (+1,28 pp) |
| Contexto da aplicação | 1 → 1 | 1 → 1 | 33,33% → 33,33% (+0,00 pp) | — |
| **Aplicação Spring Boot** | **300 → 293** | **319 → 331** | **88,25% → 89,47% (+1,22 pp)** | **70,50% → 73,33% (+2,84 pp)** |
| Keycloak SPI | 2 → 2 | 2 → 2 | 17,02% → 23,40% (+6,38 pp) | 22,22% → 38,89% (+16,67 pp) |

**Método.** Métodos correspondem a declarações `@Test` e `@ParameterizedTest`. Execuções vêm dos XMLs do Surefire, com cada linha parametrizada contada como um caso. Linhas e ramos vêm do JaCoCo 0.8.13, agrupados por pacote de produção. Os valores do JaCoCo incluem mapeadores gerados quando presentes. A diferença é dada em pontos percentuais. Os totais da aplicação incluem os testes de integração com Testcontainers. Segurança, exceções e Keycloak na aplicação recebem cobertura indireta de testes contados nos módulos que os exercitam. O SPI foi medido separadamente com a mesma versão do JaCoCo. Um traço em ramos indica que o pacote não tem ramos contabilizáveis.

**Qualidade.** O ganho é descrito com evidências por módulo, como remoção de duplicatas, menos dependência de interações e novos casos que distinguem resultados. Em convites, removi os dois cenários duplicados identificados (2 → 0). A eficácia contra mutantes fica sem percentual até a execução do PIT. Cobertura de linhas e ramos mede execução, enquanto a pontuação PIT mede os mutantes detectados pelos testes.

Em toda a aplicação, a redução de 7 métodos corresponde a 2,34%. A parametrização preservou partições distintas e os novos casos elevaram o total de execuções em 12.

## Diagnóstico e ações por módulo

| Módulo | Diagnóstico | Ação e critério aplicado | Código |
|---|---|---|---|
| Bethel | O filtro e a atualização verificavam detalhes de consulta e contagem de chamadas. | Os testes verificam os resultados da filtragem e que a atualização mantém o número atual mesmo quando ele já consta no cadastro. Os casos de número duplicado, normalização, erro e acesso HTTP continuam exercitados. | `BethelServiceTest` |
| Formulários | Dois métodos repetiam a mesma preparação e asserção ao editar formulários fora do estado de rascunho. | Uma parametrização cobre publicado e encerrado como partições separadas. Edição de rascunho e transições de publicação e encerramento continuam explícitas. | `FormServiceTest` |
| Convites | Dois pares duplicavam a criação bem-sucedida e a negativa para outro Bethel. O teste do vínculo dependia de duas chamadas a save e o contexto de segurança escapava da classe. | Unifiquei cada par. O caso feliz verifica a resposta e os valores entregues ao repositório, com snapshots dos valores no momento da escrita. A falha de persistência é acionada pelo convite ligado à identidade. A negativa verifica ausência de persistência e de efeitos externos. O contexto é limpo após cada teste. | `InvitationServiceTest` |
| Permissões | A matriz de atribuição de papéis se espalhava por seis métodos. | A matriz reúne ator, papel solicitado, Bethel e decisão esperada. Acrescentei casos de papel local sem Bethel, tentativa de atribuir Conselho por Conselho e tentativa de atribuição por membro. Acesso a um Bethel, gerenciamento de usuários e permissão inativa continuam exercitados separadamente. | `AuthorizationServiceTest` |
| Publicações | A data do cenário de criação era lida do relógio três vezes. | Fixei a data passada do caso de criação. Os casos que testam janelas futuras ou expiradas continuam relativos ao relógio da aplicação. As verificações HTTP de escopo, anexos e privacidade cobrem contratos distintos. | `PublicationControllerTest` |
| Relatórios | Quatro métodos repetiam a preparação das respostas inválidas. Havia poucos casos positivos para validação por tipo. | Parametrizei respostas inválidas e confirmei que o relatório permanece sem respostas. Uma matriz positiva verifica o valor retornado para número decimal, data bissexta, booleanos e seleção. A fixture mantém as entidades reais. | `ReportServiceTest` |
| Armazenamento | A configuração desabilitada exercitava duas condições de uma vez. Tamanho acima do limite era conferido só por tipo de exceção. | Testei cada condição de configuração isoladamente, o código HTTP, o limite exato e o excesso de um byte ou caractere. Acrescentei WebP válido e RIFF com tipo incompatível. A verificação de remoção na fila foi preservada pelo seu efeito externo. | `UploadPolicyTest` |
| Transações | A suíte HTTP cobria entradas inválidas e isolamento por Bethel. Faltava provar o lado inclusivo dos limites. | Acrescentei valor de 0,01 e descrição de 2.000 caracteres na criação, verificando ambos no JSON. Os testes que negam operações sem vínculo administrativo válido permanecem. | `TransactionControllerTest` |
| Usuários e admissão | A admissão usava mapper simulado e verificava a ordem dentro da resposta do mock. O serviço de usuários deixava contexto de segurança após a execução. | A admissão usa mapper real, verifica a resposta pública e as entidades encaminhadas à persistência. Parametrizei usuário ativo e inativo. Limpei o contexto de segurança do teste de usuários após cada execução. | `AdmissionServiceTest`, `UserServiceTest` |
| Bootstrap | Os cenários de criação, reexecução e proteção de identidades cobrem efeitos diferentes. | Preservei os testes de idempotência e a verificação das gravações de bootstrap. Cada cenário tem fixture própria. | `AdminBootstrapTest` |
| Mensageria | O teste verifica roteamento e confirmação do broker na fronteira com RabbitMQ. | Preservei esse contrato. O caminho de falha de confirmação segue como lacuna. | `EmailPublisherTest` |
| Segurança e exceções | Os contratos de acesso e tradução HTTP são exercitados pelos testes de controller. | Mantive as negativas por perfil, usuário inativo e recurso de outro Bethel, além da tradução de erros de negócio. | Controllers de teste dos módulos |
| Keycloak na aplicação | Os serviços e o cliente são simulados em fluxos consumidores, com pouca validação direta do contrato externo. | Preservei as verificações de provisionamento e compensação nos serviços consumidores. O contrato do cliente continua como lacuna da suíte. | `InvitationServiceTest`, `UserServiceTest` |
| Keycloak SPI | Os dois casos validam campos, nulos e escaping de controle na serialização. A comparação de texto também fixa a ordem das propriedades. | Passei a comparar o JSON analisado com o conteúdo esperado. Ampliei a verificação do retorno de tabulação, aspas, barras, controles e nulos. A ordem das propriedades deixou de afetar o teste. | `EmailMessageTest` |
| Persistência e contexto | As consultas, o isolamento e a inicialização dependem de Testcontainers. | Preservei as asserções de PostgreSQL e MinIO e o smoke test de contexto. | `*RepositoryTest`, `MinioStorageIntegrationTest`, `BackendApplicationTests` |

## Verificação

Comando de cobertura da aplicação, repetido nas duas versões. Para reaproveitar a imagem local do MinIO, use `-Dminio.test.image=bethel-minio:RELEASE.2025-10-15T17-29-55Z`.

```powershell
.\mvnw.cmd org.jacoco:jacoco-maven-plugin:0.8.13:prepare-agent '-Djacoco.append=false' test org.jacoco:jacoco-maven-plugin:0.8.13:report
```

Comando do módulo SPI.

```powershell
.\mvnw.cmd -f keycloak-spi/pom.xml org.jacoco:jacoco-maven-plugin:0.8.13:prepare-agent test org.jacoco:jacoco-maven-plugin:0.8.13:report
```

- Aplicação antes da refatoração com **319 execuções**, sem falhas, erros ou casos ignorados.
- Aplicação depois da refatoração com **331 execuções**, sem falhas, erros ou casos ignorados. A comparação inclui PostgreSQL, RabbitMQ e MinIO nos dois estados.
- A linha de base foi consolidada a partir de duas rodadas. Após um timeout na inicialização do RabbitMQ, os dois testes dependentes desse contexto foram repetidos. O JaCoCo acumulou os dados da reexecução.
- SPI com **2 execuções** aprovadas em cada revisão.
- Spotless, Checkstyle e PMD passaram. Checkstyle registrou zero violações.

## Resumo técnico para PR

- Consolidar cenários duplicados de convites e parametrizar partições significativas de formulários, relatórios, permissões e admissão.
- Verificar resposta, estado persistido e efeitos externos nos fluxos alterados. Limpar o contexto de autenticação ao final dos testes que o instalam.
- Exercitar valores-limite de upload e transações e validar os lados positivo e negativo das regras de acesso e respostas de relatórios.
- Registrar o ponto de partida e a cobertura comparável para BE-17. O perfil `mutation` disponível no POM exclui testes de repositório e integração e sua lista de classes alvo não inclui `reports`, `bootstrap`, `security`, `exceptions`, `keycloak` nem o SPI.

