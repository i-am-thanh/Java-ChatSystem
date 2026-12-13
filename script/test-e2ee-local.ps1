param([string]$RunName = ('run-' + [DateTime]::Now.ToString('yyyyMMdd-HHmmss')), [switch]$Gui)
$ErrorActionPreference = 'Stop'
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
if ($RunName -notmatch '^[a-zA-Z0-9-]+$') { throw 'Invalid run directory name' }
$runRoot = Join-Path $repoRoot ".local/e2ee-v2/$RunName"
if (Test-Path -LiteralPath $runRoot) { throw 'Use a fresh acceptance run directory' }
$java17 = Join-Path $repoRoot '.local/e2ee-mls-spike-20261208/jre17/jdk-17.0.21.1+2-jre/bin/java.exe'
if (!(Test-Path -LiteralPath $java17)) { throw 'Install/configure an actual Java 17 runtime for acceptance' }
$previousDbUrl=$env:E2EE_DB_URL
$previousDbPassword=$env:E2EE_DB_PASSWORD
Push-Location $repoRoot
try {
    New-Item -ItemType Directory -Path $runRoot | Out-Null
    & .\mvnw.cmd -o -B -pl server -am package -DskipTests '-Dmaven.compiler.release=17' *> (Join-Path $runRoot 'build.log')
    if ($LASTEXITCODE -ne 0) { throw "Build failed; see $runRoot/build.log" }
    $clientJar=Join-Path $runRoot 'epoch-client.jar'
    Copy-Item -LiteralPath 'user/target/user-1.0.0-standalone.jar' -Destination $clientJar
    & jar --update --file $clientJar --main-class vn.chat.server.phase2.EpochAcceptance -C server/target/test-classes vn/chat/server/phase2
    if ($Gui) { & jar --update --file $clientJar -C server/target/test-classes vn/chat/server/phase1/UserAppProbe.class }
    if ($LASTEXITCODE -ne 0) { throw 'Acceptance JAR packaging failed' }
    $serverJar=Join-Path $repoRoot 'server/target/server-1.0.0-standalone.jar'
    $env:E2EE_DB_URL='jdbc:postgresql://127.0.0.1:55433/chatme_e2ee_test'
    $env:E2EE_DB_PASSWORD=[IO.File]::ReadAllText((Join-Path $repoRoot '.local/tv2-postgres-password.txt')).Trim()
    # Does not create/migrate/reset a database. Requires the dedicated local DB prepared separately.
    $adminJar=Join-Path $repoRoot 'admin/target/admin-1.0.0-standalone.jar'
    & $java17 ('-Dchat.e2ee.guiAcceptance='+$Gui.IsPresent.ToString().ToLowerInvariant()) -cp ($serverJar+';'+$clientJar+';'+$adminJar) vn.chat.server.phase2.EpochAcceptance $serverJar $clientJar $runRoot 2>&1 | Tee-Object -FilePath (Join-Path $runRoot 'acceptance.log')
    if ($LASTEXITCODE -ne 0) { throw "Acceptance gate failed; see $runRoot/acceptance.log" }
} finally { $env:E2EE_DB_URL=$previousDbUrl; $env:E2EE_DB_PASSWORD=$previousDbPassword; Pop-Location }
