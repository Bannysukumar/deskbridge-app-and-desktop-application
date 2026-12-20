# Validates DeskBridge compose/env files. Runs `docker compose config` when Docker is available.
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

$required = @(
    "docker-compose.yml",
    "docker-compose.dev.yml",
    ".env.example",
    "infrastructure"
)

foreach ($path in $required) {
    if (-not (Test-Path $path)) {
        Write-Error "Missing required path: $path"
    }
}

Write-Host "Compose/env files present."

$docker = Get-Command docker -ErrorAction SilentlyContinue
if (-not $docker) {
    Write-Host "Docker not installed — skipping live compose validation."
    exit 0
}

docker compose -f docker-compose.yml config | Out-Null
Write-Host "docker compose config OK."
