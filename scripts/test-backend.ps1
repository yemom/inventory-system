param(
    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$MavenArgs
)

$ErrorActionPreference = 'Stop'

$repoRoot = Split-Path -Parent $PSScriptRoot
$composeFile = Join-Path $repoRoot 'docker-compose.test.yml'
$projectName = "stockflow-backend-$PID-$(Get-Random)"
$backendDir = Join-Path $repoRoot 'backend'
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

    Push-Location $backendDir
    try {
        if (-not $MavenArgs -or $MavenArgs.Count -eq 0) {
            $MavenArgs = @('test')
        }
        $maxAttempts = 4
        if (-not [string]::IsNullOrWhiteSpace($env:MAVEN_RETRY_MAX_ATTEMPTS)) {
            $maxAttempts = [Math]::Max(1, [int]$env:MAVEN_RETRY_MAX_ATTEMPTS)
        }
        for ($attempt = 1; $attempt -le $maxAttempts; $attempt++) {
            Write-Host "Maven attempt $attempt of $maxAttempts"
            $logFile = Join-Path ([System.IO.Path]::GetTempPath()) ("stockflow-maven-{0}.log" -f [guid]::NewGuid())
            $previousErrorAction = $ErrorActionPreference
            $ErrorActionPreference = 'Continue'
            try {
                & .\mvnw.cmd @MavenArgs 2>&1 | Tee-Object -FilePath $logFile
                $mavenExitCode = $LASTEXITCODE
            }
            finally {
                $ErrorActionPreference = $previousErrorAction
            }
            if ($mavenExitCode -eq 0) { break }

            $combined = Get-Content -Raw -Path $logFile
            $transient = $combined -match '(?i)(429|502|503|504|too many requests|rate limit|temporarily unavailable)'
            if (-not $transient -or $attempt -eq $maxAttempts) {
                throw "Backend Maven run failed with exit code $mavenExitCode."
            }
            $delay = $attempt * 15
            Write-Host "Transient Maven repository failure detected; retrying in ${delay}s"
            Start-Sleep -Seconds $delay
        }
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
