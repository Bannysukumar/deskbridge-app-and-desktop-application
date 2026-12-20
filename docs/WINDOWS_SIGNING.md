# Windows installer signing

Installers are produced by `npm run tauri build` under:

- `clients/desktop/src-tauri/target/release/bundle/nsis/`
- `clients/desktop/src-tauri/target/release/bundle/msi/`

## Dev / local signing (done)

```powershell
powershell -ExecutionPolicy Bypass -File clients/desktop/scripts/sign-windows.ps1
```

This creates (or reuses) a **self-signed** code-signing cert `CN=DeskBridge Dev Code Signing` and signs MSI + NSIS with `signtool`.

Windows will show an untrusted-publisher warning until you use a public CA certificate.

## Production signing

1. Obtain an OV/EV code-signing certificate.
2. Import it into the Windows cert store.
3. Set the thumbprint and re-run:

```powershell
$env:DESKBRIDGE_SIGN_THUMBPRINT = "<your-thumbprint>"
powershell -ExecutionPolicy Bypass -File clients/desktop/scripts/sign-windows.ps1
```
