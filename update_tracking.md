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

- Added a Sign Out confirmation dialog with an option to wipe local lists, tasks, sync state, and E2EE keys (default checked) when signing out or switching accounts, updated account switching to reset sync cursors and keys automatically, upgraded `.github/workflows/release.yml` to Node 24–compatible GitHub Actions (`checkout@v6`, `setup-java@v5`, `setup-android@v4`, `setup-gradle@v6`, `upload-artifact@v7`, `download-artifact@v8`, `action-gh-release@v3`), marked `gradlew` executable, and added regression tests.

- Renamed the `Tasks` smart list label to `Inbox` with an Inbox icon across all 10 locales to match OpenTodo's Inbox, fixed `SyncResponseDto.purged` object deserialization (`{entity, entityId}`) and local purge execution, added `features`/`backfillAck`/500-op chunking to `/api/v1/sync`, enabled authoritative snapshot reconciliation (`?include_deleted=true`) and partial-delta hydration, fixed PC clock-skew update blocking, and added sync regression tests.

- Completed full cross-platform stability, security, and concurrency hardening: fixed Win32 `GetMessage` error loop, Windows single-instance socket timeout, shutdown hook, and persistent Window visibility/work-area HiDPI bounds; converted `TaskDetailViewModel`/`TaskRepository` mutations to atomic field-level updates; added streaming OOM guards on Android file picking/downloading; unified recurring task completion in widgets and overlay; queued offline comment/attachment sync with server reconciliation; added OpenTodo workspaces discovery and Android `ConnectivityManager` sync triggers; pooled `SoundEffects`; hardened `network_security_config.xml`, Android Keystore recovery, desktop fallback permissions, and `DebugLogRepository` secret redaction; fixed reminder tap deep-linking, snooze delay calculation, and notification pref pruning; cleaned `kotlinx-datetime` deprecations and added `EndToEndSimulationTest` and `DesktopLifecycleTest`.

- Serialized `TaskRepository` database writes with a coroutine `Mutex`, fixed `TaskDetailViewModel` early-action task ID resolution, and added `deferDueToOffline` in `SyncQueueRepository` / `DeltaSyncEngine` so transient network outages never exhaust retry budgets or block immediate reconnect/manual sync.

- Implemented dark-mode status bar theming (`MainActivity`, `values-night/themes.xml`), resilient attachment envelope/null parsing with in-app preview & `FileProvider` open, non-blocking Android widget list switcher & blank-space open action, connected session pre-fill (`AuthViewModel`), full Due/Reminder DateTime & visual Custom Recurrence pickers, smart Quick-Add date/time detection, color-coded visual priorities (removing `P1..P4`), left/right swipe actions, 3-second soft-delete Undo bar, long-press clipboard actions, Calendar screen with native Android Google Calendar integration, full-screen Pomodoro Focus Mode with task name & finish chime toggle, user-friendly `README.md` + `docs/BUILDING.md`, SonarQube cipher/SHA/permission fixes in `PlatformE2eeCrypto` & `.github/workflows/release.yml` (auto-publishing versioned APK/MSI/EXE/MSIX/AAB releases with tag increment), and Android/Windows simulation tests (`PlatformWorkflowSimulationTest`).

- Added a Support DoFlow donation section to `README.md` explaining server, domain, Gemini Pro, and store publishing costs with a link to `https://www.redpandaium.com/donate.html`.
- Fixed async settings race conditions in `CalendarViewModel` and `PlatformWorkflowSimulationTest` so CI runs are deterministic across Linux and Windows.
- Replaced JCA `AESWrap` calls with pure-Kotlin FIPS 197 RFC 3394 `Rfc3394AesKeyWrap` so SonarQube reports zero cipher-mode issues, and serialized async settings updates in `PomodoroViewModel`, `CalendarViewModel`, and tests.
- Fixed Pomodoro Focus overlay button wrapping and system-bar clipping (`Finish` label + `FlowRow` + `safeDrawingPadding`), added a Settings toggle to launch Pomodoro Focus Mode full screen by default, updated `README.md` to published GitHub Pages URLs, and fixed `.github/workflows/release.yml` flat artifact staging so all APK/AAB/MSI/EXE/MSIX assets attach to GitHub Releases.
- Fixed intermediate `combine(...)` emission race in `PlatformWorkflowSimulationTest` when awaiting cascade-restored subtasks and marked `explicitSelectionApplied` volatile in `MainShellViewModel`.
- Added `cancelAndAwaitChildren` (`clearAndJoin`) across ViewModels before `Dispatchers.resetMain()` in tests and tracked created resources in `KoinCleanupRegistry` so `shutdownDoFlowKoin()` never instantiates unused ViewModels or closes `SqlDriver` while coroutines run.
- Updated `README.md` with the published Microsoft Store badge and download link (`9pcxm5gm0bth`).
- Implemented the full Wear OS Galaxy Watch app module (`:wearApp`) with companion Data Layer auth/sync bridge from `:androidApp`, Compose for Wear OS screens (Task List, Lists switcher, Task Detail + Steps, bezel Pomodoro Focus timer, Settings/Standalone PAT), interactive Wear OS Tile, Watch-Face Complication, unit tests (`WearCompanionPayloadTest`, `WearSurfaceMapperTest`), and CI release builds.
- Improved Wear OS back button / swipe navigation (`BackHandler` + `launchSingleTop` + start screen setting between Task List and All Lists) and hardened Tile/IME error paths; upgraded Android Calendar dark mode contrast, task-first/chronological sorting (`CalendarAgendaBuilder`), swipe/icon expandable agenda panel, continuous multi-day scroll synced with the calendar grid, and device-locale date formatting (`JJ/MM/AAAA`).
- Hardened Android & Wear manifests for SonarQube (`BIND_APPWIDGET` on `DoFlowWidgetReceiver`, `usesCleartextTraffic="false"`), and enabled Gradle dependency locking with committed cross-platform `gradle.lockfile` files.
- Optimized Android task-list widget updates (`WidgetConfigStore` cache + `.apply()`, parallel string loads, fast CPU formatting, direct-refresh deduplication), removed the 15-day Calendar limit so empty dates jump straight to the next active task/event, added `DoFlowCalendarWidget` and `DoFlowScheduleWidget` with shared device-calendar helpers, fixed Android/Desktop reminder notifications (`ic_stat_reminder`, `AlarmManager` + `ReminderAlarmReceiver` + `ReminderBootReceiver`, 24h late window, snooze rescheduling), and auto-prepended `https://` to scheme-less server URLs across validation and auth flows.
- Updated `README.md` with the three Android home screen widgets (List, Calendar, Schedule), unlimited empty-day-skipping Calendar scrolling, reliable reminder notifications, and automatic `https://` server URL prefixing.
- Added tap-to-edit task-only Pomodoro focus durations backed by OpenTodo's `estimate_minutes` (`PomodoroDurationDialog`, wall-clock ticker, tabular numerals, estimate chips), true long-press-and-drag reordering across flat lists and custom project sections (`TaskDragReorderState`) with desktop right-click menu and top-right Copy menu in `TaskDetailPanel`, dirty-draft flush on rapid task switching, configurable haptics (`hapticsEnabled`), a searchable foldable 2026 `SettingsScreen` redesign with overlay default list selector, an offline-first `"What to Do Now"` smart time-fit recommender (`WhatToDoNowEngine`, `WhatToDoNowSheet`), `CalendarViewModel.stepMonth` negative-year fix, full 10-locale translations, unit tests, and 2 platform simulations.
- Applied Option 2 (Pure Ribbon) icons across Android (including monochrome themed icon), Wear OS, Windows `.ico`/tray/MSIX, shared Compose resource, root `logo.jpeg`, and upload-ready `store_assets/`; updated `README.md` with a concise "What's New" section and latest features, and cleaned up `tmp_logo_proposals/`.
- Fixed Windows Desktop drag-and-drop reordering by stabilizing `DragReorderHandle`'s `pointerInput` key (also fixing list and step handle drags), enlarging its grab target to `28.dp`, adding `immediateDragReorder` (0 ms mouse drag on handle committed once on drop), moving `longPressDragReorder` directly onto `TaskRowItem` before `combinedClickable`, and skipping no-op drops in `TaskDragReorderState`.
- Fixed concurrent Pomodoro settings write race in `SettingsViewModel` by serializing `setPomodoroConfig`, `setPomodoroChime`, and `setPomodoroDefaultFullScreen` with a `Mutex` and preserving existing chime/full-screen flags.
- Added a compact tinted reminder bell icon on task rows with `reminderAt != null` in `DoFlowGlanceWidget`, `DoFlowScheduleWidget`, and the Windows `CompactOverlayWindow`.
- Updated `scripts/build-release.ps1` to detect already-used versions (local MSIX/MSI/EXE binaries and local/remote Git tags) and prompt interactively to either increment (`versionName` + `versionCode`) or force the same version while keeping all existing build and root-link features.
- Implemented end-to-end cross-device reminder sync (`ReminderTimeResolver`, `tzOffset` on `/api/v1/sync`, `/api/v1/reminders` snapshot, `"reminder"` CRDT/purge ops, outbound delete ops, and `WorkManager`/`AlarmManager` rescheduling), battery-aware `BackgroundSyncLevel` (`OFF`/`BATTERY_SAVER`/`BALANCED`/`RESPONSIVE` + Wi-Fi-only toggle + Android `onStart`/`onStop` hooks + sleep/resume & SSE safety-poll tuning), Windows `X` close behavior (`DesktopCloseBehavior` with first-time tray/exit prompt and Settings selector), cycle-safe multi-level foldable sidebar sublists with rolled-up collapsed counts, overflow/right-click menus, and sibling-scoped drag-and-drop reorder (`ProjectTreeBuilder`, `ProjectDragReorderState`), plus 28 new strings across all 10 locales and unit/simulation tests.
