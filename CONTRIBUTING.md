# Contributing to NEXA

This guide covers setting up the project, the branch and commit conventions, the Compose and layering rules every change follows, how tests are written, and the checks a change must pass before it is merged. Read [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) first; it explains where code goes. Visual rules are in [docs/DESIGN_SYSTEM.md](docs/DESIGN_SYSTEM.md).

## Setup

1. Install a JDK. Gradle runs its daemon on JDK 21 (`gradle/gradle-daemon-jvm.properties`) and downloads one if none is installed.
2. Install the Android SDK with platform 37.1 (the project compiles against `release(37) { minorApiLevel = 1 }`).
3. Clone and build:

   ```bash
   git clone https://github.com/Tasima/NEXA-offline-messenger.git
   cd NEXA-offline-messenger
   ./gradlew :app:assembleDebug
   ```

   On Windows use `gradlew.bat` with the same arguments (`.\gradlew.bat` in PowerShell, which doesn't run commands from the current folder without `.\`). Git Bash runs the commands in this guide as written.
4. To try messaging you need two or more phones with Google Play services. Unit tests, instrumented tests and screen work need no second phone.

All library versions are in `gradle/libs.versions.toml`. Add new dependencies there, never as literal coordinates in `app/build.gradle.kts`.

## Branches and commits

- Branch from `master`. Name branches by kind and topic, for example `feature/relay-queue-filter`, `fix/mesh-restart-timeout`, `docs/architecture`.
- Keep one topic per branch and commit early: each commit should build and pass the tests.
- Commit messages start with an imperative subject line that says what the change does ("Drop deep links that arrive while signed out"), under about 70 characters and without a type prefix. Leave a blank line, then a short body that says why.
- Before every commit run `git status` and make sure no build output, `.kotlin/` session files, `local.properties` or IDE files are staged.
- Never put real device IDs, names or message text in commits, test data or screenshots.

## Layering rules

The full table is in [ARCHITECTURE.md](docs/ARCHITECTURE.md#layers-and-dependency-rules). In short:

- `feature/` is UI only. It talks to the rest of the app through the domain interfaces in `core/domain/repository/`, reached through `LocalFeatureDependencies`. It never imports `data/`, `shell/`, `service/`, `NexaApp` or `AppModule`.
- `core/domain/` holds plain Kotlin models, interfaces and pure rules, with no Android UI or Play Services types.
- `data/` implements the domain interfaces and never imports `feature/`, `shell/`, `service/`, `di/` or `NexaApp`.
- `core/designsystem/` never imports `core/domain/`.
- New dependencies are wired in `di/AppModule.kt` and exposed through `FeatureDependencies` (and `FakeFeatureDependencies` for tests).
- Don't add new imports between feature folders. If two features need the same piece, move it to `core/ui/` or `core/designsystem/`.
- Every Kotlin file stays at or under 400 lines. A few legacy data-layer files are larger (see [ARCHITECTURE.md](docs/ARCHITECTURE.md#known-limitations)); don't grow them, split them.

## Compose conventions

### Screens and ViewModels

Each screen has a Route, a Screen, a ViewModel and a UiState file; [ARCHITECTURE.md](docs/ARCHITECTURE.md#viewmodel-convention) describes the convention. The rules:

- The `XxxScreen` composable is stateless: UI state in, an `onAction` lambda out. Only the `XxxRoute` touches the ViewModel, lifecycle and navigation.
- UI state is an `@Immutable` data class of UI models, exposed as a `StateFlow` with `stateIn(..., SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ...)`.
- Input is one `onAction(XxxAction)` with a `sealed interface`. One-shot events go through a `Channel` and are collected with `ObserveAsEvents`.
- ViewModels never hold a `Context`. Text in state is `UiText`.
- Every public composable takes `modifier: Modifier = Modifier` as its first optional parameter.

### Previews

- Every Screen and every design-system component has a preview annotated with `@NexaPreviews`, which renders it on a Pixel 7, at font scale 1.5 and 2.0, and in Arabic (right to left). When previews would push the Screen file past 400 lines, put them in an `XxxPreviews.kt` next to it (as `ChatPreviews.kt` does).
- Wrap preview content in `NexaPreviewMatrix` to see it in both the Standard and Ghost themes with Reduce motion on.
- Check the font scale 2.0 and RTL previews before you open a pull request: text must wrap, not clip, and directional icons must mirror.

### Strings

- Every user-visible string is a resource; no literals in composables or ViewModels.
- Strings live in `app/src/main/res/values/strings_<feature>.xml` (for example `strings_chat.xml`) and their names start with the feature prefix (`chat_`, `nearby_`, `peer_`, `settings_`, `safety_`, `identity_`, `onboarding_`, `control_`, `relay_`, `delivery_`, `status_`, `shell_`, and so on). Shared strings use `common_`.
- Counts use `plurals.xml`, never string concatenation.
- Copy says only what the app really does. A feature that isn't built is labelled with the `NotAvailable` components, not hidden behind a button that does nothing.

### Icons

- Icons are Material Symbols Rounded vector drawables in `app/src/main/res/drawable/` named `ic_sym_<name>.xml` (white fill, no `android:tint`), registered in `NexaIcons` and drawn with `NexaIcon`.
- Directional icons (back arrow, chevron, send, log out) set `android:autoMirrored="true"`.
- Never add `material-icons-extended`. See [DESIGN_SYSTEM.md](docs/DESIGN_SYSTEM.md#icons) for how to add an icon.

### Tokens and components

- Colours, type, shapes, spacing and motion come only from `core/designsystem/` (`NexaTheme.colors`, `MaterialTheme.typography`, `NexaTheme.textStyles`, `MaterialTheme.shapes`, `NexaTheme.dimens`, `NexaTheme.motion`). No hex colours or font sizes in feature code. New feature code takes spacing from `NexaTheme.dimens` (`spaceXs` to `spaceXxl`); many existing screens still use `dp` literals, and moving them to the tokens when you touch a screen is welcome.
- Use the shared components (`NexaButton`, `NexaTextField`, `NexaModalBottomSheet`, `NexaConfirmDialog`, `SettingsRow` and the others in [DESIGN_SYSTEM.md](docs/DESIGN_SYSTEM.md#components)) instead of raw Material 3 ones where one exists.
- Touch targets are at least 48 dp, and animations respect `NexaTheme.motion.reduced`.

## Testing rules

- **Every change to behaviour comes with a test, and the test must fail on the old code.** Run it against the code before your change, or reason it through in the pull request, to prove it tests the change.
- **Use fakes, not mocks.** There is no mocking library. Use `FakeFeatureDependencies` (`app/src/test/java/com/asylo/nexa/testing/`) and the per-area fakes next to the tests (`ChatFakes`, `NearbyFakes`, `IdentityFakes`, `OnboardingFakes`, `TrustFakes`, `ShellFakes`, `SessionFakes`, `MessagingFakes`, `FakeIdentity`). Extend a fake when an interface grows.
- **Pure logic** (mappers, rules, ViewModels) is tested with plain JUnit 4 and `kotlinx-coroutines-test` (`runTest`, a test dispatcher set as Main).
- **Screens and anything needing Android** run under Robolectric with `@RunWith(AndroidJUnit4::class)` and `@Config(sdk = [36])`. Screen tests use `createComposeRule()` and usually a phone-sized qualifier, `@Config(sdk = [36], qualifiers = "w411dp-h891dp")`.
- **Never load libsodium in a JVM test.** `NexaApp` and `AppModule` load it, so a Robolectric test that needs a `Context` uses `@Config(sdk = [36], application = Application::class)`, and crypto code is tested through its seams (`SodiumPrimitives`, `OutboundTransport`, `ConversationStore`, the `IdentityRepository` fakes). The real libsodium bytes are pinned by the instrumented `SodiumCompatibilityTest`.
- **No IDs in logs.** No device, peer, endpoint, group or account ID, no name and no message text in a log call or an exception message. Data-layer classes log through `DataLog`. `IdentityFreeLogsTest` and `NearbyServiceLoggingTest` fail the build if this slips.
- **Contracts are pinned.** Changing the manifest, backup rules, database, preference files or wire formats breaks `ManifestContractTest` and the data tests on purpose; see the contracts in [ARCHITECTURE.md](docs/ARCHITECTURE.md#contracts) before touching any of them.
- Tests mirror the main package tree under `app/src/test/java/com/asylo/nexa/`.

## Running the checks

The gate every change must pass:

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
./gradlew :app:assembleRelease
```

Lint runs without a baseline. It must report no errors and no warnings; fix a warning in code. That includes `Aligned16KB`: every native library must stay 16 KB aligned, so check a new native dependency before adding it. Don't add a baseline; a `tools:ignore` or `@Suppress` needs a comment saying why (like the `MissingClass` on the `WakeUpService` the manifest removes). `GradleDependency`, `NewerVersionAvailable`, `AndroidGradlePluginVersion` and `OldTargetApi` are turned off in the `lint` block of `app/build.gradle.kts`, because the versions and targetSdk 36 are pinned on purpose; upgrading them is its own tested change.

On a machine with little memory, add:

```bash
-Dorg.gradle.jvmargs="-Xmx2g -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8" -Pkotlin.compiler.execution.strategy=in-process
```

In PowerShell, quote each property whole, or PowerShell splits it at the first dot:

```powershell
"-Dorg.gradle.jvmargs=-Xmx2g -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8" "-Pkotlin.compiler.execution.strategy=in-process"
```

Run a single test class while you work:

```bash
./gradlew :app:testDebugUnitTest --tests "com.asylo.nexa.feature.chat.ChatViewModelTest"
```

Results are in Gradle's HTML report under `app/build/reports/tests/` and, one line per test, in `app/build/reports/tests/unit-test-details.txt`.

### Instrumented tests

Changes to screens, navigation or the shell also run the instrumented tests in `app/src/androidTest/` on a connected phone or emulator:

```bash
./gradlew :app:connectedDebugAndroidTest
```

- They use the Compose test rule with `ActivityScenario`, never Espresso directly, and find nodes by the test tags already in main code and by strings read from `R.string`, never by hard-coded copy.
- Shared helpers are in `DeviceTestSupport.kt`: signing in and out through `AppModule.sessionRepository`, waits with a 60 s ceiling (no sleeps), and reading `FLAG_SECURE` and the pending deep link.
- `GhostEndToEndTest` and `DeepLinkTest` sign out before and after each test and create or resume a Ghost account, so use a test device or emulator. `LauncherSmokeTest` changes nothing.
- Nothing asserts on the mesh or Nearby, which emulators can't run.

Mesh behaviour (discovery, connections, relaying) can only be checked by hand on two or more phones; describe what you tried in the pull request.

## Pull requests

- Open the pull request against `master` with a description of what changed, why, and how you tested it, including screenshots at font scale 2.0 and in RTL for UI changes.
- Update the docs in the same pull request when you change architecture, contracts, tokens or components.
- Keep the README's "Not in NEXA" list and the in-app copy honest: if a feature lands or goes, change both.

## Licence

By contributing you agree that your contributions are licensed under the Apache License 2.0, the licence of the project ([LICENSE](LICENSE)).
