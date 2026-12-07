$ErrorActionPreference = 'Stop'
$bankingRoot = Split-Path -Parent $PSScriptRoot
$bankingProcessFile = Join-Path $bankingRoot '.run/processes.json'
if (-not (Test-Path -LiteralPath $bankingProcessFile)) { Write-Host 'No local session recorded.'; return }
$bankingEntries = Get-Content -LiteralPath $bankingProcessFile -Raw | ConvertFrom-Json
foreach ($bankingEntry in @($bankingEntries) | Sort-Object -Property pid -Descending) {
    $bankingProcess = Get-CimInstance Win32_Process -Filter "ProcessId = $($bankingEntry.pid)" -ErrorAction SilentlyContinue
    if ($bankingProcess -and $bankingProcess.CommandLine -and $bankingProcess.CommandLine.Contains([string]$bankingEntry.path)) {
        Stop-Process -Id $bankingEntry.pid -ErrorAction SilentlyContinue
        Write-Host "Stopped $($bankingEntry.module)."
    } elseif ($bankingProcess) { Write-Warning "PID $($bankingEntry.pid) belongs to another command; left running." }
}
Remove-Item -LiteralPath $bankingProcessFile
Write-Host 'Local app processes stopped. Axon Server and its volumes are retained.'
