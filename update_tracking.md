# DoFlow Update Tracking

- Initialized update tracking log for the DoFlow KMP application.

- Generated Gradle KMP project skeleton (root, shared, androidApp, desktopApp), Gradle wrapper, and Android/Desktop/MSIX icon assets from icon.jpeg.

- Defined SQLDelight schemas (Projects, Tasks, Subtasks, Labels, PomodoroSessions, SyncQueue, SyncState, DebugLogs), v1->v2 migration 1.sqm, typed input validation schemas, and OpenTodo recurrence engine, and verified migration compilation.

- Implemented SQLDelight-backed repository layer (ProjectRepository, TaskRepository, SubtaskRepository, LabelRepository, PomodoroRepository, SyncQueueRepository, SettingsRepository, DebugLogRepository, CacheMaintenanceRepository).

- Implemented Ktor OpenTodo REST/Sync API DTOs, HttpClientFactory, and OpenTodoApiClient covering health, login/token minting, sync, tasks, projects, labels, reminders, time-entries, and calendar events.

- Implemented hardware-backed AndroidKeyStore and Windows Credential Manager / DPAPI secure credential stores, dual AuthRepository with automatic token refresh, and DeltaSyncEngine CRDT/REST background sync.

- Added complete 10-language Compose Multiplatform string resources (en, es, zh, fr, de, pt, ja, ar, hi, it) with runtime locale switching and full RTL layout support.

- Implemented all ViewModels, Koin DI modules, responsive MS To Do Compose UI (sidebar, task canvas, 340dp sliding detail panel, Pomodoro card, dual auth dialog, and Simple/Advanced Settings).

- Implemented Android Glance Home Screen Widget (WidgetConfigureActivity, DoFlowGlanceWidget, DoFlowWidgetReceiver), Windows Compact Overlay floating mini-window with edge docking and System Tray, and Windows MSIX packaging config.

- Added unit tests (InputValidatorsTest, RecurrenceEngineTest, OpenTodoApiClientTest, RepositoriesAndSyncTest, LocaleParityTest, PomodoroAndSecurityTest), fixed failed-mutation retry tracking in DeltaSyncEngine, and verified all 16 desktop tests, 9 Android unit tests, SQLDelight migration verification, Android debug APK, and Windows Desktop build pass.

- Verified full Windows MSIX packaging script build-msix.ps1 producing DoFlow-1.0.0-x64.msix cleanly from generated Store assets.

- Fixed Windows second-launch SQLite migration crash (`PRAGMA user_version` stamping and v0 auto-repair), subtask partial delta-sync merging/cascades/inline editing/reordering, `DeltaSyncEngine` `collectLatest` cancellation bug, `AuthViewModel` singleton/shutdown lifecycle, and added regression tests.

- Added authoritative snapshot reconciliation (`sync_repair_v3_done` + `wasZeroCursor` post-sync reconcile) to restore task titles and urgent/high priorities, mapped OpenTodo's Lucide project icon catalog + dot icons and sub-project hierarchy, added `"icon"` CRDT sync ops, enhanced Urgent/High task badges, and added regression tests.

- Batched `bootstrapSnapshot` and `applyIncomingSyncOps` SQLite writes inside a single `runInWriteTransaction` per sync batch, cutting 1,000+ entity snapshot ingestion from ~30s to milliseconds so startup repair completes immediately.

- Added Android release signing configuration (`keystore.properties` / environment variables + ProGuard rules + `keystore.properties.example`) and hardened `.gitignore` to exclude keys, databases, logs, and packaged binaries.

- Implemented full OpenTodo End-to-End Encryption (`enc:v1:` / `enc:v2:`, PBKDF2-SHA-256, Recovery Key HKDF-SHA-256, RFC 3394 AES-KW, `E2eeRepository`, unlock banner/dialog, and official vector tests).

- Added SQLDelight v3 migration (`2.sqm`) with `Sections`, `SavedViews`, `TaskComments`, and `TaskAttachments`, real-time SSE `/api/v1/sync/events` sync wake-ups, Markdown notes preview, drag-and-drop reordering, Windows single-instance lock + `Ctrl+Shift+Space` global hotkey + tray reminders, and Android WorkManager reminders + Material 3 Dark/Dynamic Glance widget.

- Added `README.md`, fixed `File` import in `androidApp/build.gradle.kts`, and added `.github/workflows/release.yml` for automated CI verification, signed Android APK/AAB builds, and Windows MSIX/EXE/MSI builds.

- Added `version.properties` with automatic `versionCode` auto-increment on Android release builds (`assembleRelease` / `bundleRelease`) and CI run-number offset in `.github/workflows/release.yml`.

- Added Play Store Privacy Policy pages (`docs/privacy-policy.html` and `PRIVACY_POLICY.md`).

- Implemented sublists (`parentId` & cycle checks), custom fields (`fields.<id>` sync + E2EE), Kanban Board view, file attachment upload/download picker, quick-add smart token parsing, project member assignee picker, Pomodoro session history dialog, desktop keyboard shortcuts, recurring next-due snackbar, multi-select bulk actions, widget overdue filter, direct Android widget list switching, and notification snooze actions across all 10 locales with unit tests.

- Added public Google Play tester guide pages (`docs/testers.html`, `docs/index.html`), fixed `.github/workflows/release.yml` invalid `secrets` conditional expressions and `$env:PFX_PASS` reference, preserved `LocalActivityResultRegistryOwner` / `LocalOnBackPressedDispatcherOwner` in `LocalAppLocale.android.kt` with a defensive guard in `PlatformFilePicker.android.kt`, and fixed the widget cold-launch list selection race in `MainShellViewModel`.

- Fixed Android home widget list switching by adding reactive config change versioning in `WidgetConfigStore` (`.commit()` + `StateFlow`) consumed inside `DoFlowGlanceWidget.provideContent` and wrapping the widget header title switcher in a larger clickable row with `updateAll` fallback in `WidgetConfigureActivity`.

- Enabled automatic Android & Windows artifact builds on every push to `main`/`master` in `.github/workflows/release.yml` and added `scripts/build-release.ps1` for one-command local release packaging.

- Redesigned the Android home widget (`DoFlowGlanceWidget`, `WidgetConfigureActivity`, `WidgetConfigStore`, `AndroidManifest.xml`, `themes.xml`) with MS To Do–style bottom-sheet list switching and settings (opacity, font size, completed/details/overdue toggles), translucent Light/Dark dividers, star toggles, and direct task opening; fixed list/task reorder races with optimistic ordering and SyncQueue pending guards, added Android `PlatformBackHandler` navigation, hardened backup/HTTP logging security, updated Windows Store `AppxManifest.xml` Partner Center identity, and modernized `README.md`.
