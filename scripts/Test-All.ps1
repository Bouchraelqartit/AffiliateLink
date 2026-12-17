[CmdletBinding()]
param([string]$MavenExecutable = '')
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
Push-Location $projectRoot
try {
    & git diff --check
    if ($LASTEXITCODE -ne 0) { throw 'git diff --check failed.' }
    $docker = Get-Command docker -ErrorAction SilentlyContinue
    if ($null -eq $docker) { throw 'Docker is required for PostgreSQL integration tests. Start Docker Desktop.' }
    & docker info *> $null
    if ($LASTEXITCODE -ne 0) { throw 'Docker is unavailable. Start Docker Desktop, then retry.' }
    if ([string]::IsNullOrWhiteSpace($MavenExecutable)) {
        if ($env:OS -eq 'Windows_NT') { $MavenExecutable = Join-Path $projectRoot 'mvnw.cmd' }
        else { $MavenExecutable = Join-Path $projectRoot 'mvnw' }
    }
    & $MavenExecutable 'clean' 'verify'
    if ($LASTEXITCODE -ne 0) {
        throw 'Verification failed. See target/surefire-reports and target/failsafe-reports. No final merge should be performed.'
    }
    Write-Host 'All tests, module verification and coverage checks passed.' -ForegroundColor Green
} finally { Pop-Location }
