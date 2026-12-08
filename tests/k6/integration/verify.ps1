param([string]$K6 = 'k6')

$ErrorActionPreference = 'Stop'
$vars = ConvertFrom-StringData -StringData (Get-Content (Join-Path $PSScriptRoot '.env.local') -Raw)
$keycloak = 'http://localhost:18083'
$backend = 'http://127.0.0.1:18082'
$realm = "$keycloak/admin/realms/bethel-report"
$admin = Invoke-RestMethod "$keycloak/realms/master/protocol/openid-connect/token" -Method Post -TimeoutSec 15 -Body @{
    grant_type='password'; client_id='admin-cli'
    username=$vars.KEYCLOAK_ADMIN; password=$vars.KEYCLOAK_ADMIN_PASSWORD
}
$adminHeaders = @{ Authorization = "Bearer $($admin.access_token)" }
function Call-Realm {
    param([string]$Path, [string]$Method = 'Get', $Body)
    $request = @{ Uri="$realm/$Path"; Headers=$adminHeaders; Method=$Method; TimeoutSec=15 }
    if ($null -ne $Body) {
        $request.ContentType = 'application/json'
        $request.Body = ConvertTo-Json -InputObject $Body -Depth 5 -Compress
    }
    $response = Invoke-RestMethod @request
    if ($response -is [array]) { foreach ($entry in $response) { $entry } } else { $response }
}

$user = @(Call-Realm ('users?exact=true&username=' + [uri]::EscapeDataString($vars.BOOTSTRAP_ADMIN_EMAIL)))[0]
if (!$user.id) { throw 'Usuário local de teste ausente. Verifique o bootstrap do Keycloak.' }
Call-Realm "users/$($user.id)/reset-password" Put @{
    type='password'; temporary=$false; value=$vars.BOOTSTRAP_ADMIN_PASSWORD
}
$clientId = 'bethel-k6-integration'
if (!@(Call-Realm "clients?clientId=$clientId")[0]) {
    Call-Realm 'clients' Post @{
        clientId=$clientId; enabled=$true; protocol='openid-connect'; publicClient=$true
        standardFlowEnabled=$false; directAccessGrantsEnabled=$true
    }
}
$response = Invoke-RestMethod "$keycloak/realms/bethel-report/protocol/openid-connect/token" -Method Post -TimeoutSec 15 -Body @{
    grant_type='password'; client_id=$clientId
    username=$vars.BOOTSTRAP_ADMIN_EMAIL; password=$vars.BOOTSTRAP_ADMIN_PASSWORD
}
$headers = @{ Authorization = "Bearer $($response.access_token)" }
$principal = Invoke-RestMethod "$backend/api/users/me" -Headers $headers -TimeoutSec 15
if (!$principal.id) { throw 'O backend ainda não concluiu o bootstrap do usuário.' }
$fixtureName = 'Fixture K6 Integracao'
$page = Invoke-RestMethod "$backend/api/bethels?name=$([uri]::EscapeDataString($fixtureName))" -Headers $headers -TimeoutSec 15
$fixture = $page.content | Where-Object name -eq $fixtureName | Select-Object -First 1
if (!$fixture.id) {
    $fixture = Invoke-RestMethod "$backend/api/bethels" -Method Post -Headers $headers -ContentType 'application/json' -TimeoutSec 15 -Body (
        @{
            number=84001; name=$fixtureName; foundationDate='2020-01-01'; city='Cidade de Teste'
            address='Rua de Teste, 1'; email='bethel@example.test'; sponsoringLodge='Loja de Teste'
        } | ConvertTo-Json -Compress
    )
}
if (!$fixture.id) { throw 'Bethel sintético ausente.' }

$previousToken = $env:BETHEL_JWT
try {
    $env:BETHEL_JWT = $response.access_token
    $options = @{
        K6=$K6; Profile='smoke'; BaseUrl=$backend; Authenticated=$true
        IntegrationFixtureBethelId=$fixture.id; ComposeProject='bethel-k6-int'
        Containers=@('bethel-k6-int-backend','bethel-k6-int-rabbitmq','bethel-k6-int-worker',
            'bethel-k6-int-minio','bethel-k6-int-postgres')
    }
    & (Join-Path $PSScriptRoot '../run.ps1') @options
    exit $LASTEXITCODE
} finally {
    $env:BETHEL_JWT = $previousToken
}
