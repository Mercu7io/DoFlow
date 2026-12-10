# Privacy Policy for DoFlow

**Package ID:** `com.redpandaium.doflow`  
**Developer:** RedPandaium  
**Last updated:** December 10, 2026

DoFlow is a local-first task manager for Android and Windows designed to work offline and optionally synchronize with your own self-hosted [OpenTodo](https://github.com/OpenTodoApp/OpenTodo) server. DoFlow does **not** collect, sell, rent, or share your personal data.

## 1. Data Collection & Analytics
- **No analytics or ads:** DoFlow contains no advertising SDKs, telemetry, or third-party tracking.
- **No developer servers:** RedPandaium does not operate any backend server for DoFlow and never receives your tasks, notes, or credentials.

## 2. Local Storage & Credentials
- **On-device SQLite:** Lists, tasks, steps, notes, labels, comments, and Pomodoro sessions are stored locally on your device.
- **Secure credentials:** Server URLs, access tokens, and unlocked End-to-End Encryption (E2EE) keys are stored locally using Android Keystore / EncryptedSharedPreferences on Android and Windows Credential Manager / DPAPI on Windows.

## 3. Self-Hosted Synchronization & E2EE
- When you connect to an OpenTodo server, DoFlow communicates **only** with the server URL you configure.
- When E2EE is enabled and unlocked, content fields are encrypted on your device with AES-256-GCM before syncing.

## 4. Android Permissions
- `INTERNET` & `ACCESS_NETWORK_STATE`: Used only to sync with your configured OpenTodo server.
- `POST_NOTIFICATIONS`: Optional permission used only for local task reminder notifications.

## 5. Data Deletion
You can delete all locally stored data at any time via **Settings → Advanced → Clear local cache**, by uninstalling the app, or by removing your account/data on your self-hosted OpenTodo server.

## 6. Contact
For privacy questions, please open an issue at [github.com/Mercu7io/DoFlow/issues](https://github.com/Mercu7io/DoFlow/issues).
