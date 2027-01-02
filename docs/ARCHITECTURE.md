# WorkoutBuddy – Architecture & Design

## Overview

WorkoutBuddy is an Android application that helps users log, track, and plan gym workouts. It uses a local-first approach with Room (SQLite) as its only data store — no backend, no cloud sync required.

---

## Layer Responsibilities

### 1. UI Layer (`ui/`)

Built entirely with **Jetpack Compose** + **Material 3**.

| File | Responsibility |
|---|---|
| `PlanScreens.kt` | The Workout tab when no workout is open: picking, done for today, progress, finished plan |
| `PlanSetupScreen.kt` | Goal, days and suggestion questions, shared with onboarding |
| `WorkoutScreen.kt` | Displays the active workout: preview, exercise cards, timers, completion and summary |
| `StepsSetup.kt`, `StepsScreen.kt` | Turning on steps, the steps card, and the day and week of steps |
| `WalkScreens.kt` | Steps during a timed walk or run, and checking the numbers before logging it |
| `LogScreen.kt` | Calendar view for browsing workout history; shows workout detail on tap |
| `OnboardingScreen.kt` | First-run profile setup (personal details, length, equipment, permissions) and the first plan |
| `ProfileScreen.kt` | View/edit profile, lifetime stats (total workouts, volume, PRs) |
| `UIComponents.kt` | Shared composables: rest timer overlay, countdown overlay, summary dialog, PR badge |
| `WavyFloatingNumbers.kt` | Animated floating-number celebration effect (e.g. on PR) |
| `WorkoutIntensityDial.kt` | Visual gauge for session intensity |
| `Navigation.kt` | Bottom navigation bar with `Workout`, `Log`, and `Profile` tabs |

**State model:** The UI observes `StateFlow`s exposed by `WorkoutViewModel` via `collectAsStateWithLifecycle()`. No business logic lives in composables.

---

### 2. ViewModel Layer (`viewmodel/WorkoutViewModel.kt`)

Single ViewModel for the entire app. Responsibilities:

- **Workout generation** – opens planned workouts and extras, selects exercises, seeds recommended weights/reps
- **Active session state** – tracks which sets are done, current exercise states
- **PR detection** – re-evaluates all sets after each update to flag new personal records
- **Timers** – three independent coroutine jobs:
  - `timerJob`: global session stopwatch
  - `cooldownJob`: per-set rest timer (auto-starts on set completion)
  - `countdownJob`: per-set countdown for CARDIO/HOLD exercises
- **Calorie & step estimation** – calculated at workout completion
- **History/Log** – manages selected date, fetches workouts by date range, loads workout detail
- **User profile management** – onboarding, profile edits, strength/stamina score updates after each session
- **Adaptive weight recommendations** – scales baseline weight ratios (e.g. Squat 0.75× bodyweight, Deadlift 0.90×, Bench 0.55×) by `strengthScore`, rounded to the nearest 2.5kg plate

**Key StateFlows:**

```kotlin
val activeWorkout: StateFlow<WorkoutEntity?>
val isWorkoutStarted: StateFlow<Boolean>
val workoutDuration: StateFlow<Long>
val activeExerciseStates: StateFlow<List<ActiveExerciseState>>
val cooldownRemaining: StateFlow<Int>
val countdownRemaining: StateFlow<Int>
val workoutSummary: StateFlow<WorkoutSummaryState?>
val allCompletedWorkouts: StateFlow<List<WorkoutEntity>>
val selectedWorkoutDetail: StateFlow<WorkoutDetailState?>
```

---

### 3. Repository Layer (`data/`)

| File | Responsibility |
|---|---|
| `WorkoutRepository.kt` | Single repository wrapping all `WorkoutDao` calls; runs DB operations on `Dispatchers.IO` |

The repository is the single source of truth. The ViewModel never touches the DAO directly. `DatabaseInitializer.kt` (in `data/database/`) seeds the default 60+ exercise library on first launch instead of a separate repository class.

---

### 4. Database Layer (`data/database/`)

**Room** database (schema version 26) with a single `WorkoutDao` exposing 40+ queries.

#### Entity Relationships

```
ExerciseEntity (1) ──< WorkoutSetEntity >── (1) WorkoutEntity

UserProfileEntity (single row, id = 1) — independent of the above,
read by the ViewModel to drive adaptive weight recommendations
and updated after each completed workout.
```

- An `ExerciseEntity` is a static definition (name, type, muscle group, etc.)
- A `WorkoutEntity` is one gym session
- A `WorkoutSetEntity` is a single set within a session, linked to both a workout and an exercise (cascade-deleted with its parent workout)
- A `PlanEntity` is a workout plan, with its queue in `PlanWorkoutEntity` and kept exercises in `PlanMainLiftEntity`
- A `UserProfileEntity` is the single user's profile and running strength/stamina scores

#### Key Design Decisions

- **Draft pattern**: A workout starts as `isCompleted = false` (a draft). It is marked `isCompleted = true` only when the user taps "Complete Workout". This allows mid-session state to survive app restarts.
- **Recommended vs actual values**: Each set stores both `recommendedWeight/Reps/Time/Distance` (pre-calculated suggestions) and the actual logged values. This supports displaying "suggested" alongside logged values.
- **PR flag**: `isPR` on `WorkoutSetEntity` is recalculated dynamically every time a set is updated, by comparing against all historical sets for that exercise.
- **Session snapshotting**: `WorkoutEntity` stores `startingStrengthScore`/`startingStaminaScore` (the user's scores at session start) alongside `strengthGain`/`staminaGain`, so historical sessions retain the score context they were generated under even as the live profile score changes. When the live score changes mid-workout for another reason (personal details edited, an old workout deleted), the open workout's starting scores move along. Unticking or removing a set takes back what it added.

---

## Data Flow: Completing a Set

```
User taps "Done" on a set
        │
        ▼
WorkoutViewModel.toggleSetCompletion(setId, true)
        │
        ├─► Fills in recommended values if user left fields blank
        ├─► repository.updateWorkoutSet(updatedSet)
        ├─► reevaluatePRsForExercise(workoutId, exerciseId)  ← checks all history
        ├─► loadExerciseStatesForWorkout(workoutId)          ← refreshes UI state
        └─► triggerCooldown(exercise)                        ← starts rest timer
```

---

## Workout Plans (`plan/`)

Every user has a plan: a queue of workouts for a goal and a number of days a week. The rules are in `prds/issue-9-workout-plan.md`.

| File | Responsibility |
|---|---|
| `PlanSchedule.kt` | Plain functions: the order of workouts, which three to offer, when each is ready |
| `PlanExercises.kt` | Plain functions: main lifts with their fallbacks, and the extras around them |
| `Recovery.kt` | How tired each muscle is and why, and which ones are left out, worked out from recent logged sets (nothing is stored) |
| `TargetNote.kt` | What changed in a target since last time, and why |
| `PlanManager.kt` | Reads and updates the plan in the database. `state()` is everything the Workout tab shows |

`workoutPage()` in `PlanScreens.kt` decides what the Workout tab shows: set up, picking, a workout, done for today, or the finished plan. The daily reminder only notifies when a planned workout is ready (`PlanManager.shouldRemind()`).

```
App launch / workout complete
        │
        ▼
loadOrGenerateActiveWorkout()
        │
        ├─ Draft exists? ──YES──► Load it
        └─ No draft ──► plans.next() ──► createDraft() (nothing without an active plan)

User picks a workout ──► openPlannedWorkout() ─┐
User picks an extra  ──► openExtraWorkout()  ──┴─► replaces the unstarted draft
                                                    (a planned one keeps its exercises for later)
```

An extra belongs to the plan (`planId`) but to no planned workout (`planWorkoutId` is null), so it counts in the results without using one up.

---

## Home screen widgets (`widget/`)

Two plain `RemoteViews` widgets, `WorkoutWidget` and `StepsWidget`. `WidgetFaces.kt` decides what they say and has no Android code, `WidgetViews.kt` draws it (words are pictures, because a home screen cannot use the app's font; only running countdowns are text), and `HomeWidgets` loads the data and schedules the next update (about every 15 minutes, without waking the phone).

- The view model saves the running timer to `AppSettings.widgetTimer` whenever the app goes to the background. While the process is alive it also handles the widget's buttons, through `WorkoutApplication.onWidgetButton`. Once Android has closed the app, only the rest buttons work.
- The widget reads steps with `StepManager.peekToday`, which never saves, so it can't race the app's own stamina award.
- `StepsWidgetActivity` is the only place that asks for `READ_HEALTH_DATA_IN_BACKGROUND`, while the steps widget is being added.

## Owned dumbbells

`OwnedWeights` (empty = any weight) is saved on the profile and in each equipment preset. `WorkoutProgressionHelper.recommendSet` only suggests these for exercises that use dumbbells.

## Export and import

`Backup` writes every table and the lasting settings to one CSV file, a section per table. Exercises are written by name, since ids differ between phones. An import fills a new database first, and `WorkoutDatabase.getDatabase` puts it in place when the app restarts, so a bad file changes nothing. A new table has to be added to `Backup.TABLES`, and a new column with a time to `Backup.TIMES`.

## Steps (`steps/`)

Optional and off by default. The rules are in `prds/issue-10-step-tracking.md`.

| File | Responsibility |
|---|---|
| `StepSources.kt` | Reads every source that works on this phone and keeps the higher count |
| `HealthConnectSteps.kt`, `PhoneCounterSteps.kt` | The two sources. Health Connect is never touched before Android 9 |
| `StepRules.kt`, `StepCalendar.kt` | Plain functions: goals, day totals, weeks |
| `StepManager.kt` | Saves days in `step_days`, gives stamina once a day, and is what the screens show |
| `LiveSteps.kt`, `WalkTracker.kt` | Counts steps during a timed walk or run, including when Android closes the app |

Nothing is written to Health Connect. `HealthPrivacyActivity` explains this to the user and must match `docs/privacy-policy.html`, which is public as soon as it is on `master`.

---

## Timer Architecture

All three timers are `Job`s launched in `viewModelScope` using `delay(1000)` loops. They are cancelled in `onCleared()` automatically via the ViewModel scope.

```
viewModelScope
    ├── timerJob         (session stopwatch: increments every second)
    ├── cooldownJob      (rest countdown: decrements from exercise.impactLevel duration)
    └── countdownJob     (exercise countdown: decrements from set.recommendedTime)
```

Rest timer durations by impact level:
- `HIGH` → 120 seconds (2 min)
- `MEDIUM` → 60 seconds (1 min)
- `LOW` → 30 seconds

On timer expiry, `TimerExpiredReceiver` (a `BroadcastReceiver` registered by `WorkoutApplication`) fires a system notification through the channel created at app startup and plays `res/raw/chime.ogg`. `MainActivity` requests the `POST_NOTIFICATIONS` runtime permission on Android 13+ (API 33) so this still works in the background.

---

## Assets (`app/src/main/res/`)

- **`drawable-nodpi/ic_ex_*.webp`, `art_ex_*.webp`** — two drawings per seeded exercise (round thumbnail, full numbered how-to), looked up from the exercise name
- **`drawable-nodpi/ic_muscle_*.webp`** — muscle group close-ups
- All of these are generated by `tools/exercise_art`
- **`drawable/ic_launcher_foreground.xml` / `ic_launcher_background.xml`** — adaptive icon layers (API 26+)
- **`mipmap-*dpi/ic_launcher*.png`** — legacy/round launcher icons across densities
- **`raw/chime.ogg`** — sound played by `TimerExpiredReceiver` on timer expiry
- **`xml/backup_rules.xml`, `xml/data_extraction_rules.xml`** — Android backup and data-extraction policy (the Room DB is local-only, so these mainly govern what survives auto-backup)

---

## Calorie Estimation Model

Calories are estimated at workout completion using simplified metabolic equivalents:

| Type | Formula |
|---|---|
| **Lift** (weighted) | `weight × reps × 0.05 + 3.0` kcal/set |
| **Lift** (bodyweight) | `reps × 0.2 + 3.0` kcal/set |
| **Running** | `75 × distance_km` kcal |
| **Walking** | `40 × distance_km` kcal |
| **Cycling** | `30 × distance_km` kcal |
| **Elliptical** | `7 × duration_min` kcal |
| **Hold** (plank, etc.) | `0.15 × duration_sec` kcal (~9 kcal/min) |

---

## Build Configuration

| Property | Value |
|---|---|
| `compileSdk` | 36 |
| `minSdk` | 24 (Android 7.0) |
| `targetSdk` | 36 |
| `jvmToolchain` | 17 |
| `versionCode` | 14 |
| `versionName` | 3.1 |

Key Gradle plugins:
- `kotlin.serialization` – for navigation type-safe routes
- `ksp` – Room annotation processing
- `compose.compiler` – Compose compiler plugin
