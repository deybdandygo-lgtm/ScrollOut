# Project Specification: ScrollOut — Personal Screen Time & App Blocker (Android)

## 1. Project Overview
**ScrollOut** is a personal, offline-first Android application inspired by BePresent to track daily app screen time, enforce app limits and strict focus sessions ("Beast Mode"), and reward low screen time with XP and daily streaks. No cloud backend, authentication, or billing libraries are required.

> **In-Place Upgrade Invariant:** Although the user-facing brand name is **ScrollOut**, `applicationId`, Gradle `namespace`, Kotlin package `com.personal.LessScreen`, Room database (`LessScreenDatabase`, `version = 2`), and DataStore filename (`less_screen_prefs`) remain unchanged so updates install cleanly over existing builds without losing user data or Accessibility permissions.

## 2. Tech Stack & Architecture
- **Language:** Kotlin (100%)
- **SDK & Build:** `minSdk 26` / `compileSdk 37`, KSP for Room code generation
- **UI Framework:** Jetpack Compose with Material 3 (Single-Activity architecture except for `ShieldActivity`), custom Green & White Light / Deep-Forest Dark theme (`dynamicColor = false` by default)
- **Architecture Pattern:** Clean MVVM + Repository Pattern with manual DI via an `AppContainer` on a custom `Application` class (no Hilt)
- **Local Persistence:**
  - **Room Database:** Structured data (restricted apps, daily usage logs, XP/streak history)
  - **Jetpack DataStore (Preferences):** App settings, strict mode active state, focus session end timestamps, and `ThemeMode` (`SYSTEM`, `LIGHT`, `DARK`)
- **Background Execution:**
  - `AccessibilityService` (`TYPE_WINDOW_STATE_CHANGED` only) for real-time foreground app detection
  - `UsageStatsManager` / `UsageEvents` for accurate screen time aggregation
  - `WorkManager` for nightly 11:55 PM XP/streak calculation and daily rollovers

## 3. Strict Architectural Rules (For AI Agents)
1. **Decouple Core System Services:** `AppBlockerService` (AccessibilityService) and `UsageTracker` MUST NOT contain Jetpack Compose code or direct business/gamification logic. They must read rules from a clean repository/DataStore interface.
2. **Battery Efficiency:** `AccessibilityService` must ONLY subscribe to `typeWindowStateChanged` with `canRetrieveWindowContent="false"`. Never poll in an infinite `while(true)` loop.
3. **Permission Safety:** Never crash if `PACKAGE_USAGE_STATS` or Accessibility permissions are revoked by the OS; gracefully expose permission states via `StateFlow` to the UI.
4. **Extensibility:** Keep gamification (`GamificationManager`), blocking rules (`BlockerRepository`), and future custom hooks (e.g., webhooks, snooze timers, schedules) in isolated packages so new features can be added without modifying `AndroidManifest.xml` service declarations.
5. **Beast Mode Enforcement:** While Beast Mode is active, the app MUST block `com.android.settings` and lock in-app limit-editing screens until the focus timer expires or the user explicitly confirms early cancellation (canceling early unlocks immediately without awarding Beast Mode completion XP).

## 4. Target Package Structure
```text
com.personal.LessScreen/
├── core/
│   ├── blocker/        # AppBlockerService, ShieldActivity, StrictModeGuard
│   ├── permissions/    # PermissionHelper (StateFlow permission checker)
│   ├── usage/          # UsageTracker (UsageStatsManager / UsageEvents wrapper)
│   └── worker/         # DailySummaryWorker (WorkManager)
├── data/
│   ├── local/          # Room Database, DAOs, Entities
│   ├── preferences/    # DataStore manager, ThemeMode
│   └── repository/     # BlockerRepository, StatsRepository
├── domain/
│   ├── gamification/   # XP & Streak calculation logic
│   ├── stats/          # StatsAggregator, StatsChartScale, StatsModels
│   └── extensions/     # Future custom hooks (webhooks, snooze timers, schedules)
└── ui/
    ├── components/     # ScrollOutLogo, ScrollOutCard, ScrollOutStatusPill
    ├── onboarding/     # Permission checker & guided setup screen
    ├── dashboard/      # Home screen (screen time, streak, XP, per-app bars)
    ├── stats/          # Daily/Weekly/Monthly analytics & bar charts
    ├── apps/           # Installed apps picker & limit configurator
    └── theme/          # Material 3 Compose theme (Color, Shape, Type, Theme)
```
