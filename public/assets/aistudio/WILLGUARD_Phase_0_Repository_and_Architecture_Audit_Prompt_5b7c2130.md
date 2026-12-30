# WILLGUARD — PHASE 0
## Social Sentry Feature Integration: Repository & Architecture Audit

### Context

We are evaluating selected functionality visible in the supplied Social Sentry screenshots for possible integration into WILLGUARD.

The objective is to expand WILLGUARD thoughtfully without copying Social Sentry's brand, assets, wording, or exact interface. WILLGUARD must retain its own visual identity, product principles, and architecture.

The feature analysis and roadmap are available in the accompanying document:
`WILLGUARD_Social_Sentry_Feature_Analysis_and_Roadmap.md`

Read that document first. Treat it as the feature-analysis reference, not as authorization to implement every listed feature.

### Current product constraints — mandatory

WILLGUARD is:
- Local-first, account-free, and offline-capable.
- Free, with no subscription/payment system planned.
- Designed without Firebase, Google Sign-In, cloud database, mandatory network services, analytics, ads, or crash-reporting SDKs.
- Built around the existing Android/Jetpack Compose, Room, DataStore, and WorkManager architecture.
- Required to preserve existing user data and explicit Room migrations.
- Required to use the established WILLGUARD brand and design system.

Do not introduce a cloud backend, accounts, online community, subscription system, or paid dependency.

Do not rename the project, package, namespace, or existing Ember-named code broadly. Do not perform cosmetic refactors unrelated to this task.

### Your task: Phase 0 only

This is an inspection and planning task. **Do not modify source code, resources, Gradle files, manifests, database schemas, tests, workflows, or documentation in this phase.**

First, establish that you are operating in the correct project and repository.

#### 1. Repository and workspace verification

Report:
- Actual project root.
- Whether it is a Git repository.
- Current branch.
- `git status --short`.
- Whether there are uncommitted changes.
- Whether the working tree is clean.
- Latest commit hash and subject, if available.
- Whether the current project is connected to the expected GitHub repository.
- Whether the project files are in the intended WILLGUARD repository.

If Git metadata is missing, do not silently initialize a new repository or guess which directory is correct. Search the available workspace safely and report the exact issue. Do not make changes to repair it.

#### 2. Existing feature inventory

Inspect the actual source code and classify each item as:
- Implemented and verified in code.
- Partially implemented.
- UI-only / placeholder.
- Missing.
- Cannot determine from static inspection.

Inspect these areas:

**Study Mode**
- Subject creation, editing, archiving/deletion.
- Subject-wise timer.
- Start, pause, resume, stop.
- Session persistence and history.
- Daily study-time aggregation.
- Daily goal.
- Pomodoro focus, short-break, and long-break settings.
- Session completion notification/alarm.
- Study statistics, rewards, milestones.

**Calendar and syllabus**
- Date/calendar navigation.
- Daily task CRUD and completion.
- List/time views.
- Subject/chapter/topic hierarchy.
- Syllabus progress.
- Exam dates and deadlines.
- Revision planning.
- Linking actual study sessions to subjects/topics.

**Progress**
- Existing streak and milestone logic.
- Historical progress.
- Reward/badge logic.
- Study consistency calculations.

**Protection**
- Existing app/site blocking.
- Allowed-app configuration.
- Protection schedules.
- Study Mode integration.
- Mute-alert behavior.
- Pause-before-opening or equivalent.
- Existing Android VPN, Accessibility, WorkManager, and notification mechanisms.
- Actual enforcement versus UI claims.

**Backup and privacy**
- Whether all new or existing relevant data is included in encrypted manual backup/restore.
- Whether data remains local.
- Whether any current feature requires network access.
- Whether Delete All Local Data covers all relevant records and scheduled work.

#### 3. Architecture and data-flow map

Identify the actual files and responsibilities for:
- Compose screens and navigation.
- ViewModels/state holders.
- Room entities.
- DAOs.
- Repositories.
- DataStore preferences.
- Timer and elapsed-time logic.
- WorkManager workers and scheduling.
- Notifications and alarms.
- Backup/restore.
- Existing tests.

For every relevant existing feature, provide exact file paths and key classes/functions. Do not invent file paths or class names.

Explain how a study session currently flows from user interaction to persistence and then to daily/subject totals. If no such flow exists, state that clearly.

#### 4. Data model proposal — analysis only

Propose the minimum data model needed for Phase 1:
- Subjects.
- Study sessions.
- Timer/Pomodoro settings.
- Daily study goal.

Consider whether existing entities can be reused. Do not create duplicate sources of truth.

For each proposed field, explain why it is needed. Identify:
- Primary keys.
- Relationships and foreign-key behavior.
- Date/time representation.
- Indexes.
- Transaction requirements.
- Backup/export implications.
- Migration implications.

Do not implement the schema or migration.

#### 5. Timer reliability analysis

Evaluate how to implement a reliable study timer on Android:
- Do not rely on a continuously running coroutine or UI timer as the source of truth.
- Consider monotonic time for measuring an active interval and persisted timestamps for recovery.
- Explain behavior across navigation, process death, device reboot, wall-clock changes, and time-zone/date rollover.
- Explain how pause/resume/stop avoid double-counting.
- Explain how to prevent overlapping sessions or accidental duplicate starts.
- Explain how Pomodoro focus and break phases interact with subject tracking.
- Clarify whether background execution or a foreground service is actually necessary.

Do not implement anything.

#### 6. Android constraints and permissions

Identify the real Android requirements and limitations for:
- Notifications and Android 13+ notification permission.
- Exact alarms, if considered.
- WorkManager timing and Doze/OEM delays.
- Background timer behavior.
- Alarm sound and user settings.
- App blocking and Accessibility.
- VPN-based filtering.
- Reboot rescheduling.

Do not claim guaranteed enforcement where Android cannot guarantee it. Recommend the least-permission approach that can satisfy the feature.

#### 7. Phase 1 implementation plan

Create a small, ordered plan for Study Mode foundation only:

1. Subject management.
2. Subject-wise study timer.
3. Session persistence/history.
4. Daily study-time aggregation.
5. Daily goal.
6. Pomodoro presets and configurable focus/break durations.
7. Completion notification/alarm, if feasible without unnecessary permissions.
8. Basic study dashboard.

For each step provide:
- Exact files likely to be created or modified.
- Dependencies on earlier steps.
- Data changes.
- Tests required.
- Acceptance criteria.
- Risks and rollback considerations.

Prioritize reuse of existing code. Avoid introducing libraries unless necessary and justified.

### Required testing strategy

Propose unit and instrumentation tests for:
- Timer start/pause/resume/stop.
- Duplicate start prevention.
- Process recreation/recovery.
- Session persistence.
- Subject totals.
- Daily totals and date boundaries.
- Pomodoro transitions.
- Notification permission denied/granted.
- Backup/restore inclusion.
- Delete-all behavior.

Do not claim tests passed unless you actually execute them. In this phase, do not run builds or tests if doing so would alter generated tracked files or otherwise mutate the workspace. You may inspect existing test configuration and report what should be run in Phase 1.

### Required final report format

Return these sections:

1. **Executive verdict**
2. **Repository/workspace verification**
3. **Existing feature inventory** — table with status and evidence
4. **Architecture map** — exact file paths and responsibilities
5. **Current study-session data flow**
6. **Minimum Phase 1 data model proposal**
7. **Timer reliability design**
8. **Android constraints and permissions**
9. **Phase 1 implementation sequence**
10. **Test plan and acceptance criteria**
11. **Risks, unknowns, and decisions requiring approval**
12. **Exact files expected to change in Phase 1**

### Execution rules

- Phase 0 is read-only. No code changes.
- Do not claim implementation or testing that did not occur.
- Do not invent source files, APIs, current behavior, or test results.
- Distinguish observed code facts from recommendations and assumptions.
- Cite exact file paths and relevant class/function names for every significant finding.
- If the workspace/repository cannot be verified, stop and report the blocker instead of proceeding against an uncertain copy.
- Do not start Phase 1 until I review and approve the Phase 0 report.

**Start by verifying the repository root and Git status. Then inspect the codebase and produce the report.**
