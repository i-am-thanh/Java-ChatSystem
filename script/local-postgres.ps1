param([ValidateSet('Start','Stop','Initialize')][string]$Action = 'Start')
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$localRoot = Join-Path $root '.local'
$bin = Join-Path $localRoot 'pgsql\bin'
$data = Join-Path $localRoot 'postgres-data'
$passwordFile = Join-Path $localRoot 'postgres-password.txt'
$port = 55432
if (-not (Test-Path -LiteralPath (Join-Path $bin 'pg_ctl.exe'))) {
    throw 'PostgreSQL portable is missing. See docs/PHASE1_TV1.md for setup.'
}
if ($Action -eq 'Stop') {
    & (Join-Path $bin 'pg_ctl.exe') -D $data stop -m fast
    if ($LASTEXITCODE -ne 0) { throw 'Stopping local PostgreSQL failed.' }
    return
}
if (-not (Test-Path -LiteralPath (Join-Path $data 'PG_VERSION'))) {
    if (Test-Path -LiteralPath $data) { throw 'An incomplete data directory exists; inspect it before proceeding.' }
    if (-not (Test-Path -LiteralPath $passwordFile)) {
        $bytes = New-Object byte[] 32
        [Security.Cryptography.RandomNumberGenerator]::Fill($bytes)
        [IO.File]::WriteAllText($passwordFile,[Convert]::ToBase64String($bytes))
    }
    & (Join-Path $bin 'initdb.exe') -D $data -U postgres --pwfile=$passwordFile `
        --encoding=UTF8 --locale=C --auth-host=scram-sha-256 --auth-local=scram-sha-256
    if ($LASTEXITCODE -ne 0) { throw 'Initializing PostgreSQL failed.' }
}
& (Join-Path $bin 'pg_ctl.exe') -D $data status *> $null
if ($LASTEXITCODE -ne 0) {
    $control = Start-Process -FilePath (Join-Path $bin 'pg_ctl.exe') `
        -ArgumentList @('-D', ('"' + $data + '"'), '-l', ('"' + (Join-Path $localRoot 'postgres.log') + '"'),
            '-o', ('"-h 127.0.0.1 -p ' + $port + '"'), '-w', 'start') `
        -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $localRoot 'pg-start.txt') `
        -RedirectStandardError (Join-Path $localRoot 'pg-start-error.txt')
    if (-not $control.WaitForExit(30000) -or $control.ExitCode -ne 0) { throw 'Starting PostgreSQL failed.' }
}
$previousPassword = $env:PGPASSWORD
try {
    $env:PGPASSWORD = [IO.File]::ReadAllText($passwordFile).Trim()
    foreach ($database in @('chat_system_db','chatme_phase1_test')) {
        $exists = & (Join-Path $bin 'psql.exe') -h 127.0.0.1 -p $port -U postgres -d postgres -Atc "SELECT 1 FROM pg_database WHERE datname='$database'"
        if ($LASTEXITCODE -ne 0) { throw 'Database connection failed.' }
        if ($exists -ne '1') {
            & (Join-Path $bin 'createdb.exe') -h 127.0.0.1 -p $port -U postgres -E UTF8 $database
            if ($LASTEXITCODE -ne 0) { throw "Creating $database failed." }
            foreach ($file in @('01_accounts_social.sql','02_chat_groups.sql','03_activity_spam.sql','90_seed.sql')) {
                & (Join-Path $bin 'psql.exe') -h 127.0.0.1 -p $port -U postgres -d $database -v ON_ERROR_STOP=1 -f (Join-Path $PSScriptRoot $file)
                if ($LASTEXITCODE -ne 0) { throw "Initializing $database from $file failed." }
            }
        }
        & (Join-Path $bin 'psql.exe') -h 127.0.0.1 -p $port -U postgres -d $database -v ON_ERROR_STOP=1 -f (Join-Path $PSScriptRoot '05_account_identity.sql')
        if ($LASTEXITCODE -ne 0) { throw 'Applying account identity migration failed.' }
        & (Join-Path $bin 'psql.exe') -h 127.0.0.1 -p $port -U postgres -d $database -v ON_ERROR_STOP=1 -f (Join-Path $PSScriptRoot '06_friend_pending_pair.sql')
        if ($LASTEXITCODE -ne 0) { throw 'Applying pending friend pair migration failed.' }
    }
    $config = @"
server.host=127.0.0.1
server.port=8443
tls.keystore=.tls/server.p12
tls.truststore=.tls/client-truststore.p12
tls.storePassword=ChatMe-local-demo-2026
db.url=jdbc:postgresql://127.0.0.1:$port/chat_system_db
db.username=postgres
db.password=$($env:PGPASSWORD)
db.poolSize=10
db.showSql=false
"@
    $configPath = Join-Path $root 'config.properties'
    if (-not (Test-Path -LiteralPath $configPath)) {
        [IO.File]::WriteAllText($configPath,$config,[Text.UTF8Encoding]::new($false))
    }
    Write-Output "Local PostgreSQL ready on 127.0.0.1:$port. Application and test databases are separate."
} finally { $env:PGPASSWORD = $previousPassword }
