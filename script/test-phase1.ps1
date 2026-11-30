param([string]$Test = '', [switch]$Offline, [switch]$All)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$previousJavaHome = $env:JAVA_HOME
$previousUrl = $env:CHAT_TEST_DB_URL
$previousUser = $env:CHAT_TEST_DB_USER
$previousPassword = $env:CHAT_TEST_DB_PASSWORD
Push-Location $root
try {
    & (Join-Path $PSScriptRoot 'local-postgres.ps1') -Action Start
    $env:JAVA_HOME = Split-Path (Split-Path (Get-Command javac -ErrorAction Stop).Source)
    $env:CHAT_TEST_DB_URL = 'jdbc:postgresql://127.0.0.1:55432/chatme_phase1_test'
    $env:CHAT_TEST_DB_USER = 'postgres'
    $env:CHAT_TEST_DB_PASSWORD = [IO.File]::ReadAllText((Join-Path $root '.local\postgres-password.txt')).Trim()
    $mavenArgs = @('-B')
    if(-not $All){$mavenArgs += @('-pl','server','-am')}
    $mavenArgs += @('test')
    if ($Test) { $mavenArgs += "-Dtest=$Test"; $mavenArgs += '-Dsurefire.failIfNoSpecifiedTests=false' }
    if ($Offline) { $mavenArgs += '-o' }
    & .\mvnw.cmd @mavenArgs
    if ($LASTEXITCODE -ne 0) { throw 'Phase 1 verification failed.' }
} finally {
    Pop-Location
    $env:JAVA_HOME = $previousJavaHome
    $env:CHAT_TEST_DB_URL = $previousUrl
    $env:CHAT_TEST_DB_USER = $previousUser
    $env:CHAT_TEST_DB_PASSWORD = $previousPassword
}
