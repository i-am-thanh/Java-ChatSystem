param([string]$OutputDirectory = (Join-Path $PSScriptRoot '..\.tls'))
$ErrorActionPreference = 'Stop'
if (-not $env:CHAT_TLS_STORE_PASSWORD -or $env:CHAT_TLS_STORE_PASSWORD.Length -lt 6) {
    throw 'Set CHAT_TLS_STORE_PASSWORD (at least 6 characters) before running this script.'
}
$keytool = (Get-Command keytool -ErrorAction Stop).Source
$OutputDirectory = [IO.Path]::GetFullPath($OutputDirectory)
New-Item -ItemType Directory -Path $OutputDirectory -Force | Out-Null
$keyStore = Join-Path $OutputDirectory 'server.p12'
$certificate = Join-Path $OutputDirectory 'server.cer'
$trustStore = Join-Path $OutputDirectory 'client-truststore.p12'
foreach ($file in @($keyStore, $certificate, $trustStore)) {
    if (Test-Path -LiteralPath $file) { throw "TLS output already exists: $file. Choose a new output directory." }
}
& $keytool -genkeypair -alias chatme-server -keyalg RSA -keysize 3072 -sigalg SHA256withRSA `
    -storetype PKCS12 -keystore $keyStore -storepass:env CHAT_TLS_STORE_PASSWORD `
    -keypass:env CHAT_TLS_STORE_PASSWORD -dname 'CN=localhost, OU=Development, O=ChatMe, C=VN' `
    -ext 'SAN=dns:localhost,ip:127.0.0.1,ip:::1' -ext 'EKU=serverAuth' -validity 365 -noprompt
if ($LASTEXITCODE -ne 0) { throw 'Generating server keystore failed.' }
& $keytool -exportcert -alias chatme-server -keystore $keyStore -storetype PKCS12 `
    -storepass:env CHAT_TLS_STORE_PASSWORD -file $certificate
if ($LASTEXITCODE -ne 0) { throw 'Exporting certificate failed.' }
& $keytool -importcert -alias chatme-server -storetype PKCS12 -keystore $trustStore `
    -storepass:env CHAT_TLS_STORE_PASSWORD -file $certificate -noprompt
if ($LASTEXITCODE -ne 0) { throw 'Creating client truststore failed.' }
Write-Output "TLS material created in $OutputDirectory (localhost development only)."
