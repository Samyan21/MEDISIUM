. (Join-Path $PSScriptRoot "local-demo-common.ps1")

try {
    Import-MediSiumLocalEnvironment
} catch {
    Write-Error $_.Exception.Message
    exit 1
}

$expectedDataPath = $script:MediSiumDemoDataDir

$pgCtl = "C:\Program Files\PostgreSQL\18\bin\pg_ctl.exe"
if (-not (Test-Path -LiteralPath (Join-Path $expectedDataPath "PG_VERSION"))) {
    Write-Host "The isolated MediSium demo database is not initialized."
    exit 0
}

& $pgCtl stop -D $expectedDataPath -m fast -w
exit $LASTEXITCODE
