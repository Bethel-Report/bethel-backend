# BE-17 · Refatoração da suíte de testes do back-end

Linha de base no commit `fbe78cf`. A contagem de casos inclui uma execução por entrada JUnit parametrizada e separa a aplicação Spring Boot do módulo Maven Keycloak SPI. As seis integrações preservadas entram no total de casos por suas declarações, pois o Docker estava indisponível. A cobertura JaCoCo compara apenas execuções sem Docker, com o mesmo filtro nas duas rodadas. O PIT compara as mesmas três classes e os mesmos alvos de teste antes e depois. O percentual PIT usa mutantes mortos sobre todos os gerados.

| Métrica | Antes | Depois |
|---|---:|---:|
| Casos na aplicação | 328 | 314 |
| Métodos de teste na aplicação | 309 | 286 |
| Casos na aplicação sem Docker | 321 | 308 |
| Casos no SPI | 2 | 2 |
| Linhas das fontes de teste (inclui fixtures) | 6114 | 6097 |
| Ramos JaCoCo na aplicação sem Docker | 511/753 (67,86%) | 535/753 (71,05%) |
| PIT nas três classes medidas | 109/160 (68,12%) | 123/160 (76,88%) |

## Bethel

1. **Diagnóstico de Eficiência** · A listagem sem filtro repetia o contrato HTTP da listagem filtrada. A prova do filtro dependia de uma chamada do Mockito.
2. **Plano de Poda e Consolidação** · Removido o caso de listagem redundante. Consolidadas as negativas de leitura e escrita por contrato. Fortalecido o JSON filtrado com nome e número exatos, mantendo os cenários de autorização e ownership.
3. **Código Refatorado** · [BethelControllerTest.java](../src/test/java/com/bethelreport/backend/bethel/controllers/BethelControllerTest.java), [BethelServiceTest.java](../src/test/java/com/bethelreport/backend/bethel/services/BethelServiceTest.java)
4. **Mini-Relatório de Impacto do Módulo**
   - **Redução de Volume** · 39 → 33 casos (−15,38%). Fontes de teste com 502 → 486 linhas (−3,19%).
   - **Qualidade e Cobertura Efetiva** · JaCoCo sem Docker de 20/26 (76,92%) para 20/26 (76,92%). Efeito sobre o Mutation Score permanece sem medição para este módulo.
5. **Resumo Técnico para PR/Task (BE-17)** · Enxugar a listagem de Bethels e preservar a matriz de acesso por escopo.

## Bootstrap

1. **Diagnóstico de Eficiência** · Os casos verificam criação, idempotência ou proteção de identidades.
2. **Plano de Poda e Consolidação** · Preservados os casos e as verificações de efeitos de gravação, que exercitam regras distintas.
3. **Código Refatorado** · [AdminBootstrapTest.java](../src/test/java/com/bethelreport/backend/bootstrap/AdminBootstrapTest.java)
4. **Mini-Relatório de Impacto do Módulo**
   - **Redução de Volume** · 6 → 6 casos (0,00%). Fontes de teste com 133 → 133 linhas (0,00%).
   - **Qualidade e Cobertura Efetiva** · JaCoCo sem Docker de 11/12 (91,67%) para 11/12 (91,67%). Efeito sobre o Mutation Score permanece sem medição para este módulo.
5. **Resumo Técnico para PR/Task (BE-17)** · Preservar os contratos de idempotência e proteção de identidade.

## Formulários

1. **Diagnóstico de Eficiência** · Os testes de estados publicado e encerrado repetiam o arranjo e a operação de edição.
2. **Plano de Poda e Consolidação** · Consolidados os estados inválidos com EnumSource e fixtures isoladas. Mantidos rascunho, publicação, encerramento e a proteção HTTP.
3. **Código Refatorado** · [FormControllerTest.java](../src/test/java/com/bethelreport/backend/forms/controllers/FormControllerTest.java), [FormServiceTest.java](../src/test/java/com/bethelreport/backend/forms/services/FormServiceTest.java)
4. **Mini-Relatório de Impacto do Módulo**
   - **Redução de Volume** · 27 → 25 casos (−7,41%). Fontes de teste com 470 → 457 linhas (−2,77%).
   - **Qualidade e Cobertura Efetiva** · JaCoCo sem Docker de 38/54 (70,37%) para 38/54 (70,37%). Efeito sobre o Mutation Score permanece sem medição para este módulo.
5. **Resumo Técnico para PR/Task (BE-17)** · Parametrizar edição fora do rascunho e reunir as negativas HTTP.

## Convites

1. **Diagnóstico de Eficiência** · A suíte repetia criação e negativas por Bethel. Parte da prova de persistência dependia da sequência de chamadas.
2. **Plano de Poda e Consolidação** · Removidos casos duplicados. Consolidadas traduções HTTP por operação. Fortalecidos o convite retornado, os dados enviados à persistência, a ausência de efeitos em negativas e a limpeza do contexto.
3. **Código Refatorado** · [InvitationControllerTest.java](../src/test/java/com/bethelreport/backend/invitations/controllers/InvitationControllerTest.java), [InvitationServiceTest.java](../src/test/java/com/bethelreport/backend/invitations/services/InvitationServiceTest.java)
4. **Mini-Relatório de Impacto do Módulo**
   - **Redução de Volume** · 32 → 27 casos (−15,62%). Fontes de teste com 627 → 601 linhas (−4,15%).
   - **Qualidade e Cobertura Efetiva** · JaCoCo sem Docker de 21/28 (75,00%) para 21/28 (75,00%). Efeito sobre o Mutation Score permanece sem medição para este módulo.
5. **Resumo Técnico para PR/Task (BE-17)** · Remover duplicatas no fluxo de convites e verificar contrato e efeitos de fronteira.

## Mensageria

1. **Diagnóstico de Eficiência** · O caso existente verifica roteamento e confirmação na fronteira real da mensageria.
2. **Plano de Poda e Consolidação** · Preservado o caso de entrega ao broker. O caminho de falha de confirmação permanece fora desta mudança.
3. **Código Refatorado** · [EmailPublisherTest.java](../src/test/java/com/bethelreport/backend/message/publishers/EmailPublisherTest.java)
4. **Mini-Relatório de Impacto do Módulo**
   - **Redução de Volume** · 1 → 1 casos (0,00%). Fontes de teste com 36 → 36 linhas (0,00%).
   - **Qualidade e Cobertura Efetiva** · JaCoCo sem Docker de 2/4 (50,00%) para 2/4 (50,00%). Efeito sobre o Mutation Score permanece sem medição para este módulo.
5. **Resumo Técnico para PR/Task (BE-17)** · Preservar o contrato de publicação de mensagem.

## Notificações

1. **Diagnóstico de Eficiência** · O teste de leitura aceitava qualquer paginação e não exercitava uma segunda leitura. A validação dos três limites não tinha testes diretos.
2. **Plano de Poda e Consolidação** · Removida a verificação redundante após a listagem. Fortalecidos o filtro por e-mail, a página solicitada, a idempotência do primeiro horário de leitura e a mensagem exata em três entradas inválidas parametrizadas. A data da fixture é fixa.
3. **Código Refatorado** · [NotificationRepositoryTest.java](../src/test/java/com/bethelreport/backend/notifications/repositories/NotificationRepositoryTest.java), [NotificationServiceTest.java](../src/test/java/com/bethelreport/backend/notifications/services/NotificationServiceTest.java)
4. **Mini-Relatório de Impacto do Módulo**
   - **Redução de Volume** · 7 → 10 casos (+42,86%). Fontes de teste com 310 → 328 linhas (+5,81%).
   - **Qualidade e Cobertura Efetiva** · JaCoCo sem Docker de 20/38 (52,63%) para 24/38 (63,16%). PIT em `NotificationService` de 25/38 (65,79%) para 25/38 (65,79%).
5. **Resumo Técnico para PR/Task (BE-17)** · Cobrir as fronteiras de paginação e a idempotência da leitura de notificações.

## Permissões

1. **Diagnóstico de Eficiência** · Atribuição de papéis repetia preparação e asserções. Parte das negativas administrativas exercitava o mesmo contrato HTTP.
2. **Plano de Poda e Consolidação** · Consolidadas atribuições por papel e escopo. Mantida a parametrização dos papéis sem acesso administrativo e as negativas de alteração ou exclusão. Preservada a distinção entre papel local sem Bethel e papel global com Bethel.
3. **Código Refatorado** · [PermissionControllerTest.java](../src/test/java/com/bethelreport/backend/permissions/controllers/PermissionControllerTest.java), [AdministratorServiceTest.java](../src/test/java/com/bethelreport/backend/permissions/services/AdministratorServiceTest.java), [AuthorizationServiceTest.java](../src/test/java/com/bethelreport/backend/permissions/services/AuthorizationServiceTest.java), [PermissionServiceTest.java](../src/test/java/com/bethelreport/backend/permissions/services/PermissionServiceTest.java)
4. **Mini-Relatório de Impacto do Módulo**
   - **Redução de Volume** · 56 → 49 casos (−12,50%). Fontes de teste com 814 → 813 linhas (−0,12%).
   - **Qualidade e Cobertura Efetiva** · JaCoCo sem Docker de 83/116 (71,55%) para 86/116 (74,14%). Efeito sobre o Mutation Score permanece sem medição para este módulo.
5. **Resumo Técnico para PR/Task (BE-17)** · Consolidar autorização por papel e escopo em permissões.

## Publicações

1. **Diagnóstico de Eficiência** · A fixture de criação lia o relógio repetidamente. Publicação, anexos e escopo têm contratos distintos.
2. **Plano de Poda e Consolidação** · Fixada a data de atividade da fixture de criação. Preservadas as provas de anexos e privacidade, incluindo os testes de persistência.
3. **Código Refatorado** · [PublicationRepositoryTest.java](../src/test/java/com/bethelreport/backend/PublicationRepositoryTest.java), [PublicationControllerTest.java](../src/test/java/com/bethelreport/backend/publications/controllers/PublicationControllerTest.java)
4. **Mini-Relatório de Impacto do Módulo**
   - **Redução de Volume** · 23 → 23 casos (0,00%). Fontes de teste com 735 → 736 linhas (+0,14%).
   - **Qualidade e Cobertura Efetiva** · JaCoCo sem Docker de 132/171 (77,19%) para 132/171 (77,19%). Efeito sobre o Mutation Score permanece sem medição para este módulo.
5. **Resumo Técnico para PR/Task (BE-17)** · Tornar fixa a data da criação na fixture de publicações.

## Relatórios

1. **Diagnóstico de Eficiência** · Quatro testes de entradas inválidas repetiam a preparação. Os casos positivos não distinguiam todos os tipos de resposta.
2. **Plano de Poda e Consolidação** · Consolidadas as entradas válidas e inválidas em duas parametrizações. Fortalecidos o conteúdo exato retornado para número, data, booleano e seleção e a ausência de alteração após rejeição. Agrupadas as negativas HTTP de escrita e reabertura.
3. **Código Refatorado** · [ReportControllerTest.java](../src/test/java/com/bethelreport/backend/reports/controllers/ReportControllerTest.java), [ReportServiceTest.java](../src/test/java/com/bethelreport/backend/reports/services/ReportServiceTest.java)
4. **Mini-Relatório de Impacto do Módulo**
   - **Redução de Volume** · 43 → 46 casos (+6,98%). Fontes de teste com 725 → 706 linhas (−2,62%).
   - **Qualidade e Cobertura Efetiva** · JaCoCo sem Docker de 65/93 (69,89%) para 71/93 (76,34%). PIT em `ReportService` de 51/67 (76,12%) para 51/67 (76,12%).
5. **Resumo Técnico para PR/Task (BE-17)** · Parametrizar tipos de resposta e verificar estado e contrato HTTP de relatórios.

## Armazenamento

1. **Diagnóstico de Eficiência** · Uma configuração ausente podia mascarar a outra. As fronteiras exatas de nome e tamanho e a distinção de assinaturas tinham lacunas.
2. **Plano de Poda e Consolidação** · Parametrizadas as condições de configuração ausente. Fortalecidos os limites de bytes e nome, o status retornado e a distinção entre WebP e RIFF incompatível.
3. **Código Refatorado** · [MinioStorageIntegrationTest.java](../src/test/java/com/bethelreport/backend/storage/MinioStorageIntegrationTest.java), [StorageCleanupTest.java](../src/test/java/com/bethelreport/backend/storage/StorageCleanupTest.java), [UploadPolicyTest.java](../src/test/java/com/bethelreport/backend/storage/UploadPolicyTest.java)
4. **Mini-Relatório de Impacto do Módulo**
   - **Redução de Volume** · 6 → 10 casos (+66,67%). Fontes de teste com 154 → 190 linhas (+23,38%).
   - **Qualidade e Cobertura Efetiva** · JaCoCo sem Docker de 35/75 (46,67%) para 45/75 (60,00%). PIT em `UploadPolicy` de 33/55 (60,00%) para 47/55 (85,45%).
5. **Resumo Técnico para PR/Task (BE-17)** · Testar cada condição independente de configuração e os limites de upload.

## Transações

1. **Diagnóstico de Eficiência** · Alguns valores repetiam a mesma violação de escala. A combinação de campos inválidos tornava ambígua a rejeição do enum.
2. **Plano de Poda e Consolidação** · Removida uma entrada redundante de escala. Parametrizados corpo, valor, descrição, filtros e perfil. Fortalecidos o mínimo de 0,01, o máximo de 2.000 caracteres e a ausência de acesso à persistência em entradas inválidas.
3. **Código Refatorado** · [TransactionRepositoryTest.java](../src/test/java/com/bethelreport/backend/TransactionRepositoryTest.java), [TransactionControllerTest.java](../src/test/java/com/bethelreport/backend/transactions/TransactionControllerTest.java), [TransactionMapperTest.java](../src/test/java/com/bethelreport/backend/transactions/TransactionMapperTest.java)
4. **Mini-Relatório de Impacto do Módulo**
   - **Redução de Volume** · 29 → 30 casos (+3,45%). Fontes de teste com 458 → 472 linhas (+3,06%).
   - **Qualidade e Cobertura Efetiva** · JaCoCo sem Docker de 27/44 (61,36%) para 27/44 (61,36%). Efeito sobre o Mutation Score permanece sem medição para este módulo.
5. **Resumo Técnico para PR/Task (BE-17)** · Preservar isolamento por Bethel e testar limites inclusivos e entradas vizinhas em transações.

## Usuários e admissão

1. **Diagnóstico de Eficiência** · O sucesso da listagem repetia o endpoint. A admissão simulava o mapper e a suíte mantinha contexto de segurança após a execução.
2. **Plano de Poda e Consolidação** · Removida a listagem redundante, com contrato validado pela resposta do filtro. Consolidadas traduções HTTP por operação. Admissão usa mapper real e um caso parametrizado para cada estado do cadastro. Limpado o contexto de segurança por teste.
3. **Código Refatorado** · [UserRepositoryTest.java](../src/test/java/com/bethelreport/backend/UserRepositoryTest.java), [UserControllerTest.java](../src/test/java/com/bethelreport/backend/users/controllers/UserControllerTest.java), [AdmissionServiceTest.java](../src/test/java/com/bethelreport/backend/users/services/AdmissionServiceTest.java), [UserServiceTest.java](../src/test/java/com/bethelreport/backend/users/services/UserServiceTest.java)
4. **Mini-Relatório de Impacto do Módulo**
   - **Redução de Volume** · 58 → 54 casos (−6,90%). Fontes de teste com 1074 → 1061 linhas (−1,21%).
   - **Qualidade e Cobertura Efetiva** · JaCoCo sem Docker de 54/78 (69,23%) para 55/78 (70,51%). Efeito sobre o Mutation Score permanece sem medição para este módulo.
5. **Resumo Técnico para PR/Task (BE-17)** · Enxugar a listagem e validar admissão e autorização com dados reais.

## Contexto da aplicação

1. **Diagnóstico de Eficiência** · O teste contextLoads tinha corpo vazio e validava apenas a inicialização genérica do Spring.
2. **Plano de Poda e Consolidação** · Removido o smoke test genérico. Os testes HTTP e os testes de integração específicos continuam no código.
3. **Código Refatorado** · [TestBackendApplication.java](../src/test/java/com/bethelreport/backend/TestBackendApplication.java), [TestcontainersConfiguration.java](../src/test/java/com/bethelreport/backend/TestcontainersConfiguration.java)
4. **Mini-Relatório de Impacto do Módulo**
   - **Redução de Volume** · 1 → 0 casos (−100,00%). Fontes de teste com 48 → 35 linhas (−27,08%).
   - **Qualidade e Cobertura Efetiva** · Sem medição JaCoCo para este módulo nesta rodada. Efeito sobre o Mutation Score permanece sem medição para este módulo.
5. **Resumo Técnico para PR/Task (BE-17)** · Remover o teste sem asserções que inicializava toda a aplicação.

## Keycloak SPI

1. **Diagnóstico de Eficiência** · A comparação de JSON em texto fixava a ordem das propriedades, que não faz parte do contrato.
2. **Plano de Poda e Consolidação** · Mantidos os dois cenários. Fortalecida a comparação estrutural dos campos, valores nulos e caracteres escapados.
3. **Código Refatorado** · [EmailMessageTest.java](../keycloak-spi/src/test/java/email/EmailMessageTest.java)
4. **Mini-Relatório de Impacto do Módulo**
   - **Redução de Volume** · 2 → 2 casos (0,00%). Fontes de teste com 28 → 43 linhas (+53,57%).
   - **Qualidade e Cobertura Efetiva** · Sem medição JaCoCo para este módulo nesta rodada. Efeito sobre o Mutation Score permanece sem medição para este módulo.
5. **Resumo Técnico para PR/Task (BE-17)** · Conferir o conteúdo serializado do e-mail com o JSON analisado.

## Validação

- 308 casos da aplicação e 2 do SPI aprovados. As seis integrações com Testcontainers ficaram pendentes porque o Docker Engine Linux permaneceu indisponível.
- Spotless e Checkstyle aprovados no Maven. PMD aprovado em execução offline após o Maven encontrar um erro de permissão de escrita no cache local durante a tentativa online.
- Os 14 mutantes adicionais foram detectados em UploadPolicy. Entre eles, oito exercitam a identificação de WebP. Os 109 mutantes já mortos na linha de base continuaram mortos no recorte PIT.

## Reprodução

```powershell
.\mvnw.cmd -o org.jacoco:jacoco-maven-plugin:0.8.13:prepare-agent '-Djacoco.append=false' '-Dtest=!BackendApplicationTests,!*RepositoryTest,!*IntegrationTest' verify org.jacoco:jacoco-maven-plugin:0.8.13:report
.\mvnw.cmd -f keycloak-spi/pom.xml test
.\mvnw.cmd -Pmutation '-DtargetClasses=com.bethelreport.backend.reports.services.ReportService,com.bethelreport.backend.storage.UploadPolicy,com.bethelreport.backend.notifications.services.NotificationService' '-DtargetTests=*ReportServiceTest,*UploadPolicyTest,*NotificationServiceTest' org.pitest:pitest-maven:mutationCoverage
```

A redução de métodos e casos preserva cenários com resultados de negócio distintos. Algumas janelas de negócio continuam relativas ao relógio da aplicação. O relatório não certifica determinismo total nem ganho de mutação fora do recorte medido.

## Segunda rodada · Contratos HTTP e valores-limite

A rodada anterior é a base de comparação desta seção. A meta de 87% foi acompanhada no JaCoCo para ramos. O PIT mede separadamente a detecção de mutantes em Relatórios, Notificações e UploadPolicy.

| Métrica | Rodada anterior | Segunda rodada |
|---|---:|---:|
| Métodos de teste no backend | 286 | 267 |
| Linhas das fontes de teste, incluindo SPI e fixtures | 6.097 | 6.081 |
| Casos JUnit executados no backend sem Docker | 308 | 343 |
| Contextos Spring nos testes HTTP | 8 | 3 |
| Linhas JaCoCo sem Docker | 84,38% | 85,30% |
| Ramos JaCoCo sem Docker | 71,05% | 71,98% |
| PIT nas três classes medidas | 123/160 (76,88%) | 128/160 (80,00%) |
| PIT em UploadPolicy | 47/55 (85,45%) | 50/55 (90,91%) |

- A matriz HTTP distingue requisição anônima, token inválido, usuário sem admissão, vínculo inativo ou inexistente e papel sem acesso. Os casos exercitam a configuração Spring Security real e verificam status, corpo e bloqueio antes da chamada ao serviço. Transações e publicações usam contextos próprios com os serviços reais.
- O teste do handler verifica a estrutura JSON completa. A matriz substitui traduções já exercitadas em controllers com serviços simulados.
- Admissão e Notificações passaram a ter casos HTTP positivos. A clonagem de formulário compara os campos completos. Publicação, submissão e reabertura verificam a emissão para a fronteira de notificações.
- Datas de formulário exercitam igualdade, um dia anterior e um dia posterior. A política de upload cobre assinaturas mínimas, arquivos com um byte a menos, arquivo vazio, extensão ausente e extensão proibida.
- As seis integrações com Testcontainers ficaram fora da medição porque o Docker Engine permaneceu indisponível.

[Configuração compartilhada](../src/test/java/com/bethelreport/backend/web/ControllerSliceTest.java) · [Matriz HTTP](../src/test/java/com/bethelreport/backend/web/HttpSecurityContractTest.java) · [Contrato de erros](../src/test/java/com/bethelreport/backend/exceptions/GlobalExceptionHandlerTest.java) · [Limites de upload](../src/test/java/com/bethelreport/backend/storage/UploadPolicyTest.java)

## Terceira rodada · Consolidação dos testes unitários

| Métrica | Segunda rodada | Terceira rodada |
|---|---:|---:|
| Métodos JUnit no backend | 267 | 247 |
| Métodos JUnit com Keycloak SPI | 269 | 249 |
| Linhas de código de teste com Keycloak SPI | 6.081 | 5.970 |
| Casos unitários no backend | 205 | 201 |
| Casos unitários com Keycloak SPI | 207 | 203 |
| Casos executados no backend sem Docker | 343 | 339 |

O teto de 250 é atingido para métodos da suíte e para execuções unitárias. O total de execuções do backend também inclui as linhas dos testes parametrizados HTTP e os contratos MVC. Seis casos com Testcontainers permanecem fora da medição sem Docker.

- Bethel, usuários e convites exercitam o ciclo de vida na mesma fixture e verificam a transição de estado ou o efeito persistido. Operações rejeitadas continuam com um resultado JUnit por entrada.
- Formulários cobrem a falta de campo, de data inicial e de data final isoladamente. Relatórios compartilham preparação para estados e fronteiras da janela de preenchimento e verificam resposta e submissão no fluxo reaberto.
- JaCoCo sem Docker. Linhas 85,30% → 85,30%. Ramos 71,98% → 72,11%.
- PIT no mesmo recorte de três classes. Mutantes detectados de 128/160 para 129/160. Mutantes recém-detectados 1. Regressões 0.

## Quarta rodada · Poda de testes unitários

A comparação parte da terceira rodada. Casos são execuções JUnit, incluindo cada linha parametrizada. A cobertura usa o mesmo recorte sem Docker. O PIT usa as mesmas três classes e os mesmos 160 mutantes. Os 14 casos de Formulários foram reexecutados após consolidar as leituras no fluxo de criação. O JaCoCo acumulou as execuções.

| Métrica | Antes | Depois |
|---|---:|---:|
| Casos unitários do backend | 201 | 193 |
| Métodos de teste do backend | 247 | 236 |
| Linhas cobertas na aplicação | 1747/2048 (85,30%) | 1751/2048 (85,50%) |
| Ramos cobertos na aplicação | 543/753 (72,11%) | 544/753 (72,24%) |
| PIT no recorte | 129/160 (80,6%) | 141/160 (88,1%) |

331 casos do backend passaram. Seis integrações continuam fora da medição porque utilizam Docker. O PIT detectou 12 mutantes adicionais e registrou 0 regressões.

### Bethel

1. **Diagnóstico de Excesso Unitário** · Um resultado vazio voltava diretamente do repositório. O teste de leitura isolado só retornava um atributo da fixture.
2. **Plano de Poda e Consolidação** · Removidos o teste de lista vazia e o método isolado de leitura. Consolidada a leitura no ciclo de desativação e reativação. Fortalecida a comparação da lista normalizada com itens e ordem exatos.
3. **Código Refatorado** · [BethelServiceTest.java](../src/test/java/com/bethelreport/backend/bethel/services/BethelServiceTest.java)
4. **Mini-Relatório de Impacto do Módulo**
   - **Redução de Testes Unitários** · 16 → 14 execuções (-12,50%), 12 → 10 métodos e 218 → 208 linhas de teste.
   - **Qualidade e Cobertura Efetiva** · Ramos de 13/14 (92,86%) para 13/14 (92,86%). Sem comparação PIT direta para esta classe.
5. **Resumo Técnico para PR/Task (BE-17)** · Eliminar a listagem vazia redundante e verificar o contrato de filtro e o estado final.

### Formulários

1. **Diagnóstico de Excesso Unitário** · Os casos de listagem e leitura bem-sucedida testavam encaminhamento ao repositório e mapeamento trivial.
2. **Plano de Poda e Consolidação** · Removidos os dois casos de passagem como testes isolados. A leitura individual e a listagem agora conferem os mesmos dados no fluxo de criação do rascunho. Preservados o 404 de formulário ausente, a validação independente de datas e campos, as transições de estado e a cópia integral de campos.
3. **Código Refatorado** · [FormServiceTest.java](../src/test/java/com/bethelreport/backend/forms/services/FormServiceTest.java)
4. **Mini-Relatório de Impacto do Módulo**
   - **Redução de Testes Unitários** · 16 → 14 execuções (-12,50%), 12 → 10 métodos e 246 → 238 linhas de teste.
   - **Qualidade e Cobertura Efetiva** · Ramos de 30/36 (83,33%) para 30/36 (83,33%). Sem comparação PIT direta para esta classe.
5. **Resumo Técnico para PR/Task (BE-17)** · Podar verificações de passagem e preservar validações e ciclo de vida de formulários.

### Permissões e administradores

1. **Diagnóstico de Excesso Unitário** · Os cenários felizes fragmentavam o ciclo de vida. O mapper simulado reconstruía a resposta no próprio teste e a autorização do Bethel de destino dependia da sequência de chamadas.
2. **Plano de Poda e Consolidação** · Consolidados leitura, desativação e reativação da permissão. Reunidas criação, movimentação e remoção de vínculo administrativo. Substituído o mock do mapper pela implementação real. Vinculada a negativa de autorização ao Bethel de destino e conferidos os identificadores retornados.
3. **Código Refatorado** · [PermissionServiceTest.java](../src/test/java/com/bethelreport/backend/permissions/services/PermissionServiceTest.java), [AdministratorServiceTest.java](../src/test/java/com/bethelreport/backend/permissions/services/AdministratorServiceTest.java)
4. **Mini-Relatório de Impacto do Módulo**
   - **Redução de Testes Unitários** · 32 → 28 execuções (-12,50%), 30 → 26 métodos e 503 → 458 linhas de teste.
   - **Qualidade e Cobertura Efetiva** · Ramos de 27/32 (84,38%) para 27/32 (84,38%). Sem comparação PIT direta para esta classe.
5. **Resumo Técnico para PR/Task (BE-17)** · Usar mapper real e validar os ciclos de vínculo, com autorização pelo destino.

### Notificações

1. **Diagnóstico de Excesso Unitário** · O teste de listagem usava um valor interior e deixava passar alterações nos limites. A contagem avulsa e a persistência conferiam só parte do contrato.
2. **Plano de Poda e Consolidação** · Consolidada a contagem de não lidas com a leitura e sua repetição. Parametrizados os limites inclusivos 1 e 100 e os casos de identificação ausente e de outro destinatário. Fortalecidas a associação ao destinatário, a deduplicação, a mensagem persistida e a data de criação.
3. **Código Refatorado** · [NotificationServiceTest.java](../src/test/java/com/bethelreport/backend/notifications/services/NotificationServiceTest.java)
4. **Mini-Relatório de Impacto do Módulo**
   - **Redução de Testes Unitários** · 9 → 10 execuções (+11,11%), 7 → 6 métodos e 190 → 207 linhas de teste.
   - **Qualidade e Cobertura Efetiva** · Ramos de 15/20 (75,00%) para 16/20 (80,00%). PIT de 25/38 (65,8%) para 33/38 (86,8%).
5. **Resumo Técnico para PR/Task (BE-17)** · Testar limites inclusivos, ownership e estado persistido das notificações.

### Relatórios

1. **Diagnóstico de Excesso Unitário** · Criação e edição de resposta repetiam a preparação. Havia dois testes positivos para a janela reaberta, mas faltava uma prova de posse ao submeter.
2. **Plano de Poda e Consolidação** · Consolidados criação e atualização da mesma resposta, com identidade, vínculo e atualização de auditoria. Removido o caso reaberto duplicado. Parametrizadas a edição e a submissão sem posse, com tipo de erro, mensagem e ausência de alteração.
3. **Código Refatorado** · [ReportServiceTest.java](../src/test/java/com/bethelreport/backend/reports/services/ReportServiceTest.java)
4. **Mini-Relatório de Impacto do Módulo**
   - **Redução de Testes Unitários** · 36 → 35 execuções (-2,78%), 25 → 23 métodos e 482 → 467 linhas de teste.
   - **Qualidade e Cobertura Efetiva** · Ramos de 37/42 (88,10%) para 37/42 (88,10%). PIT de 54/67 (80,6%) para 58/67 (86,6%).
5. **Resumo Técnico para PR/Task (BE-17)** · Reduzir fluxos duplicados e provar ownership na submissão e efeitos de auditoria.

## Quinta rodada · Meta de 75% sem aumentar a suíte

| Métrica | Antes | Depois |
|---|---:|---:|
| Casos unitários do backend | 193 | 193 |
| Casos executados no backend sem Docker | 331 | 331 |
| Métodos JUnit incluindo o SPI | 238 | 231 |
| Linhas de código de teste incluindo fixtures e SPI | 5909 | 5895 |
| JaCoCo linhas sem Docker | 1751/2048 (85,50%) | 1763/2048 (86,08%) |
| JaCoCo ramos sem Docker | 544/753 (72,24%) | 573/753 (76,10%) |
| PIT no recorte de três classes | 141/160 (88,12%) | 143/160 (89,38%) |

As lacunas cobertas incluem identidade ausente ou em branco, escopo administrativo sem vínculo, escopo do usuário alvo e atribuição inválida de permissão. A tabela de permissões mantém o mesmo número total de casos unitários do backend e confere tipos e mensagens exatos. Os testes de upload agora alteram, um byte por vez, partes relevantes das assinaturas aceitas e exigem a rejeição do conteúdo resultante dentro dos mesmos casos JUnit.

A validação inclui a reexecução de AuthorizationServiceTest após corrigir a fixture de JWT sem e-mail. O JaCoCo acumulou os dados dessa reexecução. Seis integrações com Testcontainers ficaram fora da medição. O perfil do PIT foi usado para comparação em três classes e sua configuração de produção permaneceu intacta.

## Atualização com a develop em 04/12/2026

O merge incorporou a develop no commit 9623029. Os testes foram adaptados aos contratos de paginação, formulários publicados e notificações. O fluxo de geração agora verifica a rejeição de transições inválidas, a persistência do arquivo na conclusão, a entrega dos bytes e a proteção contra eventos de status atrasados.

| Métrica após o merge | Resultado |
|---|---:|
| Métodos JUnit no backend | 248 |
| Métodos JUnit incluindo Keycloak SPI | 250 |
| Casos unitários do backend | 194 |
| Casos aprovados no backend | 364 (355 sem Docker e 9 com Testcontainers) |
| Casos aprovados no Keycloak SPI | 2 |
| Cobertura JaCoCo acumulada de ramos | 661/870 (75,98%) |
| Cobertura JaCoCo acumulada de linhas | 2.100/2.375 (88,42%) |
| PIT no mesmo recorte de três classes | 143/160 (89,38%) |

No recorte comparável sem Docker, a cobertura de ramos foi de 573/753 para 633/870. O merge aumentou o total de ramos instrumentados e a quantidade de ramos cobertos. Spotless, Checkstyle e PMD passaram. A comparação PIT preservou os mesmos 143 mutantes detectados.
