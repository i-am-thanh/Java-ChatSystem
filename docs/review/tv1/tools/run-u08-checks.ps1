param([string]$OutputDirectory = (Join-Path $env:TEMP 'ChatMe-U08-checks'),
      [ValidateSet('1', '1.5')][string]$UiScale = '1')
$ErrorActionPreference='Stop'
$projectRoot=(Resolve-Path (Join-Path $PSScriptRoot '..\..\..\..')).Path
$previousJavaHome=$env:JAVA_HOME
Push-Location $projectRoot
try {
    $env:JAVA_HOME=Split-Path (Split-Path (Get-Command javac -ErrorAction Stop).Source)
    $repo=Join-Path $env:USERPROFILE '.m2\repository'
    $OutputDirectory=[IO.Path]::GetFullPath($OutputDirectory)
    New-Item -ItemType Directory -Path $OutputDirectory -Force | Out-Null
    & .\mvnw.cmd -o -B -pl user -am test -q
    if($LASTEXITCODE -ne 0){throw 'Build failed.'}
    $entries=@((Join-Path $projectRoot 'common\target\classes'),(Join-Path $projectRoot 'user\target\classes'),(Join-Path $repo 'com\formdev\flatlaf\3.5.2\flatlaf-3.5.2.jar'))
    $classpath=$entries -join ';'
    & javac -encoding UTF-8 -cp $classpath -d $OutputDirectory (Join-Path $PSScriptRoot 'U08Verification.java')
    if($LASTEXITCODE -ne 0){throw 'Driver compilation failed.'}
    & java "-Dsun.java2d.uiScale=$UiScale" -cp "$classpath;$OutputDirectory" U08Verification $OutputDirectory |
        Tee-Object -FilePath (Join-Path $OutputDirectory 'verification.txt')
    if($LASTEXITCODE -ne 0){throw 'U08 UI verification failed.'}
} finally {Pop-Location;$env:JAVA_HOME=$previousJavaHome}
