param(
    [ValidateSet('smoke', 'load', 'stress', 'spike', 'browser')]
    [string]$Profile = 'smoke',
    [uri]$BaseUrl = 'http://localhost:8080',
    [string[]]$Routes = @('/actuator/health'),
    [switch]$Authenticated,
    [int]$PublicationFixtureBethelId,
    [int]$IntegrationFixtureBethelId,
    [ValidateSet('full', 'attachments', 'report')]
    [string]$IntegrationFlow = 'full',
    [string]$K6 = 'k6',
    [string]$ComposeProject,
    [string[]]$Containers = @(),
    [int[]]$ProcessIds = @()
)

$ErrorActionPreference = 'Stop'
if (!$BaseUrl.IsLoopback -or $BaseUrl.Scheme -notin @('http','https') -or
    $BaseUrl.UserInfo -or $BaseUrl.Query -or $BaseUrl.Fragment) {
    throw 'Informe uma URL HTTP(S) local sem credenciais, query ou fragmento.'
}
if ($Authenticated -and !$env:BETHEL_JWT) { throw 'Defina BETHEL_JWT para o teste autenticado.' }
if ($PublicationFixtureBethelId -lt 0 -or ($PublicationFixtureBethelId -and
    (!$Authenticated -or $Profile -eq 'browser'))) {
    throw 'A carga mista exige ID positivo do Bethel, -Authenticated e um perfil HTTP.'
}
if ($IntegrationFixtureBethelId -lt 0 -or ($IntegrationFixtureBethelId -and
    (!$Authenticated -or $Profile -ne 'smoke' -or $PublicationFixtureBethelId))) {
    throw 'O smoke integrado exige ID positivo do Bethel e -Authenticated.'
}
if ($Profile -eq 'browser' -and (!$env:BETHEL_BROWSER_USER -or !$env:BETHEL_BROWSER_PASSWORD)) {
    throw 'Defina BETHEL_BROWSER_USER e BETHEL_BROWSER_PASSWORD para o navegador.'
}
if ($Routes | Where-Object { $_ -notmatch '^/(?!/)[^\s#\\]+$' -or $_.Contains(',') }) {
    throw 'Informe rotas relativas, sem espaços, fragmentos ou vírgulas.'
}

$root = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$k6Path = (Get-Command $K6 -CommandType Application).Source
$commit = git -C $root rev-parse HEAD
if ($LASTEXITCODE) { throw 'Falha ao identificar o commit.' }
$started = [DateTime]::UtcNow
$phase = if ($Profile -eq 'browser') {
    'browser'
} elseif ($PublicationFixtureBethelId) {
    'publication-mixed'
} elseif ($IntegrationFixtureBethelId) {
    'integration'
} elseif ($Authenticated) {
    'authenticated'
} else {
    'public'
}
$fixtureId = $PublicationFixtureBethelId + $IntegrationFixtureBethelId
$fixtureRun = if ($fixtureId) { [guid]::NewGuid().ToString('N') }
$scriptPath = if ($Profile -eq 'browser') {
    $Routes = @()
    Join-Path $PSScriptRoot 'scenarios/browser.js'
} elseif ($IntegrationFixtureBethelId) {
    $Routes = @()
    Join-Path $PSScriptRoot 'integration/smoke.js'
} else {
    Join-Path $root 'scripts/k6/bethel-routes.js'
}
$name = '{0}_{1}_{2}_{3}' -f $started.ToString('yyyyMMddTHHmmssfffZ'), $Profile, $phase, $commit.Substring(0, 8)
$run = New-Item -ItemType Directory -Path (Join-Path $PSScriptRoot "results/$name") -Force
$metadata = [ordered]@{
    startedUtc = $started.ToString('o')
    commit = $commit
    branch = git -C $root branch --show-current
    dirty = [bool](git -C $root status --porcelain)
    k6 = & $k6Path version
    profile = $Profile
    phase = $phase
    baseUrl = $BaseUrl.AbsoluteUri
    routes = $Routes
    publicationFixtureBethelId = $PublicationFixtureBethelId
    publicationFixtureRun = $fixtureRun
    integrationFixtureBethelId = $IntegrationFixtureBethelId
    integrationFlow = $IntegrationFlow
    composeProject = $ComposeProject
    containers = $Containers
    processIds = $ProcessIds
    os = [Environment]::OSVersion.VersionString
    logicalProcessors = [Environment]::ProcessorCount
    exitCode = $null
}
$metadataPath = Join-Path $run.FullName 'metadata.json'
$metadata | ConvertTo-Json -Depth 4 | Set-Content -Encoding UTF8 $metadataPath

$stats = $null
$hostStats = $null
try {
    if ($ProcessIds.Count) {
        $hostStats = Start-Job -ArgumentList $run.FullName,($ProcessIds -join ',') -ScriptBlock {
            param($path, $ids)
            $targets = [int[]]$ids.Split(',')
            $output = Join-Path $path 'host-process-stats.ndjson'
            while ($true) {
                $time = [DateTime]::UtcNow.ToString('o')
                Get-Process -Id $targets -ErrorAction SilentlyContinue | ForEach-Object {
                    [ordered]@{
                        time = $time
                        pid = $_.Id
                        name = $_.ProcessName
                        cpuSeconds = $_.CPU
                        workingSetBytes = $_.WorkingSet64
                        privateMemoryBytes = $_.PrivateMemorySize64
                    } | ConvertTo-Json -Compress
                } | Add-Content -Encoding UTF8 $output
                Start-Sleep -Seconds 2
            }
        }
    }
    if ($Containers.Count) {
        $stats = Start-Job -ArgumentList $run.FullName,($Containers -join ',') -ScriptBlock {
            param($path, $names)
            $targets = $names.Split(',')
            $PSNativeCommandUseErrorActionPreference = $false
            while ($true) {
                $time = [DateTime]::UtcNow.ToString('o')
                docker stats --no-stream --format '{{json .}}' @targets 2>> (Join-Path $path 'docker-stats.log') |
                    ForEach-Object {
                        @{ time = $time; stats = ($_ | ConvertFrom-Json) } | ConvertTo-Json -Depth 4 -Compress
                    } | Add-Content -Encoding UTF8 (Join-Path $path 'docker-stats.ndjson')
                Start-Sleep -Seconds 2
            }
        }
    }
    $PSNativeCommandUseErrorActionPreference = $false
    & $k6Path run --quiet --no-color --address 127.0.0.1:0 `
        --out "json=$(Join-Path $run.FullName 'metrics.ndjson.gz')" `
        --summary-export (Join-Path $run.FullName 'summary.json') `
        -e "BETHEL_BASE_URL=$($BaseUrl.AbsoluteUri)" -e "BETHEL_PHASE=$phase" `
        -e "BETHEL_PROFILE=$Profile" -e "BETHEL_PATHS=$($Routes -join ',')" `
        -e "BETHEL_FIXTURE_BETHEL=$fixtureId" -e "BETHEL_FIXTURE_RUN=$fixtureRun" `
        -e "BETHEL_INTEGRATION_FLOW=$IntegrationFlow" `
        $scriptPath 2>&1 |
        ForEach-Object { "$_" } | Tee-Object -FilePath (Join-Path $run.FullName 'k6.log')
    $metadata.exitCode = $LASTEXITCODE
} finally {
    $metadata.finishedUtc = [DateTime]::UtcNow.ToString('o')
    $metadata | ConvertTo-Json -Depth 4 | Set-Content -Encoding UTF8 $metadataPath
    if ($stats) { Stop-Job $stats; Remove-Job $stats }
    if ($hostStats) { Stop-Job $hostStats; Remove-Job $hostStats }
    if ($ComposeProject -or $Containers.Count) {
        $projectContainers = if ($ComposeProject) {
            docker ps -a --filter "label=com.docker.compose.project=$ComposeProject" --format '{{.Names}}'
        }
        (@($Containers) + @($projectContainers) | Where-Object { $_ } | Sort-Object -Unique) |
            ForEach-Object {
                $container = $_
                docker logs --timestamps --since $metadata.startedUtc --until $metadata.finishedUtc $container 2>&1 |
                    ForEach-Object { "[$container] $_" }
            } | Set-Content -Encoding UTF8 (Join-Path $run.FullName 'compose.log')
    }
    Write-Host "Artefatos em $($run.FullName)"
}
exit $metadata.exitCode
