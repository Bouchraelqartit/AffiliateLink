[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'

function Invoke-Docker {
    param([Parameter(Mandatory = $true)][string[]]$DockerArguments)

    & docker @DockerArguments
    if ($LASTEXITCODE -ne 0) {
        throw "Docker command failed: docker $($DockerArguments -join ' ')"
    }
}

$projectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
Push-Location $projectRoot
try {
    Invoke-Docker -DockerArguments @('info', '--format', '{{.ServerVersion}}') | Out-Null
    Invoke-Docker -DockerArguments @('volume', 'inspect', 'jenkins_home') | Out-Null

    $socketGroup = Invoke-Docker -DockerArguments @(
        'run', '--rm', '--entrypoint', 'sh',
        '--volume', '/var/run/docker.sock:/var/run/docker.sock',
        'postgres:16-alpine', '-c', 'stat -c %g /var/run/docker.sock'
    )
    $env:JENKINS_DOCKER_GID = ($socketGroup -join "`n").Trim()
    if ($env:JENKINS_DOCKER_GID -notmatch '^\d+$') {
        throw 'Could not determine the Docker socket group.'
    }

    $composeArguments = @('compose', '-f', 'compose.jenkins.yaml')
    Invoke-Docker -DockerArguments ($composeArguments + @('config', '--quiet'))
    Invoke-Docker -DockerArguments ($composeArguments + @('build'))

    $existingContainer = Invoke-Docker -DockerArguments @(
        'ps', '-a', '--filter', 'name=^/jenkins$', '--format', '{{.ID}}'
    )
    if ($existingContainer) {
        $containerJson = Invoke-Docker -DockerArguments @('inspect', 'jenkins')
        $container = @(($containerJson -join "`n") | ConvertFrom-Json)[0]
        $homeMount = @($container.Mounts | Where-Object {
            $_.Destination -eq '/var/jenkins_home' -and $_.Name -eq 'jenkins_home'
        })
        if ($homeMount.Count -ne 1) {
            throw 'The existing Jenkins container uses a different home volume. Check its mounts before proceeding.'
        }
        if ($container.Config.Labels.'com.docker.compose.project' -ne 'affiliatelink-ci') {
            $backupName = 'jenkins-before-ci-' + (Get-Date -Format 'yyyyMMdd-HHmmss-fff')
            Invoke-Docker -DockerArguments @('stop', 'jenkins')
            Invoke-Docker -DockerArguments @('rename', 'jenkins', $backupName)
            Write-Host "Previous container saved as $backupName. Home volume: jenkins_home."
        }
    }

    Invoke-Docker -DockerArguments ($composeArguments + @('up', '-d', '--no-build', '--wait', '--wait-timeout', '300'))
    Invoke-Docker -DockerArguments @('exec', 'jenkins', 'docker', 'version')
    Invoke-Docker -DockerArguments @('exec', 'jenkins', 'docker', 'buildx', 'version')
    Write-Host 'Jenkins is ready at http://localhost:8090/'
} catch {
    Write-Host 'Startup failed. Recent Jenkins logs follow.'
    & docker logs --tail 50 jenkins
    throw
} finally {
    Pop-Location
}
