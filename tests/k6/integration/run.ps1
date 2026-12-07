param(
    [ValidateSet('config','broker','backend','worker','mail','status')]
    [string]$Action = 'config',
    [string]$WorkerRepo,
    [string]$BrokerRepo
)

$ErrorActionPreference = 'Stop'
$backend = (Resolve-Path (Join-Path $PSScriptRoot '../../..')).Path
$parent = Split-Path $backend -Parent
if (!$WorkerRepo) { $WorkerRepo = Join-Path $parent 'bethel-worker' }
if (!$BrokerRepo) { $BrokerRepo = Join-Path $parent 'bethel-message-broker' }

$envPath = Join-Path $PSScriptRoot '.env.local'
if (!(Test-Path -LiteralPath $envPath)) {
    $dbPassword = [guid]::NewGuid().ToString('N')
    $values = [ordered]@{
        DATASOURCE_URL='jdbc:postgresql://postgres:5432/bethel_k6'
        DATASOURCE_DB='bethel_k6'
        DATASOURCE_USERNAME='bethel_k6'
        DATASOURCE_PASSWORD=$dbPassword
        DATABASE_URL='jdbc:postgresql://postgres:5432/bethel_k6'
        DATABASE_USERNAME='bethel_k6'
        DATABASE_PASSWORD=$dbPassword
        RABBITMQ_USERNAME='bethel'
        RABBITMQ_PASSWORD=[guid]::NewGuid().ToString('N')
        RABBITMQ_VHOST='/'
        MINIO_ACCESS_KEY='bethel_k6'
        MINIO_SECRET_KEY=[guid]::NewGuid().ToString('N')
        MINIO_BUCKET='bethel-k6'
        KEYCLOAK_ADMIN='bethel_k6_admin'
        KEYCLOAK_ADMIN_PASSWORD=[guid]::NewGuid().ToString('N')
        KEYCLOAK_ADMIN_CLIENT_SECRET=[guid]::NewGuid().ToString('N')
        KEYCLOAK_ISSUER_URI='http://localhost:18083/realms/bethel-report'
        KC_HOSTNAME='http://localhost:18083'
        BOOTSTRAP_ADMIN_EMAIL='admin@bethelreport.local'
        BOOTSTRAP_ADMIN_PASSWORD="Local$([guid]::NewGuid().ToString('N'))"
        GOOGLE_CLIENT_ID=''
        GOOGLE_CLIENT_SECRET=''
        SMTP_HOST='mailpit'
        SMTP_PORT='1025'
        SMTP_USERNAME=''
        SMTP_PASSWORD=''
        MAIL_FROM='noreply@example.test'
        JAVA_TOOL_OPTIONS='-Xms96m -Xmx384m'
        KEYCLOAK_JAVA_HEAP='-Xms96m -Xmx384m'
        OTEL_HTTP_PORT='14318'
        OTEL_GRPC_PORT='14317'
        GRAFANA_PORT='13001'
        GRAFANA_ADMIN_PASSWORD=[guid]::NewGuid().ToString('N')
    }
    $values.GetEnumerator() | ForEach-Object { "$($_.Key)=$($_.Value)" } |
        Set-Content -LiteralPath $envPath -Encoding utf8
}

$runtime = Join-Path $PSScriptRoot 'runtime'
New-Item -ItemType Directory -Force -Path $runtime | Out-Null
$definitions = Join-Path $runtime 'definitions.json'
if (!(Test-Path -LiteralPath $definitions)) { '{}' | Set-Content -LiteralPath $definitions -Encoding utf8 }

$previousEnvFile = $env:BETHEL_K6_ENV_FILE
$previousBrokerSource = $env:BETHEL_K6_BROKER_SOURCE
$previousBrokerRuntime = $env:BETHEL_K6_BROKER_RUNTIME
try {
    $env:BETHEL_K6_ENV_FILE = $envPath
    $env:BETHEL_K6_BROKER_SOURCE = (Resolve-Path $BrokerRepo).Path
    $env:BETHEL_K6_BROKER_RUNTIME = $runtime
    $shared = @('compose','--env-file',$envPath)
    $broker = $shared + @('-p','bethel-k6-broker','-f',(Join-Path $BrokerRepo 'docker-compose.yml'),'-f',(Join-Path $PSScriptRoot 'broker.yaml'))
    $api = $shared + @('-p','bethel-k6-int','-f',(Join-Path $backend 'docker-compose.yaml'),'-f',(Join-Path $PSScriptRoot 'backend.yaml'))
    $worker = $shared + @('-p','bethel-k6-worker','-f',(Join-Path $WorkerRepo 'docker-compose.yaml'),'-f',(Join-Path $PSScriptRoot 'worker.yaml'))
    function Invoke-Compose {
        param([string[]]$Compose, [string[]]$Command)
        & docker @Compose @Command
        if ($LASTEXITCODE) { throw "Falha no Compose (código $LASTEXITCODE)." }
    }
    switch ($Action) {
        config {
            foreach ($project in @($broker,$api,$worker)) {
                Invoke-Compose $project @('config','--quiet')
            }
        }
        broker { Invoke-Compose $broker @('up','-d','--wait','--wait-timeout','180') }
        backend { Invoke-Compose $api @('up','-d','--wait','--wait-timeout','240') }
        worker { Invoke-Compose $worker @('up','-d','--wait','--wait-timeout','180') }
        mail { Invoke-Compose $worker @('up','-d','--wait','--wait-timeout','120','mailpit') }
        status {
            foreach ($project in @($broker,$api,$worker)) {
                Invoke-Compose $project @('ps','-a')
            }
        }
    }
} finally {
    $env:BETHEL_K6_ENV_FILE = $previousEnvFile
    $env:BETHEL_K6_BROKER_SOURCE = $previousBrokerSource
    $env:BETHEL_K6_BROKER_RUNTIME = $previousBrokerRuntime
}
