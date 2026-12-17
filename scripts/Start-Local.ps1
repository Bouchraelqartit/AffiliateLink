[CmdletBinding()]
param([ValidateRange(1,100000)][int]$PostbackLimit)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
foreach ($name in @('JWT_SECRET_BASE64', 'AFFILIATE_IP_HASH_SECRET_BASE64')) {
    $current = [Environment]::GetEnvironmentVariable($name, 'Process')
    if ([string]::IsNullOrWhiteSpace($current)) {
        $current = [Environment]::GetEnvironmentVariable($name, 'User')
        if ([string]::IsNullOrWhiteSpace($current)) {
            $bytes = New-Object byte[] 32
            $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
            try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
            $current = [Convert]::ToBase64String($bytes)
            [Environment]::SetEnvironmentVariable($name, $current, 'User')
        }
        [Environment]::SetEnvironmentVariable($name, $current, 'Process')
    }
}
if ($PSBoundParameters.ContainsKey('PostbackLimit')) {
    $env:POSTBACK_MAX_PER_MINUTE = [string]$PostbackLimit
}
Push-Location $projectRoot
try {
    & docker compose up -d postgres
    if ($LASTEXITCODE -ne 0) { throw 'PostgreSQL did not start. Check Docker Desktop.' }
    & (Join-Path $projectRoot 'mvnw.cmd') 'spring-boot:run'
    if ($LASTEXITCODE -ne 0) { throw 'Application startup failed. Read the Maven error above.' }
} finally { Pop-Location }
