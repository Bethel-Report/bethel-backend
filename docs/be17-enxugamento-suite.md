# BE-17 — Redução de execuções da suíte de back-end

## Balanço por módulo

A linha de base é o estado imediatamente anterior desta mesma branch, com 331 execuções JUnit na aplicação Spring Boot e 2 no Keycloak SPI. As contagens anteriores vêm da [primeira medição](be17-revisao-testes.md). Corrigi nela a contagem de métodos para incluir uma anotação JUnit com nome totalmente qualificado em permissões. Os totais de execuções estavam corretos. A contagem depois vem dos XMLs do Surefire. Cada teste parametrizado anterior conta uma execução por linha. Após a consolidação, cada matriz conta uma execução JUnit e continua enviando cada entrada ou requisição prevista em seu corpo.

| Módulo | Métodos | Execuções JUnit | Redução líquida | Linhas | Ramos |
|---|---:|---:|---:|---:|---:|
| Bethel | 39 → 34 | 39 → 34 | 5 | 95,24% → 95,24% | 76,92% → 76,92% |
| Bootstrap | 6 → 6 | 6 → 6 | 0 | 100,00% → 100,00% | 91,67% → 91,67% |
| Formulários | 26 → 24 | 27 → 24 | 3 | 96,53% → 96,53% | 71,15% → 71,15% |
| Convites | 30 → 27 | 30 → 27 | 3 | 94,68% → 94,68% | 75,00% → 75,00% |
| Keycloak na aplicação | 0 → 0 | 0 → 0 | 0 | 24,24% → 24,24% | 0,00% → 0,00% |
| Mensageria | 1 → 1 | 1 → 1 | 0 | 75,86% → 75,86% | 50,00% → 50,00% |
| Permissões | 44 → 45 | 58 → 45 | 13 | 78,53% → 78,53% | 73,68% → 73,68% |
| Publicações | 23 → 23 | 23 → 23 | 0 | 95,19% → 95,19% | 77,51% → 77,51% |
| Relatórios | 41 → 39 | 48 → 39 | 9 | 94,72% → 94,72% | 77,53% → 77,53% |
| Segurança | 0 → 0 | 0 → 0 | 0 | 100,00% → 100,00% | 100,00% → 100,00% |
| Exceções | 0 → 0 | 0 → 0 | 0 | 93,10% → 93,10% | 50,00% → 50,00% |
| Armazenamento | 9 → 9 | 10 → 9 | 1 | 81,43% → 81,43% | 68,00% → 68,00% |
| Transações | 16 → 16 | 30 → 16 | 14 | 94,37% → 94,37% | 75,00% → 75,00% |
| Usuários e admissão | 57 → 54 | 58 → 54 | 4 | 93,05% → 93,05% | 70,51% → 70,51% |
| Contexto da aplicação | 1 → 1 | 1 → 1 | 0 | 33,33% → 33,33% | — → — |
| Aplicação Spring Boot | 293 → 279 | 331 → 279 | 52 | 89,47% → 89,47% | 73,33% → 73,33% |
| Keycloak SPI | 2 → 2 | 2 → 2 | 0 | 23,40% → 23,40% | 38,89% → 38,89% |
| **Total** | **295 → 281** | **333 → 281** | **52** | — | — |

## Diagnóstico e decisões

- **Transações.** Executar cada entrada como um caso JUnit repetia a preparação do mesmo endpoint. Condensei os casos em quatro matrizes de contrato HTTP. Cada requisição ainda recebe asserções de status e a fronteira de persistência continua monitorada. O enum inválido agora é enviado com os demais campos válidos, isolando o motivo da rejeição.
- **Permissões.** Reuni os casos de atribuição em dois contratos, um para atores locais e outro para o Grande Conselho. Mantive cada operação negada para os perfis sem autorização de administrador e as quatro traduções HTTP de falhas administrativas.
- **Relatórios.** Reuni respostas válidas e inválidas por resultado observado, usando um relatório novo por entrada. As requisições HTTP de escrita inválida e as negativas de reabertura por papéis locais passaram a ter verificações agrupadas.
- **Bethel e formulários.** Reuni leituras e escritas submetidas à mesma política de acesso e agrupei entradas inválidas pela operação. Edição de formulários em estado publicado ou encerrado usa uma matriz com uma entidade nova por estado.
- **Convites e usuários.** Reuni traduções HTTP de falhas por operação ou regra de acesso. Preservei as requisições e as asserções de status e mensagem. Os stubs de criação de convites distinguem as entradas concretas, mantendo a independência dos resultados. A admissão agrupa as duas condições de atividade de um usuário registrado.
- **Armazenamento.** Reuni as duas condições de configuração incompleta em um teste e mantive cada uma isolada. Preservados os testes de assinatura, tamanho, nomes e integração do MinIO.

## Matrizes de equivalência e valores-limite

| Contrato | Classes válidas ou permitidas | Classes inválidas ou negadas |
|---|---|---|
| Transações monetárias | Valor mínimo de 0,01 e valor usual de 125,50 | Zero e negativo, escala maior que duas casas, mais de 17 dígitos inteiros |
| Descrição de transação | Texto normal e limite de 2.000 caracteres | Espaços em branco e 2.001 caracteres |
| Filtros de transações | Datas iguais como intervalo válido e paginação válida | Intervalo invertido, data ou tipo inválido, página −1, tamanho 0 ou 101 |
| Acesso a transações | Vínculo local ativo no próprio Bethel ou Grande Conselho | Outro Bethel, membro sem vínculo administrativo, vínculo inativo ou ausente |
| Atribuição de papel | Conselho local concede papel de membro no próprio Bethel. Grande Conselho atribui papel conforme seu escopo. | Papel local sem Bethel, papel global com Bethel, Bethel de terceiro e elevação indevida |
| Respostas de relatório | Decimal negativo, 29/02 de ano bissexto, booleanos verdadeiro e falso e opção cadastrada | Número não numérico, 29/02 de ano não bissexto, booleano inválido ou opção ausente |
| Edição de formulário | Rascunho | Publicado ou encerrado |
| Admissão | Usuário registrado ativo ou convite pendente conforme a regra | Usuário inativo, sem registro ou convite e JWT sem e-mail utilizável ou verificado |
| Upload | Arquivo no limite de bytes e nome com 255 caracteres | Um byte acima, nome com 256 caracteres, configuração ausente ou assinatura incompatível |

A matriz foi derivada dos contratos e do código do repositório. O documento Identifier citado no pedido não estava entre os materiais fornecidos nem foi encontrado pelos nomes pesquisados.

## Testabilidade e BE-17

Cada método continua independente da ordem de execução JUnit. As alterações ficam na suíte de testes. Serviços, injeções e fronteiras da aplicação foram preservados. A maior parte da redução vem de consolidar execuções em verificações de contrato. O número de verificações e de requisições executadas dentro de cada método permanece distinto da contagem JUnit.

Os grupos HTTP preservam o Spring Security real e as verificações de ausência de efeitos onde já existiam. A configuração de autorização é compartilhada somente quando o grupo exercita a mesma política. Nos serviços, entidades de relatório e formulário são recriadas para cada entrada da matriz. A pontuação de mutação fica pendente para execução do PIT. Para BE-17, priorize os mutantes de fronteira monetária, janela de preenchimento, escopo do Grande Conselho e assinatura de arquivo. Para testar janelas em instantes exatos sem depender do relógio do ambiente, uma melhoria futura é injetar `Clock` nas rotinas de data.

## Validação

- Aplicação com **279 execuções aprovadas** nos XMLs finais. A primeira execução completa exercitou PostgreSQL, RabbitMQ e MinIO. Um stub Mockito da matriz de permissões lançava a exceção anterior durante a própria configuração. Após a correção, foram reexecutados os 17 testes dos controllers de permissões e convites. O JaCoCo acumulou os dados dessa reexecução.
- Keycloak SPI com **2 execuções aprovadas** e cobertura medida separadamente.
- Spotless, Checkstyle e PMD passaram.

Uma execução completa em uma única rodada pode ser reproduzida com:

```powershell
.\mvnw.cmd org.jacoco:jacoco-maven-plugin:0.8.13:prepare-agent '-Djacoco.append=false' '-Dminio.test.image=bethel-minio:RELEASE.2025-10-15T17-29-55Z' verify org.jacoco:jacoco-maven-plugin:0.8.13:report
.\mvnw.cmd -f keycloak-spi/pom.xml test
```

A propriedade `minio.test.image` reaproveita a imagem local do MinIO. Em um ambiente que ainda não tem essa imagem, a omissão da propriedade permite que o teste faça a construção.

## Resumo para o card ou a PR

- Reduzir a suíte em **52 execuções JUnit**, de **333 para 281**, mantendo os exemplos distintos de autorização, validação e limites.
- Consolidar cenários por contrato de domínio ou HTTP, com as fronteiras de persistência e as integrações preservadas.
- Registrar linhas e ramos por módulo a partir do JaCoCo e manter a pontuação PIT como verificação da etapa BE-17.

