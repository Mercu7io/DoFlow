<p align="center">
  <img src="logo.jpeg" alt="DoFlow Logo" width="104" />
</p>

<h1 align="center">DoFlow</h1>

<p align="center">
  Your calm, ultra-fast to-do list for <strong>Android</strong>, <strong>Wear OS</strong>, and <strong>Windows</strong> — offline-first, end-to-end encrypted, and synced via self-hosted <a href="https://github.com/OpenTodoApp/OpenTodo">OpenTodo</a>.
</p>

<p align="center">
  <a href="https://play.google.com/store/apps/details?id=com.redpandaium.doflow">
    <img alt="Get it on Google Play" src="https://img.shields.io/badge/Google%20Play-Android%20%26%20Wear%20OS-34A853?style=for-the-badge&logo=google-play&logoColor=white" />
  </a>
  <a href="https://mercu7io.github.io/DoFlow/testers.html">
    <img alt="Join Android Beta" src="https://img.shields.io/badge/Android%20Beta-Join%20Testers-2564CF?style=for-the-badge&logo=android&logoColor=white" />
  </a>
  <a href="https://apps.microsoft.com/detail/9PCXM5GM0BTH">
    <img alt="Get it on MS Store" src="https://img.shields.io/badge/Microsoft%20Store-Windows%2010%2F11-0078D4?style=for-the-badge&logo=windows&logoColor=white" />
  </a>
  <a href="https://github.com/Mercu7io/DoFlow/releases">
    <img alt="GitHub Releases" src="https://img.shields.io/badge/GitHub-APK%20%7C%20MSI%20%7C%20EXE-181717?style=for-the-badge&logo=github&logoColor=white" />
  </a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Offline--First-SQLite-0F766E?style=flat-square" alt="Offline-First" />
  <img src="https://img.shields.io/badge/Security-AES--256--GCM%20E2EE-7C3AED?style=flat-square" alt="E2EE" />
  <img src="https://img.shields.io/badge/Tracking-Zero%20Telemetry-16A34A?style=flat-square" alt="Zero Telemetry" />
  <img src="https://img.shields.io/badge/Languages-10%20Supported-2563EB?style=flat-square" alt="10 Languages" />
</p>

---

**DoFlow** brings the clean, distraction-free experience of Microsoft To Do to the self-hosted **OpenTodo** ecosystem — keeping your lists, notes, calendars, and focus timers synchronized privately across your phone, watch, and PC, even when you are offline.

## What's New

- **Latest (`v1.0.8`+) — Pure Ribbon Icons, Smart Picker, Foldable Settings & Faster Reordering**
  - **Refreshed Pure Ribbon app icons**: clean borderless icons across Android (with a proper monochrome themed icon!), Wear OS, Windows 11 taskbar/MSIX, and store listings.
  - **Tap-to-edit Pomodoro timer**: tap the countdown clock in any task card or Focus Mode to customize that task's duration (`estimate_minutes`, synced to OpenTodo) with wall-clock accuracy.
  - **Long-press-and-drag reordering**: smooth drag-and-drop with auto-scroll and haptics across flat lists and project sections, top-right **Copy** menu inside Task Detail, and Windows right-click menu.
  - **Foldable, searchable Settings**: modern collapsible sections with live summary subtitles, overlay default list picker, and a **Vibrations & haptic feedback** toggle.
  - **“What to Do Now” picker**: offline-first suggestions fitting up to 5 priority-ranked tasks into manual or agenda-detected free time (toggleable in Settings).
- **Previous — Widgets, Unlimited Calendar & Reliable Reminders**
  - Added **Calendar** and **Schedule** Android home screen widgets alongside faster List widget updates.
  - Unlimited continuous scrolling in Calendar view (empty days skipped automatically).
  - Doze-safe Android reminder notifications (`AlarmManager` + reboot recovery) with 15m/1h snooze and automatic `https://` prefixing for server URLs.
- **Earlier — Wear OS Companion App**
  - Native **Galaxy Watch / Wear OS** app with phone Data Layer sync, Focus Pomodoro timer, Tile, and Watch-Face Complication.

---

## Screenshots

### 📱 Android — Clean Lists, Task Details & Pomodoro Focus
<p align="center">
  <img src="docs/screenshots/android-showcase.png" alt="DoFlow on Android" width="100%" />
</p>

### 💻 Windows 10 / 11 — Full Desktop App & Floating Mini-Widget
<p align="center">
  <img src="docs/screenshots/windows-showcase.png" alt="DoFlow on Windows" width="100%" />
</p>

### ⌚ Wear OS — Smart Lists, Wrist Focus Timer & Glanceable Tiles
<p align="center">
  <img src="docs/screenshots/wearos-showcase.png" alt="DoFlow on Wear OS" width="100%" />
</p>

---

## Get Started

| Platform | Download | Highlights |
| --- | --- | --- |
| **Android** | [Google Play Store](https://play.google.com/store/apps/details?id=com.redpandaium.doflow) · [GitHub APK](https://github.com/Mercu7io/DoFlow/releases) | 3 home screen widgets (List, Calendar & Schedule), native Google Calendar view, Focus mode, reliable snoozable reminders ([Closed Beta guide](https://mercu7io.github.io/DoFlow/testers.html)) |
| **Wear OS (Galaxy Watch)** | [Google Play Store](https://play.google.com/store/apps/details?id=com.redpandaium.doflow) · [GitHub APK](https://github.com/Mercu7io/DoFlow/releases) | *My Day* & Lists on wrist, Voice/Keyboard quick add, Focus Pomodoro timer, Tile & Complication, phone companion sync |
| **Windows 10 / 11** | [Microsoft Store](https://apps.microsoft.com/detail/9pcxm5gm0bth?hl=en-GB&gl=IL) · [GitHub Releases (`.msi` / `.exe`)](https://github.com/Mercu7io/DoFlow/releases) | Floating always-on-top Mini-Widget (`Ctrl+Shift+Space`), System Tray, keyboard shortcuts |

---

## Why Use DoFlow?

- **Instant & Offline-Ready** — Create tasks, check off steps, reorder lists, and leave notes with zero loading spinners. Changes stay saved on your device and sync automatically as soon as your server is reachable.
- **Your Privacy First (E2EE)** — Supports OpenTodo's full **End-to-End Encryption** using your passphrase or recovery key. Credentials stay locked inside Android Keystore or Windows Credential Manager.
- **Smart Views & Custom Lists** — Built-in *My Day*, *Important*, *Planned*, *Assigned to me*, and *Inbox*, alongside color-coded lists, nested sublists, collapsible Sections, **Board (Kanban)** view, and Saved Views.
- **Effortless Task Entry** — Write naturally (*"Dentist tomorrow 14:30"* or `!urgent` `#health`) and DoFlow suggests setting the due date and time with one tap, alongside a visual color-coded priority selector and custom recurrence builder.
- **Fast Gestures & Reordering** — Swipe right to complete/reopen tasks, swipe left to delete with a **3-second Undo bar**, **long-press and drag** anywhere to reorder tasks (including inside project sections), right-click on Windows, or use the top-right **Copy** icon inside Task Detail to copy a task or full checklist (`task + steps`).
- **Unified Calendar** — View your scheduled tasks, OpenTodo server calendars, and natively synced **Google / Android phone calendars** in a clean monthly agenda with continuous scrolling across all future dates (empty days are skipped automatically).
- **Reliable Reminders & Smart Sign-In** — Doze-safe Android reminder notifications (`AlarmManager` + reboot recovery) with 15m/1h snooze actions, faster Windows tray alerts, and automatic `https://` prefixing when entering your server address.
- **Pomodoro Focus Mode & “What to Do Now”** — Tap any Pomodoro clock to set that task's `estimate_minutes`, launch full-screen Focus mode with wall-clock precision and optional chime, or open ✨ **What to Do Now** to pick up to 5 tasks that fit your free time.
- **Attachments with Preview** — Attach links or upload files directly to tasks, preview images and text notes in-app, or save/open them with one tap.
- **10 Languages & Dark Mode** — English, French, Spanish, German, Italian, Portuguese, Chinese Simplified, Japanese, Hindi, and Arabic (with full RTL support), plus adaptive Light/Dark themes.

---

## Quick Tips

- **Widgets on Android**: Choose from three fast home screen widgets — **List** (tap the title to switch lists, empty area to open, or **+** to quick-add), **Calendar** (monthly overview with task/event dots and month navigation), and **Schedule** (continuous tasks-by-date agenda with interactive checkboxes).
- **Tiles on Wear OS**: Add the **DoFlow Tile** to your watch carousel to see remaining tasks at a glance or jump straight into Focus mode.
- **Keyboard Shortcuts (Desktop)**: `Ctrl+N` quick-add task · `Ctrl+F` search · `Ctrl+,` settings · `Ctrl+Shift+Space` toggle floating mini-widget.
- **Support DoFlow**: Optional donate links live inside *Settings* -> *Support DoFlow*.

---

## Support DoFlow

DoFlow is free, ad-free, and built independently. If it helps you stay organized every day, consider supporting its ongoing development and infrastructure costs:

- **Self-hosted server & storage** for running and testing the OpenTodo sync backend
- **Domain name & hosting** (`redpandaium.com`) for documentation, privacy policy, and beta pages
- **AI & development tools** (such as Gemini Pro) used to build, test, and maintain cross-platform features
- **App store & signing fees** (Google Play & Microsoft Store publishing)

<p>
  <a href="https://www.redpandaium.com/donate.html">
    <img alt="Support DoFlow" src="https://img.shields.io/badge/Support%20DoFlow-Donate-FF5E5B?style=for-the-badge&logo=heart&logoColor=white" />
  </a>
</p>

Every contribution—big or small—helps keep DoFlow fast, private, and actively maintained. Thank you!

---

## Privacy, Beta Testing & Building from Source

- **Public Documentation Home**: [https://mercu7io.github.io/DoFlow/index.html](https://mercu7io.github.io/DoFlow/index.html)
- **Privacy Policy**: [https://mercu7io.github.io/DoFlow/privacy-policy.html](https://mercu7io.github.io/DoFlow/privacy-policy.html) · [PRIVACY_POLICY.md](PRIVACY_POLICY.md)
- **Android Closed Beta Testers**: [https://mercu7io.github.io/DoFlow/testers.html](https://mercu7io.github.io/DoFlow/testers.html)
- **Developers / Build from Source**: [docs/BUILDING.md](docs/BUILDING.md)
