<p align="center">
  <img src="logo.jpeg" alt="DoFlow Logo" width="104" />
</p>

<h1 align="center">DoFlow</h1>

<p align="center">
  A clean, ultra-fast Kotlin Multiplatform task manager for <strong>Android</strong> and <strong>Windows</strong>, powered by self-hosted <a href="https://github.com/OpenTodoApp/OpenTodo">OpenTodo</a>.
</p>

<p align="center">
  <a href="https://play.google.com/store/apps/details?id=com.redpandaium.doflow">
    <img alt="Get it on Google Play" src="https://img.shields.io/badge/Google%20Play-Download%20Android-34A853?style=for-the-badge&logo=google-play&logoColor=white" />
  </a>
  <a href="docs/testers.html">
    <img alt="Join Android Beta" src="https://img.shields.io/badge/Android%20Beta-Join%20Testers-2564CF?style=for-the-badge&logo=android&logoColor=white" />
  </a>
  <a href="#windows-store">
    <img alt="Microsoft Store" src="https://img.shields.io/badge/Microsoft%20Store-Windows%2011%20(Coming%20Soon)-0078D4?style=for-the-badge&logo=windows&logoColor=white" />
  </a>
</p>

<p align="center">
  <img alt="Kotlin Multiplatform" src="https://img.shields.io/badge/Kotlin-Multiplatform-7F52FF?logo=kotlin&logoColor=white" />
  <img alt="Compose Multiplatform" src="https://img.shields.io/badge/Compose-Multiplatform-4285F4?logo=jetpackcompose&logoColor=white" />
  <img alt="SQLDelight" src="https://img.shields.io/badge/SQLDelight-Offline%20First-009688" />
  <img alt="E2EE" src="https://img.shields.io/badge/OpenTodo-AES--256--GCM%20E2EE-107C10" />
</p>

---

**DoFlow** delivers a Microsoft To Do–inspired workspace with zero-latency local SQLite persistence, real-time delta sync, end-to-end encryption, and native home screen / desktop productivity tools.

## Downloads

| Platform | Store / Distribution | Notes |
| --- | --- | --- |
| **Android** | [Google Play Store](https://play.google.com/store/apps/details?id=com.redpandaium.doflow) | Closed beta open — see [Beta Tester Guide](docs/testers.html) |
| **Windows** <a id="windows-store"></a> | Microsoft Store *(link coming soon — Store ID `9PCXM5GM0BTH`)* | Also available via [GitHub Releases](https://github.com/Mercu7io/DoFlow/releases) (`.msix`, `.exe`, `.msi`) |

---

## Key Features

- **Offline-First & Instant Optimistic UI** — All checks, list/sublist reorders, steps, and edits apply locally in 0 ms via SQLDelight and sync in the background without blocking interactions.
- **Real-Time SSE + Delta Log Sync** — Subscribes to `/api/v1/sync/events` for live cross-device updates alongside OpenTodo CRDT operation logs and configurable conflict policies (`Last-Write-Wins`, `Server Wins`, `Client Wins`).
- **End-to-End Encryption (E2EE)** — Supports unlocking your OpenTodo encryption key via passphrase (`PBKDF2-SHA-256` + `AES-KW`) or 56-character recovery key (`HKDF-SHA-256`), storing credentials securely in **Android Keystore** / **Windows Credential Manager & DPAPI**.
- **Lists, Sublists, Kanban Board & Smart Views** — Built-in *My Day*, *Important*, *Planned*, *Assigned to me*, and *Tasks* smart views, nested custom sublists, toggleable **List / Kanban Board** views with collapsible sections, and Saved Views (`due:today`, `priority:1`, `@label`).
- **Smart Quick-Add Syntax & Bulk Actions** — Parse `today`, `tomorrow`, `YYYY-MM-DD`, `!1`–`!4` / `!urgent` / `!high`, `*`, and `#label` right from the quick-add bar; long-press tasks for bulk complete, move, priority, or delete.
- **Rich Task Workspace** — Reorderable & promotable Steps (subtasks), Markdown notes with live preview, Custom Fields (`fields.<id>`), project member Assignees, comments, link & file attachments, recurrence rules with next-date feedback, calendar event linking, and an embedded Pomodoro focus timer + session history.
- **Translucent Android Widget & Windows Mini-Overlay**
  - **Android Widget**: MS To Do–inspired translucent widget (Light & Dark modes) with an inline list switcher sheet, customizable **Opacity / Font size / Completed / Details / Overdue** settings, direct task opening, star toggle, interactive checkboxes, and WorkManager snoozable reminders (`Snooze 15m` / `Snooze 1h`).
  - **Windows Desktop**: System tray icon, single-instance focus lock, detachable always-on-top Floating Mini-Widget (`Ctrl+Shift+Space`), and desktop shortcuts (`Ctrl+N`, `Ctrl+F`, `Ctrl+,`, `Esc`).
- **10 Languages & Full RTL** — English, Spanish, Chinese (Simplified), French, German, Portuguese, Japanese, Arabic (RTL), Hindi, and Italian with instant runtime switching.

---

## Tech Stack

- **UI**: Compose Multiplatform & Material 3
- **Networking**: Ktor Client (OkHttp, ContentNegotiation, SSE streaming)
- **Persistence**: SQLDelight (Android SQLite & JVM SQLite + Coroutines Extensions)
- **DI & Platform**: Koin, AndroidX WorkManager, Jetpack Glance, JNA (`User32` hotkeys & `advapi32`/`crypt32` credential protection)

---

## Development & Packaging

### Prerequisites

- **JDK 21** (set `JAVA_HOME`)
- **Android SDK** (for `:androidApp` builds)
- **Windows 10/11 SDK** (`makeappx.exe` for MSIX packaging)

### Run Tests & Migration Verification

```bash
./gradlew :shared:verifyCommonMainDoFlowDatabaseMigration :shared:desktopTest :shared:testDebugUnitTest
```

### Build Android & Windows Releases Together

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\build-release.ps1
```

### Manual Windows MSIX Packaging (Microsoft Store Ready)

```powershell
.\desktopApp\packaging\msix\build-msix.ps1 -Version "1.0.0"
```

Generated installers land under `desktopApp/packaging/msix/out/` and `desktopApp/build/compose/binaries/main/`.

### Manual Signed Android APK & AAB

1. Generate an upload keystore (keep it out of version control):
   ```bash
   keytool -genkeypair -v -keystore release-upload.jks -alias doflow-upload -keyalg RSA -keysize 2048 -validity 10000
   ```
2. Copy `keystore.properties.example` to `keystore.properties` (gitignored) using forward slashes for paths:
   ```properties
   storeFile=C:/path/to/release-upload.jks
   storePassword=your-store-password
   keyAlias=doflow-upload
   keyPassword=your-key-password
   ```
   *(Or provide `DOFLOW_KEYSTORE_PATH`, `DOFLOW_KEYSTORE_PASSWORD`, `DOFLOW_KEY_ALIAS`, and `DOFLOW_KEY_PASSWORD` via environment variables.)*
3. Build:
   ```powershell
   .\gradlew.bat :androidApp:assembleRelease :androidApp:bundleRelease
   ```

---

## Privacy & Beta Testing

- **Privacy Policy**: [docs/privacy-policy.html](docs/privacy-policy.html) · [PRIVACY_POLICY.md](PRIVACY_POLICY.md)
- **Android Closed Beta**: [docs/testers.html](docs/testers.html)

## Support

If you find DoFlow useful, you can support development at [redpandaium.com/donate.html](https://www.redpandaium.com/donate.html).
