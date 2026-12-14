param(
    [Parameter(Mandatory = $true, Position = 0)]
    [string[]]$MavenArgs
)

$ErrorActionPreference = 'Stop'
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
        $exitCode = $LASTEXITCODE
    }
    finally {
        $ErrorActionPreference = $previousErrorAction
    }

    if ($exitCode -eq 0) {
        exit 0
    }

    $combined = Get-Content -Raw -Path $logFile
    $transient = $combined -match '(?i)(429|502|503|504|too many requests|rate limit|temporarily unavailable)'
    if (-not $transient -or $attempt -eq $maxAttempts) {
        exit $exitCode
    }

    $delay = $attempt * 15
    Write-Host "Transient Maven repository failure detected; retrying in ${delay}s"
    Start-Sleep -Seconds $delay
}
