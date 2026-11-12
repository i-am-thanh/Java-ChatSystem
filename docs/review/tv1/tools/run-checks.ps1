param(
    [string]$MavenUserHome = (Join-Path $env:TEMP 'WebChat-V1-review-m2'),
    [switch]$SkipBuild
)

$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..\..\..')).Path
$evidenceDirectory = (Resolve-Path (Join-Path $PSScriptRoot '..\evidence')).Path
$driverOutput = Join-Path $env:TEMP 'WebChat-V1-review-driver'
$previousJavaHome = $env:JAVA_HOME
$previousMavenUserHome = $env:MAVEN_USER_HOME

Push-Location $projectRoot
try {
    $env:JAVA_HOME = Split-Path (Split-Path (Get-Command javac -ErrorAction Stop).Source)
    $env:MAVEN_USER_HOME = [IO.Path]::GetFullPath($MavenUserHome)
    $repository = Join-Path $env:MAVEN_USER_HOME 'repository'
    if (-not $SkipBuild) {
        & .\mvnw.cmd -B "-Dmaven.repo.local=$repository" clean package *> (Join-Path $evidenceDirectory 'build-full.log')
        if ($LASTEXITCODE -ne 0) { throw 'Maven build failed; inspect evidence/build-full.log.' }
        Select-String -LiteralPath (Join-Path $evidenceDirectory 'build-full.log') -Pattern 'Tests run:','BUILD SUCCESS','Total time:','Compiling .*source files' |
            ForEach-Object Line | Set-Content -LiteralPath (Join-Path $evidenceDirectory 'build-summary.txt') -Encoding utf8
    }
    $classpathEntries = @(
        (Join-Path $projectRoot 'common\target\classes'),
        (Join-Path $projectRoot 'user\target\classes'),
        (Join-Path $projectRoot 'admin\target\classes'),
        (Join-Path $repository 'com\formdev\flatlaf\3.5.2\flatlaf-3.5.2.jar'),
        (Join-Path $repository 'com\google\code\gson\gson\2.11.0\gson-2.11.0.jar'),
        (Join-Path $repository 'org\jfree\jfreechart\1.5.5\jfreechart-1.5.5.jar')
    )
    foreach ($classpathEntry in $classpathEntries) {
        if (-not (Test-Path -LiteralPath $classpathEntry)) {
            throw "Missing classpath entry: $classpathEntry. Run without -SkipBuild to populate the build and dependency cache."
        }
    }
    $classpath = $classpathEntries -join ';'
    New-Item -ItemType Directory -Path $driverOutput -Force | Out-Null
    & javac -encoding UTF-8 -cp $classpath -d $driverOutput (Join-Path $PSScriptRoot 'ProjectVerification.java')
    if ($LASTEXITCODE -ne 0) { throw 'Inspection driver compilation failed.' }
    $classpath += ";$driverOutput"
    foreach ($mode in @('audit','user','admin')) {
        $logName = if ($mode -eq 'audit') { 'behavior-checks.txt' } else { "$mode-ui-checks.txt" }
        & java -cp $classpath ProjectVerification $mode $evidenceDirectory *> (Join-Path $evidenceDirectory $logName)
        if ($LASTEXITCODE -ne 0) { throw "Inspection driver failed: $mode" }
        Get-Content -LiteralPath (Join-Path $evidenceDirectory $logName) -Encoding utf8
    }
    # The audit logs failed behavior expectations without changing product code.
    # Each mode runs in its own JVM; mock mutations are discarded on exit.
} finally {
    Pop-Location
    $env:JAVA_HOME = $previousJavaHome
    $env:MAVEN_USER_HOME = $previousMavenUserHome
}
