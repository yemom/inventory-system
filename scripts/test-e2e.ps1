param(
    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$PlaywrightArgs
)

$ErrorActionPreference = 'Stop'

$repoRoot = Split-Path -Parent $PSScriptRoot
$composeFile = Join-Path $repoRoot 'docker-compose.test.yml'
$projectName = "stockflow-e2e-$PID-$(Get-Random)"
$frontendDir = Join-Path $repoRoot 'frontend'
$composeArgs = @('compose', '-p', $projectName, '-f', $composeFile)
$previousTestDatabaseUrl = $env:TEST_DATABASE_URL
$previousTestDatabaseUsername = $env:TEST_DATABASE_USERNAME
$previousTestDatabasePassword = $env:TEST_DATABASE_PASSWORD

Push-Location $repoRoot
try {
    & docker @composeArgs up -d --wait postgres
    if ($LASTEXITCODE -ne 0) { throw 'Could not start the disposable PostgreSQL test database.' }

    $published = & docker @composeArgs port postgres 5432
    if ($LASTEXITCODE -ne 0 -or -not $published) { throw 'Could not determine the temporary PostgreSQL port.' }
    $port = ($published.Trim() -split ':')[-1]

    $env:TEST_DATABASE_URL = "jdbc:postgresql://127.0.0.1:$port/inventory_test_db"
    $env:TEST_DATABASE_USERNAME = 'stockflow'
    $env:TEST_DATABASE_PASSWORD = 'CI-Only-Test-Password-9f3a91c4'

    Push-Location $frontendDir
    try {
        if (-not $PlaywrightArgs -or $PlaywrightArgs.Count -eq 0) {
            & npm run test:e2e:chrome
        }
        elseif ($PlaywrightArgs -match '^--project(?:=|$)') {
            & npx playwright test @PlaywrightArgs
        }
        else {
            & npx playwright test --project=chrome @PlaywrightArgs
        }
        if ($LASTEXITCODE -ne 0) { throw 'Chrome E2E tests failed.' }
    }
    finally {
        Pop-Location
    }
}
finally {
    if ($null -eq $previousTestDatabaseUrl) {
        Remove-Item Env:TEST_DATABASE_URL -ErrorAction SilentlyContinue
    } else { $env:TEST_DATABASE_URL = $previousTestDatabaseUrl }
    if ($null -eq $previousTestDatabaseUsername) {
        Remove-Item Env:TEST_DATABASE_USERNAME -ErrorAction SilentlyContinue
    } else { $env:TEST_DATABASE_USERNAME = $previousTestDatabaseUsername }
    if ($null -eq $previousTestDatabasePassword) {
        Remove-Item Env:TEST_DATABASE_PASSWORD -ErrorAction SilentlyContinue
    } else { $env:TEST_DATABASE_PASSWORD = $previousTestDatabasePassword }
    & docker @composeArgs down -v --remove-orphans
    Pop-Location
}
