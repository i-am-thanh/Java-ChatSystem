param(
    [string]$Repository = (Join-Path $env:USERPROFILE '.m2\repository'),
    [string]$OutputDirectory = (Join-Path $env:TEMP 'ChatMe-U04-checks'),
    [switch]$SkipBuild,
    [ValidateSet('1', '1.5')][string]$UiScale = '1',
    [switch]$EmbeddingOnly
)

$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..\..\..')).Path
$previousJavaHome = $env:JAVA_HOME
Push-Location $projectRoot
try {
    $env:JAVA_HOME = Split-Path (Split-Path (Get-Command javac -ErrorAction Stop).Source)
    $Repository = [IO.Path]::GetFullPath($Repository)
    $OutputDirectory = [IO.Path]::GetFullPath($OutputDirectory)
    New-Item -ItemType Directory -Path $OutputDirectory -Force | Out-Null
    if (-not $SkipBuild) {
        & .\mvnw.cmd -B "-Dmaven.repo.local=$Repository" package
        if ($LASTEXITCODE -ne 0) { throw 'Build failed.' }
    }
    $entries = @(
        (Join-Path $projectRoot 'common\target\classes'),
        (Join-Path $projectRoot 'user\target\classes'),
        (Join-Path $Repository 'com\formdev\flatlaf\3.5.2\flatlaf-3.5.2.jar')
    )
    foreach ($entry in $entries) {
        if (-not (Test-Path -LiteralPath $entry)) { throw "Missing classpath entry: $entry" }
    }
    $classpath = $entries -join ';'
    & javac -encoding UTF-8 -cp $classpath -d $OutputDirectory (Join-Path $PSScriptRoot 'U04Verification.java')
    if ($LASTEXITCODE -ne 0) { throw 'UI verification driver compilation failed.' }
    $driverArguments = @($OutputDirectory)
    if ($EmbeddingOnly) { $driverArguments += '--embedding-only' }
    & java "-Dsun.java2d.uiScale=$UiScale" -cp "$classpath;$OutputDirectory" U04Verification @driverArguments |
        Tee-Object -FilePath (Join-Path $OutputDirectory 'verification.txt')
    if ($LASTEXITCODE -ne 0) { throw "UI verification failed; inspect $OutputDirectory." }
} finally {
    Pop-Location
    $env:JAVA_HOME = $previousJavaHome
}
