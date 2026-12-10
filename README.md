<p align="center">
  <img src="icon.jpeg" alt="DoFlow Logo" width="96" />
</p>

<h1 align="center">DoFlow</h1>

<p align="center">
  A fast, clutter-free Kotlin Multiplatform task manager for <strong>Android</strong> and <strong>Windows</strong>, powered by <a href="https://github.com/OpenTodoApp/OpenTodo">OpenTodo</a>.
</p>

<p align="center">
  <img alt="Kotlin Multiplatform" src="https://img.shields.io/badge/Kotlin-Multiplatform-7F52FF?logo=kotlin&logoColor=white" />
  <img alt="Compose Multiplatform" src="https://img.shields.io/badge/Compose-Multiplatform-4285F4?logo=jetpackcompose&logoColor=white" />
  <img alt="Platforms" src="https://img.shields.io/badge/Platforms-Android%20%7C%20Windows-0078D4" />
</p>

---

DoFlow combines a clean, Microsoft To Do–inspired workspace with an offline-first SQLDelight database and full background synchronization against your self-hosted OpenTodo server.

## Features

- **Offline-First & Zero-Latency UI** — Local changes (check/uncheck, reorder, quick add, steps) are written optimistically to SQLite via SQLDelight and synced in the background with configurable conflict resolution (`Last-Write-Wins`, `Server Wins`, `Client Wins`).
- **Real-Time Sync + Delta Log** — Subscribes to OpenTodo Server-Sent Events (`/api/v1/sync/events`) for instant cross-device updates alongside `/api/v1/sync` CRDT operation logs.
- **OpenTodo End-to-End Encryption (E2EE)** — Supports unlocking your account key with either your encryption passphrase (`PBKDF2-SHA-256` + `AES-KW`) or 56-character recovery key (`HKDF-SHA-256`), transparently decrypting and sealing `enc:v1:` / `enc:v2:` content fields while storing keys in Android Keystore or Windows Credential Manager / DPAPI.
- **Smart Lists, Sections & Saved Views** — Built-in *My Day*, *Important*, *Planned*, *Assigned to me*, and *Tasks* views, custom lists with OpenTodo icons/colors and sub-project hierarchy, collapsible project sections, and Saved Views with local query filtering (`due:today`, `priority:1`, `@label`, etc.).
- **Rich Task Details** — Subtasks (*Steps*) with drag-and-drop reordering and promote-to-task, Markdown notes with live preview, comments, link/file attachments, recurrence rules, calendar event linking, and an embedded Pomodoro focus timer.
- **Widgets & Desktop Productivity**
  - **Android**: Material 3 Light/Dark Glance home screen widget with per-list configuration, interactive checkboxes, quick-add launcher, and WorkManager reminder notifications.
  - **Windows**: System tray integration, single-instance focus lock, detachable always-on-top Floating Mini-Widget (`Ctrl+Shift+Space`), and tray notifications.
- **10 Languages & RTL** — English, Spanish, Chinese (Simplified), French, German, Portuguese, Japanese, Arabic (full RTL), Hindi, and Italian with live runtime switching.

## Tech Stack

- **UI**: Compose Multiplatform & Material 3
- **Networking**: Ktor Client (OkHttp engine, ContentNegotiation, SSE streaming)
- **Persistence**: SQLDelight (Android SQLite & JVM SQLite + Coroutines Extensions)
- **DI & Background Work**: Koin, AndroidX WorkManager, Jetpack Glance
- **Native Windows**: JNA (`User32` global hotkeys, Windows Credential Manager / DPAPI), MSIX packaging

## Getting Started

### Prerequisites

- **JDK 21** (set `JAVA_HOME` in your shell)
- **Android SDK** (for `:androidApp` builds)
- **Windows 10/11 SDK** (`makeappx.exe`, for MSIX packaging)

### Run Tests

```bash
./gradlew :shared:verifyCommonMainDoFlowDatabaseMigration :shared:desktopTest :shared:testDebugUnitTest
```

### Build & Run Desktop (Windows)

```powershell
$env:JAVA_HOME = "C:\path\to\jdk-21"
.\gradlew.bat :desktopApp:run
```

To build the distributable and MSIX package:

```powershell
.\desktopApp\packaging\msix\build-msix.ps1 -Version "1.0.0"
```

Outputs are generated under `desktopApp/packaging/msix/out/`.

### Build Android (Debug & Signed Release)

1. Generate an upload keystore (keep it out of version control):
   ```bash
   keytool -genkeypair -v -keystore release-upload.jks -alias doflow-upload -keyalg RSA -keysize 2048 -validity 10000
   ```
2. Copy `keystore.properties.example` to `keystore.properties` (already gitignored) and fill in your values using forward slashes for Windows paths:
   ```properties
   storeFile=C:/path/to/release-upload.jks
   storePassword=your-store-password
   keyAlias=doflow-upload
   keyPassword=your-key-password
   ```
   *(Alternatively, set `DOFLOW_KEYSTORE_PATH`, `DOFLOW_KEYSTORE_PASSWORD`, `DOFLOW_KEY_ALIAS`, and `DOFLOW_KEY_PASSWORD` as environment variables.)*
3. Build:
   ```powershell
   .\gradlew.bat :androidApp:assembleRelease :androidApp:bundleRelease
   ```

## Android Beta Testing (Google Play)

To join the Android closed beta test:

1. Join the Google Group with your Google Play account: [groups.google.com/g/redpandiaum-testers](https://groups.google.com/g/redpandiaum-testers)
2. Opt in and download DoFlow on Google Play: [play.google.com/store/apps/details?id=com.redpandaium.doflow](https://play.google.com/store/apps/details?id=com.redpandaium.doflow)

Full bilingual instructions (EN/FR) are available in [`docs/testers.html`](docs/testers.html).

## Support

If you find DoFlow useful, you can support development at [redpandaium.com/donate.html](https://www.redpandaium.com/donate.html).
