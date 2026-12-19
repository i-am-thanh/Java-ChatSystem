# Build lai 3 file JAR tu ma nguon hien tai va chep vao release\ voi ten server.jar, user.jar, admin.jar.
# Chay tu thu muc goc repo:  powershell -ExecutionPolicy Bypass -File script\build-release.ps1 [-SkipTests]
# Khong dung toi release\config.properties, release\.tls va cac file .bat/.txt trong release\.
param([switch]$SkipTests)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$release = Join-Path $root 'release'
Push-Location $root
try {
    $mavenArgs = @('-q', 'clean', 'package')
    if ($SkipTests) { $mavenArgs += '-DskipTests' }
    & (Join-Path $root 'mvnw.cmd') @mavenArgs
    if ($LASTEXITCODE -ne 0) { throw 'Maven build failed. Xem loi o phia tren.' }
    New-Item -ItemType Directory -Path $release -Force | Out-Null
    foreach ($module in @('server', 'user', 'admin')) {
        $jar = Get-ChildItem -Path (Join-Path $root "$module\target") -Filter '*-standalone.jar' | Select-Object -First 1
        if (-not $jar) { throw "Khong tim thay file *-standalone.jar cua module $module." }
        Copy-Item -LiteralPath $jar.FullName -Destination (Join-Path $release "$module.jar") -Force
        Write-Output ("{0,-11} <- {1}" -f "$module.jar", $jar.Name)
    }
    Write-Output "Da cap nhat 3 JAR trong $release"
} finally {
    Pop-Location
}
