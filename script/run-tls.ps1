param(
    [ValidateSet('Server', 'Client')][string]$Mode = 'Server',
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
    else { $module = 'user'; $mainClass = 'vn.chat.user.app.LoginClient' }
    if (-not $SkipCompile) {
        $mavenArgs = @('-B', "-Dmaven.repo.local=$MavenRepository", '-pl', $module, '-am', 'compile')
        if ($Offline) { $mavenArgs += '-o' }
        & .\mvnw.cmd @mavenArgs
        if ($LASTEXITCODE -ne 0) { throw 'Compilation failed.' }
    }
    [xml]$pom = Get-Content -LiteralPath (Join-Path $projectRoot 'pom.xml') -Raw
    $gsonVersion = $pom.project.properties.'gson.version'
    $gson = Join-Path $MavenRepository "com\google\code\gson\gson\$gsonVersion\gson-$gsonVersion.jar"
    if (-not (Test-Path -LiteralPath $gson)) { throw "Missing Gson dependency: $gson" }
    $classpath = @((Join-Path $projectRoot 'common\target\classes'),
        (Join-Path $projectRoot "$module\target\classes"), $gson) -join [IO.Path]::PathSeparator
    & (Join-Path $env:JAVA_HOME 'bin\java.exe') -cp $classpath $mainClass
    if ($LASTEXITCODE -ne 0) { throw "$Mode exited with code $LASTEXITCODE" }
} finally { Pop-Location; $env:JAVA_HOME = $previousJavaHome }
