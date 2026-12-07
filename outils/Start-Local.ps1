param([switch]$SkipBuild)
$ErrorActionPreference = 'Stop'
$bankingRoot = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $bankingRoot
New-Item -ItemType Directory -Path '.run' -Force | Out-Null
if (-not $SkipBuild) {
    & mvn -B -q verify
    if ($LASTEXITCODE -ne 0) { throw 'Maven verification failed.' }
    Push-Location -LiteralPath 'interface-web'
    try { & npm ci --no-audit --no-fund; if ($LASTEXITCODE -ne 0) { throw 'npm ci failed.' }; & npm run build; if ($LASTEXITCODE -ne 0) { throw 'Frontend build failed.' } } finally { Pop-Location }
}
if (Test-Path -LiteralPath '.run/processes.json') { throw 'A previous local session is recorded. Run outils/Stop-Local.ps1 before starting another.' }
if (Test-Path -LiteralPath '.env') {
    foreach ($bankingLine in Get-Content -LiteralPath '.env') {
        if ($bankingLine -match '^([A-Z][A-Z0-9_]*)=(.*)$') { Set-Item -LiteralPath "Env:$($Matches[1])" -Value $Matches[2] }
    }
}
$previousAxonHost = $env:AXON_HOSTNAME
try {
    $env:AXON_HOSTNAME = 'localhost'
    & docker compose up -d axon-server
    if ($LASTEXITCODE -ne 0) { throw 'Axon Server did not start.' }
} finally { $env:AXON_HOSTNAME = $previousAxonHost }

function Wait-BankingUrl([string]$Url, [int]$Seconds = 150) {
    $bankingDeadline = [DateTime]::UtcNow.AddSeconds($Seconds)
    while ([DateTime]::UtcNow -lt $bankingDeadline) {
        try { $bankingResponse = Invoke-WebRequest -Uri $Url -TimeoutSec 4; if ($bankingResponse.StatusCode -eq 200) { return } } catch { }
        Start-Sleep -Seconds 2
    }
    throw "Timed out waiting for $Url. See .run logs."
}

$bankingProcesses = [System.Collections.Generic.List[object]]::new()
function Start-BankingService([string]$Module, [int]$Port) {
    $bankingJar = Join-Path $bankingRoot "$Module/target/$Module-1.0.0-SNAPSHOT.jar"
    if (-not (Test-Path -LiteralPath $bankingJar)) { throw "Missing jar: $bankingJar" }
    if (Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue) { throw "Port $Port is already in use." }
    $bankingProcess = Start-Process -FilePath 'java' -ArgumentList @('-Xms64m','-Xmx256m','-Dfile.encoding=UTF-8','-Ddisable-axoniq-console-message=true','-jar', ('"' + $bankingJar + '"')) -WorkingDirectory $bankingRoot -WindowStyle Hidden -RedirectStandardOutput (Join-Path $bankingRoot ".run/$Module.log") -RedirectStandardError (Join-Path $bankingRoot ".run/$Module.err.log") -PassThru
    $bankingProcesses.Add([pscustomobject]@{ module = $Module; pid = $bankingProcess.Id; path = $bankingJar })
    $bankingProcesses | ConvertTo-Json -AsArray | Set-Content -LiteralPath '.run/processes.json'
    Wait-BankingUrl "http://localhost:$Port/actuator/health/readiness"
    Write-Host "$Module ready on :$Port"
}

Wait-BankingUrl 'http://localhost:8024/actuator/health'
Start-BankingService 'service-configuration' 9999
Start-BankingService 'service-annuaire' 8761
Start-BankingService 'service-beneficiaires' 8081
Start-BankingService 'service-virements' 8082
Start-BankingService 'service-assistant' 8083
Start-BankingService 'service-passerelle' 8888
if (Get-NetTCPConnection -LocalPort 5173 -State Listen -ErrorAction SilentlyContinue) { throw 'Port 5173 is already in use.' }
$bankingVite = Join-Path $bankingRoot 'interface-web/node_modules/vite/bin/vite.js'
$bankingFrontend = Start-Process -FilePath 'node' -ArgumentList @(('"' + $bankingVite + '"'), '--host','0.0.0.0','--port','5173') -WorkingDirectory (Join-Path $bankingRoot 'interface-web') -WindowStyle Hidden -RedirectStandardOutput (Join-Path $bankingRoot '.run/frontend.log') -RedirectStandardError (Join-Path $bankingRoot '.run/frontend.err.log') -PassThru
$bankingProcesses.Add([pscustomobject]@{ module = 'interface-web'; pid = $bankingFrontend.Id; path = $bankingVite })
$bankingProcesses | ConvertTo-Json -AsArray | Set-Content -LiteralPath '.run/processes.json'
Wait-BankingUrl 'http://localhost:5173'
Write-Host 'Sahra Bank: http://localhost:5173. Logs and PIDs: .run/'
