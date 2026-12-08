# Bethel Report Backend

## Sobre

API REST do Bethel Report. Centraliza as regras de negócio, o controle de acesso e a persistência dos dados usados pela interface web e pelo processamento assíncrono.

- Cadastro de Bethéis, gestão de usuários, perfis de acesso e convites via Keycloak.
- Gestão de formulários e respostas enviadas pelos membros.
- Publicação de atividades, orientações e comunicados com anexos no MinIO.
- Registro de receitas e despesas com resumo financeiro por Bethel.
- Solicitação de relatórios via RabbitMQ, acompanhamento do status e download autenticado.
- Consulta e marcação de leitura de notificações.

## Tecnologias

- Java 21
- Spring Boot 4.1.1
- PostgreSQL com Flyway
- Keycloak
- RabbitMQ
- MinIO

## Pré-requisitos

- Git
- Docker com Compose v2.20 ou superior para execução em contêiner. Os testes com Testcontainers também usam Docker.

## Guia de instalação

1. **Clone o repositório.**

   ```bash
   git clone https://github.com/Bethel-Report/bethel-backend.git
   cd bethel-backend
   ```

2. **Crie o arquivo de ambiente.**

   ```bash
   cp .env-example .env
   ```

   Preencha `DATASOURCE_USERNAME`, `DATASOURCE_PASSWORD`, `MINIO_ACCESS_KEY`, `MINIO_SECRET_KEY`, `KEYCLOAK_ADMIN`, `KEYCLOAK_ADMIN_PASSWORD` e `KEYCLOAK_ADMIN_CLIENT_SECRET`. Use as mesmas credenciais `RABBITMQ_USERNAME` e `RABBITMQ_PASSWORD` definidas no broker. Configure `BOOTSTRAP_ADMIN_ENABLED=true`, `BOOTSTRAP_ADMIN_EMAIL` e `BOOTSTRAP_ADMIN_PASSWORD` para criar o primeiro administrador do sistema. Defina `KEYCLOAK_EMAIL_FROM` com o endereço de envio usado pelo Worker. Para habilitar o login com Google, preencha `GOOGLE_CLIENT_ID` e `GOOGLE_CLIENT_SECRET`.

3. **Inicie o broker pelo guia de instalação.** O Compose do broker cria a rede compartilhada `net1`. [Message Broker](https://github.com/Bethel-Report/message-broker)

4. **Configure a URL JDBC no `.env`.** Use o nome de serviço `postgres` como host e o mesmo nome de banco definido em `DATASOURCE_DB`. Os endereços locais do Keycloak e do frontend vêm do Compose.

   ```dotenv
   DATASOURCE_URL=jdbc:postgresql://postgres:5432/bethel-report_db
   ```

5. **Instale as dependências nas imagens e inicie o ambiente.**

   ```bash
   docker compose up -d --build
   docker compose logs -f backend
   ```

   O Compose sobe PostgreSQL, MinIO, Keycloak e os serviços de observabilidade. Também configura o realm e cria a rede `bethel-observability`, usada pelo frontend e pelo Worker.

A API fica em `http://localhost:8080` e o Keycloak em `http://localhost:8081`. Para completar o fluxo de e-mails e relatórios, inicie também o Worker. [Worker](https://github.com/Bethel-Report/bethel-worker)

## Testes

Com JDK 21 e Docker em execução para o Testcontainers, rode na raiz do repositório.

```bash
./mvnw test
```

No Windows, use `mvnw.cmd` no lugar de `mvnw`.

### Testes de mutação

Com os mesmos pré-requisitos, execute o perfil de mutação do PIT.

```bash
./mvnw -Pmutation test-compile org.pitest:pitest-maven:mutationCoverage
```

O relatório fica em `target/pit-reports/index.html`.

### Testes de carga

Com k6 e PowerShell instalados, inicie o backend local via Docker e faça login no frontend com um usuário ativo. Copie o token Bearer de uma requisição autenticada no painel Rede do navegador. Na raiz do backend, informe o token sem o prefixo `Bearer` e rode o cenário de leitura do próprio perfil.

```powershell
$env:BETHEL_JWT = Read-Host 'Token de acesso'
./tests/k6/run.ps1 -Profile load -BaseUrl http://localhost:8080 -Authenticated -Routes '/api/users/me'
```

O script grava o resumo e as métricas em `tests/k6/results/`.
