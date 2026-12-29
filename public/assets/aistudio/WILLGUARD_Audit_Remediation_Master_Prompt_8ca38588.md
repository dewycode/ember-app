# WILLGUARD --- Audit Remediation & Release Readiness Master Prompt

## Role

Act as a senior Android engineer, application security engineer, QA
lead, and release engineer. Work directly in the existing WILLGUARD
repository.

Your task is to turn the current audited codebase into a reliable
release candidate by verifying and fixing the audit findings below. This
is an implementation task, not a redesign or a rewrite.

## 1. Product constraints --- do not violate

WILLGUARD is a free, account-free, local-first Android app.

-   Room is the primary structured-data store; DataStore stores
    preferences/security metadata.
-   No Firebase, Google Sign-In, cloud database, analytics, advertising,
    or crash-reporting SDK.
-   No account creation or mandatory network connection.
-   Backups are explicit, user-controlled, encrypted `.wgb` files. Do
    not introduce automatic cloud backup.
-   Preserve existing user data, database migrations,
    package/application identity, approved brand assets, navigation, and
    working features.
-   Do not rename the package or perform broad cleanup unless necessary
    and explicitly justified.
-   Do not invent capabilities. Protection features must accurately
    describe what Android and the implementation actually support.
-   Keep the existing Harbor Blue / Midnight Navy visual identity. This
    is not a visual redesign task.

## 2. Repository-first verification

Before editing:

1.  Inspect the current branch, working tree, recent commits, project
    structure, Gradle configuration, manifest, database
    schema/migrations, backup implementation, and relevant
    screens/ViewModels/repositories.
2.  Read the existing Phase 2 and Phase 3 implementation, if present. Do
    not assume they are complete because the final audit says the
    features exist.
3.  Re-run the relevant baseline build, tests, and lint. Record exact
    commands and results.
4.  Check whether each audit finding still exists in the current code.
    The audit may describe an earlier commit.
5.  Create a concise findings table:
    `Finding | Reproduced? | Current evidence | Planned action`.
6.  Do not overwrite unrelated user changes. If the working tree
    contains uncommitted work, preserve it.

Do not make changes based only on the audit's wording. Inspect the
actual implementation and confirm the root cause first.

## 3. Priority 1 --- fix high-risk functional defects

### A. PIN and settings lock

Audit finding: `saveLocalPin()` may save a PIN without enabling
`inAppSettingsLock`, while also silently enabling
`biometricLockEnabled`.

Required: - Trace the complete PIN creation, update, verification,
lock-policy, and settings-lock flow. - Ensure creating a PIN activates
only the lock behavior that the UI explicitly promises. - Do not
silently enable biometric unlock. - Keep biometric capability separate
from device credential capability. - Ensure users are not told that
settings are locked unless the lock is actually enforced. - Add tests
proving the expected lock state immediately after PIN creation, after
app restart, and after PIN removal/change. - Check recovery and failure
paths so a failed save cannot leave contradictory security state.

### B. Biometric/device credential accuracy

Audit finding: biometric status may treat a device PIN/pattern as
biometric hardware.

Required: - Probe biometric availability separately from device
credential availability. - Use accurate labels for each capability. -
Show unavailable/unsupported states honestly. - Do not display
"Biometric active" or equivalent when only device credentials are
available. - Test supported, unavailable, unenrolled, and
device-credential-only states where testable.

### C. Journal schedule reminders

Audit finding: reminder choices may be stored and displayed without any
notification being scheduled.

Required: - Trace the complete schedule/reminder UI and data model. -
Either implement reliable reminder scheduling using the appropriate
Android-supported mechanism, or remove/disable the reminder controls
until they work. - Handle notification permission denial, reboot, edits,
deletion, time changes, and duplicate scheduling. - Do not promise exact
delivery unless exact-alarm access and Android policy permit it. - Add
tests for scheduling, rescheduling, cancellation, and permission-denied
behavior. - Prefer a simple, reliable implementation over unnecessary
background complexity.

### D. Accountability notification lint error

Audit finding: `:app:lintDebug` reports a `MissingPermission` error in
`AccountabilityNotifier.kt`.

Required: - Put the permission check at the actual notification-posting
boundary, not only at callers. - Handle permission revocation safely. -
Add focused tests where feasible. - Do not suppress the lint issue
unless there is a documented, technically valid reason.

## 4. Priority 2 --- data integrity and privacy

### A. Streak reset and Room consistency

Audit findings: - `resetStreak()` may write the streak run and profile
separately. - `trackedClean` may not be updated when a reset occurs. -
Other read-modify-write operations may race.

Required: - Make the reset operation atomic with Room
`withTransaction`. - Update the relevant daily tracking state
consistently with the intended calendar semantics. - Verify that the
Journey reset marker reflects actual persisted state. - Review
`toggleHabit()` and other identified read-modify-write operations. Add
transactions where concurrent updates could cause lost data. - Add tests
for successful reset, repeated reset, failure/rollback, and calendar
marker state. - Do not invent a historical reset record or modify
unrelated days.

### B. Decryption failure behavior

Audit finding: Keystore decryption failure may return an empty string,
making encrypted content appear blank and risking destructive overwrite.

Required: - Never silently convert an authentication/decryption failure
into valid empty user content. - Surface a recoverable error state that
prevents accidental overwrite. - Preserve the original ciphertext until
the user has chosen a safe recovery action. - Handle legacy plaintext
rows explicitly and safely. - Do not log plaintext, keys, PINs, journal
content, or backup passwords. - Add tests for invalidated/missing keys,
corrupted ciphertext, valid empty values, and legacy data.

### C. Backup/restore security review

Inspect the actual Phase 2 implementation and verify: - Password-based
key derivation and AES-GCM authenticated encryption. - Random salt and
nonce generation. - Header/version authentication as AAD. - Bounds
checks before allocation/parsing. - Full validation before database
modification. - Atomic restore transaction and preservation of existing
data on failure. - Cross-install portability without relying on an
Android Keystore key. - Correct re-encryption using the destination
installation's field-encryption key. - No plaintext temporary backup
files. - Passwords and derived key material are cleared as far as
practical.

The audit reports PBKDF2-SHA256 at 210,000 iterations and a legacy API
24--25 fallback. Do not blindly increase iterations. Benchmark
representative low-end devices/API levels first, document the trade-off,
and maintain a versioned format that can evolve without breaking
existing backups. Do not make old valid backups unreadable.

Review the minimum backup-password policy. Provide a clear
strength/length explanation without claiming that length alone
guarantees security.

### D. DNS disclosure

The audit reports that the optional DNS VPN forwards DNS using plaintext
UDP/TCP port 53.

Required: - Verify this behavior in code. - Make the user-facing
disclosure accurately explain the transport and its privacy
implications. - Distinguish Android Private DNS (system-managed
encrypted DNS when configured with a compatible provider) from
WILLGUARD's optional VPN-based DNS forwarding. - Do not describe the VPN
path as encrypted if it is not. - Do not silently change the user's
system DNS or provider. - Do not add DoT/DoH as a rushed feature. Treat
it as a separate engineering decision if needed.

### E. Delete-all and backup policy

-   Confirm the user-facing Delete All operation clears every relevant
    Room table, DataStore, notification, scheduled work item, runtime
    cache, and VPN/service state.
-   Ensure there is one authoritative wipe path. Remove or safely
    delegate incomplete duplicate deletion methods.
-   Verify Android cloud backup and device-transfer exclusions remain
    consistent with the local-only promise.
-   Preserve explicit, user-controlled encrypted export/restore.
-   Ensure the privacy explanation matches actual behavior.

## 5. Priority 3 --- Android lifecycle and reliability

Review and fix, where confirmed:

-   Unregister `NetworkCallback` when its owner is destroyed.
-   Correct `resolveActivity()` visibility checks on Android 11+ using
    targeted `<queries>` only where necessary, or remove unnecessary
    pre-checks.
-   Ensure WorkManager jobs and notifications handle reboot, permission
    denial, and app updates safely.
-   Review VPN service lifecycle, socket protection, foreground-service
    requirements, and stop behavior.
-   Avoid main-thread database or expensive work.
-   Check lifecycle-aware collection and state restoration when
    returning from Android Settings.
-   Do not claim live VPN, Accessibility, Usage Access, Device Admin, or
    biometric functionality is verified by JVM tests.

## 6. Protection feature honesty

Audit each feature against its actual implementation and Android
platform limits:

-   Protection modes: ensure the UI copy matches enforced behavior. In
    particular, do not promise a standalone Strict-mode
    cooldown/reflection gate unless it is genuinely enforced.
-   App and website blocking: distinguish app detection, app pausing,
    browser URL detection, and actual website blocking. Never claim all
    websites are blocked if only supported browser address bars are
    inspected.
-   Keyword Shield and Telegram Search: describe them as best-effort
    where accessibility structure can vary by app/browser version.
-   Digital Wellbeing: identify it as Android system functionality if
    WILLGUARD only opens system settings.
-   Private DNS: identify it as Android system configuration, not a DNS
    provider controlled by WILLGUARD.
-   Friend Mode, AI Mentor, Community, or other unavailable features
    must remain clearly unavailable. Do not create fake functionality to
    make screens look complete.

## 7. Tests, lint, CI, and release configuration

Required automated gates: - `:app:testDebugUnitTest` -
`:app:lintDebug` - `:app:compileReleaseKotlin` - `:app:assembleDebug`

Update GitHub Actions to run the appropriate test, lint, and build
gates. Ensure failures fail the workflow and reports/artifacts are
uploaded even when a prior step fails, where appropriate.

Add focused regression tests for the defects fixed in this task. Do not
inflate test counts with meaningless tests.

Release configuration: - Inspect release signing and R8 configuration. -
Never commit keystores, passwords, signing keys, or secrets. - Configure
release signing through documented local/CI secrets only when the
required credentials are available. - Enable minification/resource
shrinking only after checking required keep rules and testing the
release build. - If signing credentials are unavailable, report release
signing as blocked; do not fabricate a keystore or claim a Play-ready
artifact. - Verify the release artifact type and signing configuration.
A debug APK is not a Play Store release.

## 8. Cleanup --- only after functional fixes

Perform only safe, evidence-based cleanup: - Remove unused Firebase
configuration/resources and obsolete Firebase repository artifacts if
confirmed unused. - Do not remove files merely because their names
contain "Firebase"; check references and build behavior first. - Avoid
broad package/namespace/database/DataStore renaming. - Fix compiler
warnings and non-blocking lint warnings only when low-risk and not
distracting from higher-priority fixes. - Enable Room schema export and
migration tests if this can be done without destabilizing existing
migrations.

## 9. Device verification plan

The current environment may not have an emulator or physical device. Be
explicit.

Provide a concise manual test plan for a real Android device covering: -
First launch, onboarding completion, app restart, and upgrade
behavior. - PIN creation, settings lock, unlock, and PIN removal. -
Biometric-only and device-credential-only cases where available. -
Notification permission granted/denied and reminder delivery. - Usage
Access, overlay permission, Accessibility, and return-from-Settings
flows. - Private DNS setup and status accuracy. - VPN consent,
start/stop, network changes, and DNS behavior if the optional VPN is
retained. - Journal encryption, Keystore invalidation recovery, and
prevention of destructive overwrite. - Encrypted backup export,
fresh-install restore, wrong password, corrupted file, and existing-data
preservation. - Delete All Local Data. - Small-screen layout,
keyboard/IME behavior, navigation insets, startup, battery, and memory
checks.

Mark every device-only test as `NOT VERIFIED` until actually performed.

## 10. Execution rules

-   Implement in small, coherent changes.
-   Preserve working functionality and existing migrations.
-   Do not rewrite the application or redesign screens.
-   Do not add dependencies unless essential and justified.
-   Do not change product strategy or introduce accounts/cloud services.
-   After each logical group, run relevant tests.
-   Inspect the final diff for unrelated changes, accidental secrets,
    generated files, and data-loss risks.
-   Do not claim success based on code inspection alone when
    runtime/device verification is required.

## 11. Final report format

At completion, provide:

1.  **Executive verdict:** READY FOR DEVICE QA / READY AFTER FIXES / NOT
    READY.
2.  **Verified audit findings:** fixed, not reproduced, deferred, or
    still failing, with file paths and concise evidence.
3.  **Changes made:** grouped by functional area.
4.  **Tests:** exact commands, pass/fail counts, and build artifacts.
5.  **Security and data integrity:** backup/restore, encryption, wipe,
    DNS disclosure, and migration findings.
6.  **Remaining risks:** severity-ranked, with reasons.
7.  **Device QA checklist:** each item marked PASS / FAIL / NOT
    VERIFIED.
8.  **Release blockers:** signing, R8, Play policy materials, or any
    other unresolved requirement.
9.  **Git status:** changed files and whether changes are
    committed/pushed. Never claim GitHub Actions ran unless it actually
    ran.

Do not report a category as PASS if it has only been inspected but not
tested. Use `NOT VERIFIED` for unavailable hardware checks. Clearly
distinguish code-complete, automated-test-verified, and
real-device-verified work.

## 12. Initial response before implementation

Before making changes, report: - Current branch and working-tree
status. - Baseline test/lint/build results. - Whether Phase 2 and Phase
3 implementations are present and what evidence confirms this. - Which
audit findings are reproduced in the current repository. - Any findings
that require a product decision rather than a code fix.

Then proceed with the verified, prioritized remediation. Do not stop
after merely rewriting the audit.
