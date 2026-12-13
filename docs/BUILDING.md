# Building & Packaging DoFlow

This guide covers setting up your local development environment, running tests, and generating Android and Windows release installers from source.

---

## Prerequisites

- **JDK 21** (set `JAVA_HOME` to your JDK 21 installation)
- **Android SDK** (required for `:androidApp` builds)
- **Windows 10/11 SDK** (`makeappx.exe` & `signtool.exe` on Windows, required only for MSIX packaging)

---

## Run Tests & Verification

Verify SQLDelight schema migrations, shared multiplatform unit tests, desktop tests, and Android Lint:

```bash
./gradlew :shared:verifyCommonMainDoFlowDatabaseMigration :shared:desktopTest :shared:testDebugUnitTest :desktopApp:desktopTest :androidApp:lintRelease :wearApp:testDebugUnitTest :wearApp:lintRelease --no-daemon
```

> Pass `-PskipVersionBump` locally to prevent `version.properties` from incrementing `versionCode` during test/local builds.

---

## Versioning

App versions are controlled centrally in [`version.properties`](../version.properties):

```properties
versionCode=8
versionName=1.0.1
```

Both Android (`androidApp/build.gradle.kts`) and Windows (`desktopApp/build.gradle.kts` & `build-msix.ps1`) read from `version.properties` (or `DOFLOW_VERSION_NAME` / `DOFLOW_VERSION_CODE` environment variables in CI).

---

## One-Command Release Build (Windows + Android)

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\build-release.ps1
```

Add `-SkipVersionBump` to keep `versionCode` unchanged locally.

Outputs land under:
- **Android APK**: `androidApp/build/outputs/apk/release/androidApp-release.apk`
- **Android AAB**: `androidApp/build/outputs/bundle/release/androidApp-release.aab`
- **Windows MSIX**: `desktopApp/packaging/msix/out/DoFlow-<version>-x64.msix`
- **Windows EXE**: `desktopApp/build/compose/binaries/main/exe/`
- **Windows MSI**: `desktopApp/build/compose/binaries/main/msi/`

---

## Signed Android APK & AAB

1. Generate an upload keystore (never commit `.jks` or `keystore.properties` to Git):
   ```bash
   keytool -genkeypair -v -keystore release-upload.jks -alias doflow-upload -keyalg RSA -keysize 2048 -validity 10000
   ```
2. Copy `keystore.properties.example` to `keystore.properties` using forward slashes:
   ```properties
   storeFile=C:/path/to/release-upload.jks
   storePassword=your-store-password
   keyAlias=doflow-upload
   keyPassword=your-key-password
   ```
   *(Alternatively, provide `DOFLOW_KEYSTORE_PATH`, `DOFLOW_KEYSTORE_PASSWORD`, `DOFLOW_KEY_ALIAS`, and `DOFLOW_KEY_PASSWORD` via environment variables.)*
3. Build release binaries:
   ```powershell
   .\gradlew.bat :androidApp:assembleRelease :androidApp:bundleRelease
   ```

---

## Manual Windows MSIX Packaging

```powershell
.\desktopApp\packaging\msix\build-msix.ps1 -Version "1.0.1"
```

Ensure Partner Center package identity fields in [`desktopApp/packaging/msix/AppxManifest.xml`](../desktopApp/packaging/msix/AppxManifest.xml) match your Windows Store publisher details.
