# WILLGUARD — PHASE 1 IMPLEMENTATION
## Study Mode Foundation

### Objective

Implement a reliable, local-first Study Mode in the existing WILLGUARD Android application. This phase includes subject management, a persistent subject-wise study timer, session history, daily study totals, configurable daily goals, Pomodoro focus/break cycles, best-effort completion notifications, and backup/restore/delete-all integration.

This is a feature implementation, not a redesign or broad refactor.

---

## 0. Mandatory source-of-truth gate — do this first

The Phase 0 audit confirmed that `/app/applet` contains the WILLGUARD Android project, but it has no `.git` metadata. Its connection to `https://github.com/dewycode/ember` and synchronization status could not be verified.

Before editing any file:

1. Check whether the current environment has a supported GitHub integration or repository-sync workflow.
2. Verify whether `/app/applet` is the current project copy corresponding to `https://github.com/dewycode/ember`.
3. If possible, load/synchronize the latest repository state without overwriting local work.
4. Verify the repository identity, branch, commit and working-tree status using the supported integration.
5. If this cannot be verified, STOP before implementation and explain the exact supported next step. Do not initialize a new Git repository, guess a branch, claim synchronization, or silently replace files.

Do not delete or overwrite any existing project files to solve this gate. Once the source-of-truth issue is resolved, continue with the implementation below.

### Project identity and existing constraints

The audited project uses:
- Root project name: `WILLGUARD`
- Application ID: `com.aistudio.ember.krmvqt`
- Namespace: `com.example`
- Kotlin, Jetpack Compose, Material 3
- Room database currently at schema version 4
- DataStore, WorkManager and existing encrypted `.wgb` backup infrastructure

Preserve the current package, application ID, namespace, project identity, architecture and user data. Do not broadly rename legacy Ember-named classes or the `com.example.data.firebase` package.

WILLGUARD must remain:
- Local-first, account-free and offline-capable.
- Free of Firebase, Google Sign-In, cloud databases, mandatory network services, analytics, ads and crash-reporting SDKs.
- Built with the existing dependencies. Do not add dependencies unless a verified technical blocker makes one essential; if so, stop and explain before adding it.
- Consistent with the established WILLGUARD visual identity and existing design tokens.

Do not add community, subscriptions, payments, cloud sync, AI network services, arbitrary app blocking or new Android permissions.

---

## 1. Scope and approved product decisions

Implement the following in Phase 1:

1. Subject creation, editing, ordering and archiving.
2. One subject-wise study timer with start, pause, resume and stop.
3. Persisted study sessions and a basic session-history list.
4. Daily and per-subject study-time aggregation from completed focus sessions.
5. User-configurable daily study goal.
6. Pomodoro presets and configurable focus, short-break and long-break durations.
7. Best-effort completion notification using existing WorkManager and notification patterns.
8. Study Mode UI and navigation entry points.
9. Encrypted backup/restore and Delete All integration.

Approved decisions:
- Keep the existing five primary tabs unchanged: Today, Journey, Protect, Journal and Insights.
- Add Study Mode through the existing navigation drawer and a contextual shortcut on Today. Do not add a sixth bottom tab.
- Attribute a session to the local date on which it started (`localDateKey`). Do not split a session across midnight in this phase.
- Use WorkManager best-effort completion notifications. Do not request exact-alarm access and do not add a foreground-service timer.
- Archive a subject when it has study history. Hard deletion may be allowed only when it has no sessions.
- Bump Room schema from v4 to v5 with an explicit `MIGRATION_4_5`.
- Bump the app backup format to v2 while retaining backward compatibility for v1 backups.
- Keep `Room exportSchema = false` for this phase unless the repository already has a project-wide schema export convention that the audit missed.
- Leave legacy Firebase-named packages and root Firebase/Firestore template files untouched. Do not introduce or activate Firebase.

---

## 2. Inspect before implementing

Re-open and inspect the current source files before making changes. The Phase 0 audit is a map, not permission to assume the code has remained unchanged.

Relevant paths identified by Phase 0 include:

- `app/src/main/java/com/example/ui/EmberApp.kt`
- `app/src/main/java/com/example/ui/components/EmberBrandComponents.kt`
- `app/src/main/java/com/example/ui/screens/TodayScreen.kt`
- `app/src/main/java/com/example/ui/screens/SecondaryScreens.kt`
- `app/src/main/java/com/example/ui/viewmodel/EmberViewModel.kt`
- `app/src/main/java/com/example/data/local/EmberDatabase.kt`
- `app/src/main/java/com/example/data/local/EmberLocalEntities.kt`
- `app/src/main/java/com/example/data/local/EmberLocalDaos.kt`
- `app/src/main/java/com/example/data/firebase/EmberRepository.kt` (local-only implementation despite legacy package name)
- `app/src/main/java/com/example/data/journal/JournalReminderScheduler.kt`
- `app/src/main/java/com/example/data/commitment/PermissionCheckWorker.kt`
- `app/src/main/java/com/example/data/backup/BackupModels.kt`
- `app/src/main/java/com/example/data/backup/BackupSerializer.kt`
- `app/src/main/java/com/example/data/backup/LocalBackupManager.kt`

Confirm exact current constructors, dependency injection, database access, navigation patterns, backup format and tests. Do not invent APIs or duplicate existing abstractions. Adapt paths and class names only when the actual repository requires it, and report those differences.

---

## 3. Data model and persistence

Create the smallest robust model that supports the required behavior. Prefer the Phase 0 proposal unless current code inspection reveals a concrete reason to change it.

### Study subjects

Create a `study_subjects` table with appropriate fields such as:
- Stable ID (prefer UUID string if consistent with existing entities).
- Name.
- Optional color/icon metadata only if already supported by the design system and genuinely useful.
- Sort order.
- Created and updated timestamps.
- Archived state / archived timestamp.

Rules:
- Trim and validate names.
- Prevent duplicate active subject names using a clearly defined case-insensitive policy.
- Archived subjects disappear from the active subject picker but remain available in historical session records.
- Prevent deleting a subject that has sessions. Prefer archive instead.
- Subject reordering must persist.

### Study sessions

Create a `study_sessions` table with fields sufficient to persist:
- Stable session ID.
- Subject ID (nullable only when required for a break session).
- Session type: stopwatch/manual focus, Pomodoro focus, short break or long break.
- Status: RUNNING, PAUSED, COMPLETED or DISCARDED.
- Start and end wall-clock timestamps.
- Captured `localDateKey` at session start.
- Accumulated elapsed seconds.
- Active-segment start wall-clock timestamp.
- Active-segment start monotonic timestamp (`SystemClock.elapsedRealtime()`).
- Boot count captured at active-segment start, where supported.
- Planned duration for Pomodoro sessions.
- Pomodoro cycle index or equivalent minimal cycle metadata.
- Whether the session counts toward study totals.

Use appropriate foreign keys and indexes. Enforce at most one active RUNNING or PAUSED session at a time, preferably with a SQLite partial unique index if supported by the existing Room/SQLite setup. Also enforce this transactionally in the repository.

Avoid unnecessary fields and do not store derived totals that can be queried reliably from completed sessions.

### Database migration

- Register entities and DAOs in `EmberDatabase`.
- Bump database version exactly once, v4 → v5.
- Add explicit `MIGRATION_4_5`.
- Preserve all existing v4 data.
- Do not use destructive migration fallback.
- Add a migration test that opens a v4 fixture/database and verifies existing data remains intact and new tables are created correctly.

### Preferences

Create a dedicated DataStore, e.g. `ember_study_prefs`, for:
- Daily goal minutes.
- Pomodoro focus duration.
- Short-break duration.
- Long-break duration.
- Long-break interval / focus-cycle count.
- Selected preset or custom mode, if needed.

Validate and clamp values. Suggested daily goal range: 5–720 minutes. Suggested reasonable Pomodoro ranges should prevent zero or absurd durations. Use sensible defaults (25-minute focus, 5-minute short break, 15-minute long break, long break after 4 focus sessions), but allow the user to configure them.

Do not store active timer state only in DataStore or Compose state. Room session records are authoritative.

---

## 4. Timer reliability — critical

Do not implement a timer by decrementing an in-memory integer every second. Do not rely on a coroutine remaining alive in the background.

Build one reusable timer engine for stopwatch and Pomodoro sessions.

### Clock strategy

Inject clock dependencies into a testable pure-Kotlin timer engine:
- Wall clock (`System.currentTimeMillis()`).
- Monotonic clock (`SystemClock.elapsedRealtime()`).
- Boot count where available.

For a RUNNING session:
- If current boot count matches the saved active-segment boot count and monotonic time has not moved backwards, calculate the active segment using monotonic elapsed time.
- Otherwise, use a defensive wall-clock fallback for reboot or unavailable boot-count cases.
- Clamp invalid/negative deltas. For a planned Pomodoro session, do not recover an unbounded duration. For open-ended stopwatch sessions, apply a defensible upper bound and ask the user to review unusually large recovered durations.
- Total elapsed = previously accumulated seconds + current active-segment delta.

### State transitions

All transitions must be transaction-safe and idempotent:

- Start: reject a new session if another session is RUNNING or PAUSED. Never silently replace an active session.
- Pause: only transition RUNNING → PAUSED; fold the active delta into accumulated seconds exactly once.
- Resume: only transition PAUSED → RUNNING; stamp a new active segment.
- Stop/complete: fold the final active delta exactly once if running, then mark COMPLETED and set end timestamp.
- Discard: mark DISCARDED or delete only where the data policy safely permits; do not include discarded sessions in totals.
- Repeated taps/calls must not double-count time or create duplicate rows.

Use `RoomDatabase.withTransaction` for read-modify-write operations where needed.

### Lifecycle behavior

The timer must remain correct across:
- Navigation between tabs/screens.
- Activity recreation and configuration changes.
- App backgrounding.
- Process death and app relaunch.
- Device reboot.
- Wall-clock/NTP changes during the same boot.
- Midnight and timezone changes.

The UI may tick once per second to refresh the display, but every displayed value must be derived from persisted session timestamps and the timer engine. The timer must not depend on a background coroutine.

Do not add a foreground service. A notification is not the source of truth for timer state.

---

## 5. Subject timer and session history UI

Create a dedicated Study Mode screen using existing Compose and design-system components.

Required user-facing capabilities:
- View active subjects.
- Add, rename, reorder and archive subjects.
- Select a subject and start a stopwatch-style study session.
- Pause, resume and finish the active session.
- Clearly show which subject is being studied.
- Display elapsed time accurately.
- Show today's completed study time and per-subject totals.
- Show recent completed session history with subject, duration, mode and date.
- Distinguish Pomodoro focus sessions from break sessions.
- Allow safe discard of an accidental session with confirmation where appropriate.

UI requirements:
- Use the existing WILLGUARD visual identity and Harbor Steel / established design tokens.
- Keep the screen calm, focused and professional.
- Avoid gamification-heavy visuals, noisy gradients, excessive cards or unnecessary animations.
- Support smaller Android screens, accessibility semantics and dynamic text.
- Do not copy Social Sentry's exact UI, wording, branding or assets.
- Do not change unrelated screens or the five-tab navigation.

Add a Today-screen shortcut that opens Study Mode. Add a drawer entry using the existing drawer pattern. Preserve existing navigation behavior.

---

## 6. Daily goals and aggregation

Calculate study totals from completed sessions only:
- Include stopwatch/manual focus sessions and Pomodoro focus sessions.
- Exclude short breaks, long breaks and discarded sessions.
- Do not count RUNNING or PAUSED sessions as completed study time in historical totals. The active timer can be shown separately.
- Query totals by `localDateKey` and subject.
- Use integer seconds internally; format for display.
- Ensure multi-session totals are summed once and only once.

Daily goal:
- Let the user set and update a daily goal.
- Show today's progress and goal in minutes/hours.
- Cap visual progress at 100%, while still showing actual time if the goal is exceeded.
- Persist settings across app restarts.
- Do not infer that scheduled or planned time equals actual study time.

Do not repurpose `HabitType.LEARNING` checkbox/minutes as the study-session source of truth. Do not silently change existing habit history.

---

## 7. Pomodoro

Implement configurable:
- Focus duration.
- Short-break duration.
- Long-break duration.
- Number of focus sessions before a long break.
- Presets such as 25/5 and 50/10, plus custom values.

Behavior:
- Focus sessions are associated with a selected subject and count toward study totals.
- Break sessions do not count toward study totals and do not require a subject.
- Persist each focus and break segment as a session record.
- After a focus session completes, show an explicit next-step choice. Do not automatically start a break.
- After a break completes, show an explicit choice to start the next focus session. Do not automatically start focus.
- Keep the cycle index consistent across app restarts.
- Prevent multiple simultaneous sessions.
- A user may stop a cycle; never trap the user in a timer flow.
- Clearly distinguish planned duration from actual elapsed time.

Use the same timer engine as the stopwatch. Do not build a second independent timer implementation.

---

## 8. Completion notifications

Reuse existing notification and WorkManager patterns, especially `JournalReminderScheduler.kt`.

- Schedule a best-effort WorkManager notification for a running Pomodoro focus or break session.
- Cancel or replace stale work on pause, resume, stop, discard or session transition.
- A stale worker must re-check the authoritative Room session state before notifying.
- Check `POST_NOTIFICATIONS` permission using the existing project pattern. If denied, fail gracefully; in-app completion must still work.
- Tapping a valid notification should open Study Mode.
- Reconcile overdue/stale scheduled work on app startup or through an existing appropriate worker/boot path.
- Integrate cancellation into `LocalBackupManager.stopAndroidRuntimeServices()` and Delete All.

Do not add `SCHEDULE_EXACT_ALARM`, `USE_EXACT_ALARM`, a new foreground service, or new manifest permissions. Do not describe WorkManager notifications as exact or guaranteed; Doze and OEM battery policies may delay them.

---

## 9. Backup, restore and Delete All

Study data is user-owned local data and must be included in encrypted manual `.wgb` backups.

- Bump app backup format from v1 to v2.
- Add subjects, sessions and Study preferences to the v2 backup payload.
- Maintain backward compatibility: v1 backups without study fields must still restore correctly with default Study preferences and no subjects/sessions.
- Validate payloads before modifying the database.
- Restore transactionally.
- Preserve archived subjects and completed history.
- Never restore a RUNNING session with stale monotonic timestamps as if the old active segment were still valid. Convert an interrupted active session safely to PAUSED or recover it using a documented safe rule.
- Ensure encrypted backup export respects existing decryption-error safeguards.
- Delete All must clear study tables, Study DataStore preferences, scheduled WorkManager tasks and related notifications.
- Verify that restore and Delete All do not affect unrelated data or existing security behavior.

Do not weaken encryption or alter the `.wgb` cryptographic scheme.

---

## 10. Tests — required before declaring completion

Use existing test dependencies. Do not add test libraries without approval.

Add focused tests, splitting files where useful.

### Timer engine
- Start, pause, resume, stop and discard transitions.
- Exact elapsed-time calculations using fake clocks.
- Repeated pause/resume/stop idempotency.
- Wall-clock jump immunity within the same boot.
- Reboot / boot-count-unavailable fallback.
- Invalid or negative clock deltas.
- Planned-duration cap and unusually long recovery behavior.

### Repository and database
- Subject create, rename, reorder, archive.
- Duplicate active subject names.
- Subject deletion blocked when sessions exist.
- One active session maximum, including concurrent start attempts.
- Completed-session history ordering.
- Multi-session daily and subject totals.
- Break and discarded session exclusion.
- Midnight attribution to start date.
- Room v4 → v5 migration preserving existing data.

### Preferences and Pomodoro
- Default and custom settings persistence.
- Input validation/clamping.
- Focus → short break → focus → long break cycle.
- Explicit user confirmation before each next segment.
- Break time excluded from totals.

### Notifications
- Permission granted and denied.
- Stale worker does not notify for stopped/discarded/paused sessions.
- Work cancellation/rescheduling.
- Notification route opens Study Mode.

### Backup and wipe
- v2 round-trip of subjects, sessions and preferences.
- Restore of legacy v1 backup.
- Safe handling of interrupted active sessions.
- Delete All clears all Study data and scheduled work.

### UI
- Add Compose tests for core flows and stable test tags.
- Verify responsive layout on narrow screens.
- Verify timer state and controls remain correct after screen recreation.

---

## 11. Implementation workflow

Work in small, reviewable steps. Do not dump the entire implementation into one unverified change.

Suggested order:
1. Confirm source-of-truth gate and inspect current code.
2. Add models, Room entities, DAOs and v4 → v5 migration with tests.
3. Add timer engine and repository transitions with deterministic fake-clock tests.
4. Add preferences and daily aggregation.
5. Add subject management, timer and history UI.
6. Add Pomodoro behavior using the same timer engine.
7. Add WorkManager completion notification.
8. Add backup v2 compatibility and Delete All integration.
9. Wire navigation and Today shortcut.
10. Run all required tests and builds; inspect regressions.

After each logical step:
- Compile/test the affected module.
- Fix failures before proceeding.
- Avoid unrelated refactoring.
- Keep the diff limited to Phase 1.

If a requirement conflicts with the existing architecture, stop and explain the conflict and proposed smallest safe adjustment before making a broad change.

---

## 12. Final report required

At completion, report:

1. Source repository identity, branch and commit, if verifiable.
2. Exact files added and modified.
3. Room schema and migration details.
4. Study subject/session data model.
5. Timer recovery strategy and known limitations.
6. Pomodoro behavior and cycle rules.
7. Notification behavior and Android limitations.
8. Backup v1/v2 compatibility and Delete All coverage.
9. Tests added and exact command/results.
10. Build/lint results, including warnings.
11. Any unresolved issues or unverified behavior.
12. Manual physical-device QA checklist for the Infinix Hot 60 Pro.

Do not claim tests, builds, synchronization, notifications, backup behavior or device behavior passed unless they were actually run and verified. Distinguish static code inspection, automated test results and physical-device verification.

### Completion criteria

Phase 1 is complete only when:
- A user can create/manage subjects and record reliable study sessions.
- Active timer state survives process death and can recover safely after reboot.
- Daily totals are derived from completed focus sessions without double counting.
- Daily goals and Pomodoro settings persist.
- Pomodoro breaks are excluded from study totals and never auto-start.
- Study data is included in encrypted backup/restore and Delete All.
- Existing v4 user data survives migration.
- Required automated tests and build gates pass.
- No unrelated navigation, protection, security or brand regressions are introduced.
