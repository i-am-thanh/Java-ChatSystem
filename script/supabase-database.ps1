param(
    [Parameter(Mandatory)][ValidateSet('Export','Import','Verify')][string]$Action,
    [string]$Config='',
    [string]$Bundle='',
    [switch]$SkipCompile,
    [switch]$Offline
)
$ErrorActionPreference='Stop'
$repoRoot=(Resolve-Path (Join-Path $PSScriptRoot '..')).Path
if(-not $Bundle){
    if($Action -ne 'Export'){throw 'Import/Verify requires -Bundle from a previous Export.'}
    $Bundle=Join-Path $repoRoot ('.local/supabase-transfer/'+(Get-Date -Format 'yyyyMMdd-HHmmss'))
}
if(-not $Config){$Config=if($Action -eq 'Export'){'config.properties'}else{'.local/supabase.properties'}}
$previousJavaHome=$env:JAVA_HOME
Push-Location $repoRoot
try{
    $env:JAVA_HOME=Split-Path (Split-Path (Get-Command javac -ErrorAction Stop).Source)
    if(-not $SkipCompile){
        $build=@('-B','-pl','server','-am','package','-DskipTests');if($Offline){$build+='-o'}
        & .\mvnw.cmd @build
        if($LASTEXITCODE -ne 0){throw 'Building transfer tool failed.'}
    }
    $jar=Join-Path $repoRoot 'server/target/server-1.0.0-standalone.jar'
    & (Join-Path $env:JAVA_HOME 'bin/java.exe') -cp $jar vn.chat.server.tools.SupabaseTransfer $Action.ToLowerInvariant() --root $repoRoot --config $Config --bundle $Bundle
    if($LASTEXITCODE -ne 0){throw 'Database transfer failed; credentials and detailed logs stay in .local/.'}
}finally{Pop-Location;$env:JAVA_HOME=$previousJavaHome}
