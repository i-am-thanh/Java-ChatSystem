param(
    [ValidateSet('Server', 'Client', 'User')][string]$Mode = 'Server',
    [string]$MavenRepository = (Join-Path $env:USERPROFILE '.m2\repository'),
    [switch]$SkipCompile,
    [switch]$Offline
)
$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$previousJavaHome = $env:JAVA_HOME
Push-Location $projectRoot
try {
    $env:JAVA_HOME = Split-Path (Split-Path (Get-Command javac -ErrorAction Stop).Source)
    if ($Mode -eq 'Server') { $module = 'server'; $mainClass = 'vn.chat.server.app.ServerApp' }
    elseif($Mode -eq 'Client') { $module = 'user'; $mainClass = 'vn.chat.user.app.LoginClient' }
    else { $module='user'; $mainClass='vn.chat.user.app.UserApp' }
    if (-not $SkipCompile) {
        $mavenArgs = @('-B', "-Dmaven.repo.local=$MavenRepository", '-pl', $module, '-am', 'package', '-DskipTests')
        if ($Offline) { $mavenArgs += '-o' }
        & .\mvnw.cmd @mavenArgs
        if ($LASTEXITCODE -ne 0) { throw 'Packaging failed.' }
    }
    [xml]$pom = Get-Content -LiteralPath (Join-Path $projectRoot 'pom.xml') -Raw
    $version=$pom.project.version
    $artifact=Join-Path $projectRoot "$module\target\$module-$version-standalone.jar"
    if(-not(Test-Path -LiteralPath $artifact)){throw 'Standalone JAR missing; run without -SkipCompile.'}
    & (Join-Path $env:JAVA_HOME 'bin\java.exe') -cp $artifact $mainClass
    if ($LASTEXITCODE -ne 0) { throw "$Mode exited with code $LASTEXITCODE" }
} finally { Pop-Location; $env:JAVA_HOME = $previousJavaHome }
