# DoFlow Windows MSIX Packaging

All Windows `.ico` and MSIX Store visual assets (`Assets/Square44x44Logo.png`, `Square150x150Logo.png`, `Square310x310Logo.png`, `Wide310x150Logo.png`, `StoreLogo.png`, `SplashScreen.png`) are generated from the root `logo.jpeg` (or `icon.jpeg`) via `scripts/generate_assets.py`.

## Build MSIX Package
```powershell
.\desktopApp\packaging\msix\build-msix.ps1 -Version "1.0.0"
```

## Build Standard MSI / EXE Installer
```powershell
.\gradlew.bat :desktopApp:packageMsi :desktopApp:packageExe
```
