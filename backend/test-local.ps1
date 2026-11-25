. (Join-Path $PSScriptRoot "local-demo-common.ps1")

try {
    Import-MediSiumLocalEnvironment
    Enable-MediSiumJava21
    Initialize-MediSiumLocalPostgres
    Set-MediSiumLocalDemoEnvironment
    $env:SPRING_PROFILES_ACTIVE = "test"
    $env:SPRING_DATASOURCE_URL = $env:MEDISIUM_TEST_DB_URL
    $env:SPRING_DATASOURCE_USERNAME = $env:MEDISIUM_TEST_DB_USERNAME
    $env:MEDISIUM_DB_PASSWORD = $env:MEDISIUM_TEST_DB_PASSWORD
    $env:MEDISIUM_BOOTSTRAP_ENABLED = "false"
    $env:MEDISIUM_OTP_EMAIL_ENABLED = "false"
    $env:MEDISIUM_OTP_CONSOLE_ENABLED = "true"
    $expectedTestUrl = "jdbc:postgresql://127.0.0.1:$script:MediSiumDemoPort/medisium_test"
    if ($env:MEDISIUM_TEST_DB_URL -cne $expectedTestUrl -or $env:SPRING_DATASOURCE_URL -cne $expectedTestUrl) {
        throw "The integration test datasource must point exactly to the isolated local medisium_test database."
    }
    Add-MediSiumMockitoAgent

    Write-Host "Running tests against the isolated PostgreSQL database medisium_test."
    Push-Location $PSScriptRoot
    try {
        & .\mvnw.cmd -DforkCount=0 test
        exit $LASTEXITCODE
    } finally {
        Pop-Location
    }
} catch {
    Write-Error $_.Exception.Message
    exit 1
}
