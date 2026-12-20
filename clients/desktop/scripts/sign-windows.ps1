# Signs DeskBridge Windows installers with a local code-signing certificate.
# For production, import your EV/OV cert and set $env:DESKBRIDGE_SIGN_THUMBPRINT.
$ErrorActionPreference = "Stop"

$signTool = Get-ChildItem "C:\Program Files (x86)\Windows Kits\10\bin" -Recurse -Filter signtool.exe |
    Where-Object { $_.FullName -match '\\x64\\signtool\.exe$' } |
    Select-Object -First 1 -ExpandProperty FullName

if (-not $signTool) {
    throw "signtool.exe not found. Install Windows SDK."
}

$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$bundle = Join-Path $PSScriptRoot "..\src-tauri\target\release\bundle"
$targets = @(
    (Join-Path $bundle "nsis\DeskBridge_0.2.0_x64-setup.exe"),
    (Join-Path $bundle "nsis\DeskBridge_0.1.0_x64-setup.exe"),
    (Join-Path $bundle "msi\DeskBridge_0.2.0_x64_en-US.msi"),
    (Join-Path $bundle "msi\DeskBridge_0.1.0_x64_en-US.msi")
) | Where-Object { Test-Path $_ }

if (-not $targets) {
    throw "No installers found under $bundle. Run npm run tauri build first."
}

$thumb = $env:DESKBRIDGE_SIGN_THUMBPRINT
if (-not $thumb) {
    $existing = Get-ChildItem Cert:\CurrentUser\My |
        Where-Object { $_.Subject -eq "CN=DeskBridge Dev Code Signing" -and $_.HasPrivateKey } |
        Select-Object -First 1
    if (-not $existing) {
        Write-Host "Creating local self-signed code-signing certificate (dev/test only)..."
        $existing = New-SelfSignedCertificate `
            -Type CodeSigningCert `
            -Subject "CN=DeskBridge Dev Code Signing" `
            -CertStoreLocation "Cert:\CurrentUser\My" `
            -KeyExportPolicy Exportable `
            -KeySpec Signature `
            -NotAfter (Get-Date).AddYears(2)
    }
    $thumb = $existing.Thumbprint
}

foreach ($file in $targets) {
    Write-Host "Signing $file"
    & $signTool sign /fd SHA256 /td SHA256 /tr http://timestamp.digicert.com /sha1 $thumb "$file"
    if ($LASTEXITCODE -ne 0) {
        # Retry without timestamp server if offline
        & $signTool sign /fd SHA256 /sha1 $thumb "$file"
        if ($LASTEXITCODE -ne 0) { throw "signtool failed for $file" }
    }
    & $signTool verify /pa "$file"
}

Write-Host "Signed $($targets.Count) installer(s) with thumbprint $thumb"
Write-Host "Note: self-signed certs are not trusted by Windows SmartScreen until you install a public CA cert."
