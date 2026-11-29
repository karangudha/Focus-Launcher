# Focus Launcher

> **Minimalist Android launcher & focus timer to stop doomscrolling and reclaim time.**

Focus Launcher replaces your phone's distracting grid of app icons with an intentional, calm home screen. It points you toward your planned tasks, provides quick access only to your essential apps, and introduces intentional friction against addictive apps through customizable daily allowances, session limits, and progressive cooldowns.

---

## Key Features

- **Intentional Home Screen**: Clean layout displaying a large clock, a smart *"Do this now"* card, a *"Later today"* task queue, and up to 4 quick-launch apps.
- **Stop Doomscrolling (The Limiter)**:
  - Designate distracting apps (e.g., social media, video feeds) as restricted.
  - Set a free daily allowance (e.g., 15 minutes/day).
  - Once the allowance is spent, opening the app triggers a duration picker (5 or 15 minutes).
  - Enforces progressive cooldowns using a dynamic simulator equation: $W(n) = W_{\min} + a[(n+c)^p - c^p]$ with random $p \in [1.20, 1.50]$, $2\times$ multiplier for 15-minute sessions, exact button preview ($mm\text{ }ss$), and uncapped friction.
- **Rule-Based Task Suggestions**: Automatically prioritizes high-value tasks without needing machine learning or heavy background processing.
- **Friction-Free App Search**: Minimalist app drawer with real-time search so you can still reach all installed apps when you genuinely need them.
- **100% Private & Offline**: Zero network permissions in `AndroidManifest.xml`. No tracking, no analytics, no external servers—all data resides strictly on your device.

---

## UI Flow & Design

The UI is designed around fast comprehension and high intentionality:

1. **Home Screen**: Clock, current priority task, daily queue, and 4 pinned apps.
2. **Duration Picker**: Pick an intentional session length before diving into a restricted app.
3. **Cooldown Pop-over**: Visual countdown discouraging mindless re-opening.
4. **App Setup & Drawer**: Smooth, searchable list of launchable apps.

*(Visual design specifications are located in [`Focus Launcher – UI Screens & Flow-png`](./Focus%20Launcher%20–%20UI%20Screens%20&%20Flow-png))*

---

## Tech Stack & Architecture

- **Platform**: Android 10+ (API 29 to 35)
- **Language**: Kotlin 2.0+
- **UI Toolkit**: Jetpack Compose with Material 3
- **Local Persistence**: Room Database (SQLite) + Jetpack DataStore
- **Architecture**: Clean Architecture / MVVM with unidirectional data flow
- **Limiter Engine**: Pure Kotlin state machine driven by Android Accessibility Service & System Alert Window (Overlay)

---

## Project Structure

```
Focus-Launcher/
├── app-android/               # Android Studio project
│   ├── app/                   # Application module (Compose UI, ViewModels, Room DB)
│   │   ├── src/main/java/com/focuslauncher/
│   │   │   ├── apps/          # App drawer, search, launcher repositories
│   │   │   ├── data/          # Room DB, Entities, DAOs, Converters, SettingsStore
│   │   │   ├── di/            # Dependency injection
│   │   │   ├── limiter/       # Pure limiter engine, accessibility tracker & overlay
│   │   │   ├── tasks/         # Task management & suggestion engine
│   │   │   └── ui/            # Compose screens, theme, navigation
│   │   └── release/           # Release APK outputs
│   └── build.gradle.kts       # Gradle build configuration
├── Focus Launcher – UI Screens & Flow-png/ # Design references and mockups
├── Focus Launcher Build Specification (v1).md # Comprehensive build specification
├── Android Setup.md           # Local development setup instructions
└── README.md                  # Project overview
```

---

## Getting Started

### Prerequisites

- Android Studio (Ladybug or newer)
- Android SDK Platform 35 & Build-Tools
- JDK 17+ (configured as the Gradle JDK)

### Building from Source

1. Clone the repository:
   ```bash
   git clone https://github.com/karangudha/Focus-Launcher.git
   cd Focus-Launcher/app-android
   ```

2. Open the `app-android` folder in Android Studio.
3. Allow Gradle to sync dependencies.
4. Build and run on an emulator (API 29+) or physical device:
   ```bash
   ./gradlew :app:assembleDebug
   ```

### Download the Application

Check out the [Releases](https://github.com/karangudha/Focus-Launcher/releases) page to download the latest signed `app-release.apk`.

---

## License

This project is licensed under the [MIT License](LICENSE).
