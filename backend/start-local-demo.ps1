. (Join-Path $PSScriptRoot "local-demo-common.ps1")

try {
    Import-MediSiumLocalEnvironment
    Assert-MediSiumHospitalPassword
    Assert-MediSiumEmailOtpConfiguration
    Enable-MediSiumJava21
    Initialize-MediSiumLocalPostgres
    Set-MediSiumLocalDemoEnvironment

    $demoPortText = if ([string]::IsNullOrWhiteSpace($env:PORT)) { "8081" } else { $env:PORT }
    $demoPort = 0
    if (-not [int]::TryParse($demoPortText, [ref]$demoPort) -or $demoPort -lt 1 -or $demoPort -gt 65535) {
        throw "PORT must be a valid TCP port between 1 and 65535."
    }

    if (Test-MediSiumLocalPortListener -Port $demoPort) {
        $existingPage = $null
        try {
            $existingPage = Invoke-WebRequest -Uri "http://127.0.0.1:$demoPort/login" -TimeoutSec 3 -UseBasicParsing
        } catch {
            # A listener that does not serve MediSium must not be mistaken for the demo.
        }
        if ($existingPage -and [int]$existingPage.StatusCode -eq 200 -and $existingPage.Content.Contains("MediSium")) {
            Write-Host "MediSium is already responding at http://127.0.0.1:$demoPort/login."
            Write-Host "No second server was started."
            exit 0
        }
        throw "Port $demoPort is already in use by a process that did not return the MediSium login page. Stop that process or set PORT to a free local port."
    }

    Invoke-MediSiumPackage

    $applicationJar = Join-Path $PSScriptRoot "target\backend-0.0.1-SNAPSHOT.jar"
    if (-not (Test-Path -LiteralPath $applicationJar)) {
        throw "The packaged application was not found at target\backend-0.0.1-SNAPSHOT.jar."
    }

    Write-Host "Starting MediSium against its isolated PostgreSQL 18 demo database."
    Write-Host "Local page: http://127.0.0.1:$demoPort/login"
    Write-Host "Sign-in verification codes appear in this terminal."
    & (Join-Path $env:JAVA_HOME "bin\java.exe") -jar $applicationJar
    exit $LASTEXITCODE
} catch {
    Write-Error $_.Exception.Message
    exit 1
}
