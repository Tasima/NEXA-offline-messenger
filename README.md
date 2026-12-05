# NEXA

NEXA is an Android messenger that works without the internet. Phones running NEXA find each other over Bluetooth and Wi-Fi with Google Nearby Connections and exchange text messages directly. When the recipient is out of range, other NEXA phones nearby carry the message for up to an hour and pass it on (store and forward). There is no server: accounts, contacts and messages exist only on the phone.

NEXA is a research-grade app. Read [Privacy and security](#privacy-and-security) before relying on it.

## Contents

- [Features](#features)
- [Not in NEXA](#not-in-nexa)
- [Requirements](#requirements)
- [Build and run](#build-and-run)
- [Checks before a merge](#checks-before-a-merge)
- [Testing](#testing)
- [Project structure](#project-structure)
- [Privacy and security](#privacy-and-security)
- [Documentation](#documentation)
- [Licence](#licence)

## Features

- **Two kinds of local account.** A Standard account has a username and password stored on the phone; passwords can't be recovered because there is no server. A Ghost account has a generated `ghost-` name, no password and no profile; its credentials are kept in an encrypted vault on the phone.
- **Nearby mesh.** NEXA advertises and discovers nearby NEXA phones, connects to them and shows who is in range. The Control panel pauses advertising or discovery and restarts the mesh.
- **One-to-one text chat.** Messages go straight to a connected recipient, or are relayed by other NEXA phones for up to one hour and twelve hops.
- **Honest delivery states.** Each sent message shows Sending, Queued, Forwarded, Sent directly, Expired or Not sent, or Status unavailable after a restart; a queued message also shows a ring for the time left in its relay window. There are no read or delivery receipts.
- **Relay queue.** A list of your own messages waiting to be relayed, plus a count of messages your phone carries for others.
- **Contacts and trust.** Share or scan a QR code with your device ID to connect. Trust a contact by comparing security codes in person. Block a device to stop sending to it and relaying through it.
- **Message security.** Open mode (the default) sends plain text. Trusted-only mode encrypts messages with libsodium and sends only to contacts you verified.
- **Screen security.** Block screenshots and the Recents preview; always on for Ghost.
- **Panic sign-out.** A press-and-hold action in Safety that stops the radios and the background service, signs you out and turns off automatic sign-in. It does not erase messages.
- **Accessibility.** Screen-reader labels, large-font and right-to-left layouts, and a Reduce motion setting.

## Not in NEXA

These are not built. Some appear in the app as "Soon" or "Not available" so nobody mistakes them for working features:

- group chats (the Groups screen is a placeholder)
- attachments: photos, files
- voice messages and calls
- Tor or any internet transport
- disappearing messages
- notifications for new messages (the only notification is the relay's ongoing one)
- app lock, duress PIN and full wipe
- any server, cloud backup, sync or multi-device account
- relay windows other than one hour

## Requirements

| What | Version |
|---|---|
| JDK | 21 for the Gradle daemon (`gradle/gradle-daemon-jvm.properties`; Gradle downloads it if missing) |
| Gradle | 9.6.0 through the wrapper |
| Android Gradle Plugin | 9.5.3, with its built-in Kotlin (2.2.21) |
| Android SDK | compileSdk 37.1 (`release(37) { minorApiLevel = 1 }`), targetSdk 36, minSdk 24 |
| Java target | 17 |
| Phones | Two or more Android 7.0+ phones with Google Play services to try messaging |

The current version is 2.0 (`versionCode` 2); About shows it as "NEXA 2.0 (2)". Before publishing it on Google Play, read the 16 KB page-size limitation in [Known limitations](docs/ARCHITECTURE.md#known-limitations): its x86_64 libsodium-jni library is not 16 KB aligned.

The UI is Jetpack Compose with Material 3 (Compose BOM 2026.12.00) and Navigation 3. Library versions live in `gradle/libs.versions.toml`.

## Build and run

```bash
git clone https://github.com/Tasima/NEXA-offline-messenger.git
cd NEXA-offline-messenger
./gradlew :app:assembleDebug          # cmd.exe: gradlew.bat; PowerShell: .\gradlew.bat
./gradlew :app:installDebug           # install on a connected phone
```

Or open the folder in an Android Studio version that supports AGP 9.5 and run the `app` configuration.

`./gradlew :app:assembleRelease` builds an unsigned, unminified release APK; signing is up to you.

On first launch NEXA asks for:

- **Nearby devices**: Bluetooth scan, connect and advertise (Android 12+), Nearby Wi-Fi devices (Android 13+) and location. These are needed for the mesh.
- **Camera**: only to scan QR codes.
- **Notifications** (Android 13+): only for the relay's ongoing notification.

## Checks before a merge

Every change must pass the gate:

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
./gradlew :app:assembleRelease
```

On a machine with little memory, add these flags to any Gradle command:

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug \
  -Dorg.gradle.jvmargs="-Xmx2g -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8" \
  -Pkotlin.compiler.execution.strategy=in-process
```

The same in PowerShell, on one line with each property quoted:

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug "-Dorg.gradle.jvmargs=-Xmx2g -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8" "-Pkotlin.compiler.execution.strategy=in-process"
```

Lint runs without a baseline and must report no errors. The version checks `GradleDependency`, `NewerVersionAvailable`, `AndroidGradlePluginVersion` and `OldTargetApi` are turned off in `app/build.gradle.kts` because the toolchain, the libraries and targetSdk 36 are pinned on purpose. The one expected warning is `Aligned16KB` for libsodium-jni (see [Known limitations](docs/ARCHITECTURE.md#known-limitations)); any other warning is fixed in code.

Changes to screens or the shell also run the instrumented tests (below). See [CONTRIBUTING.md](CONTRIBUTING.md) for the rest of the rules.

## Testing

- **Unit tests** (`app/src/test/`) run on the JVM: plain JUnit 4 with coroutine test dispatchers for ViewModels and rules, and Robolectric with the Compose test rule for screens. They use hand-written fakes, never a mocking library, and never load libsodium.

  ```bash
  ./gradlew :app:testDebugUnitTest
  ```

  Besides Gradle's HTML report, a plain-text summary of every test is written to `app/build/reports/tests/unit-test-details.txt`.

- **Instrumented tests** (`app/src/androidTest/`) run on a connected phone or emulator:

  ```bash
  ./gradlew :app:connectedDebugAndroidTest
  ```

  They check the installed launcher alias, a full Ghost sign-in and sign-out through the real UI and libsodium (including screen security), and notification deep links: dropped while signed out, applied when signed in, and ignored when forged. They sign the app out and create or resume a Ghost account, so run them on a test device or emulator, not a phone whose NEXA data you need.

- **The mesh itself** (discovery, connections, relaying) needs real phones; emulators can't stand in for Nearby Connections.

## Project structure

```
app/src/main/java/com/asylo/nexa/
├── MainActivity.kt, NexaApp.kt   the single Activity and the Application
├── shell/      session gate, navigation graphs, tabs, status bar, mesh controller
├── feature/    one folder per screen group (UI only)
├── core/       domain models and interfaces, navigation keys, design system, shared UI
├── data/       database, crypto, Nearby transport, DTN relay, messaging, session
├── di/         manual dependency wiring (AppModule)
└── service/    the foreground service that keeps the relay running
```

[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) has the full tree, the dependency rules and the storage and wire contracts.

## Privacy and security

What NEXA does:

- No servers and no analytics. Nothing leaves the phone except over Nearby Connections to other NEXA phones.
- Trusted-only mode encrypts message content with libsodium secretbox, using a key derived from both phones' key pairs, and refuses to send to anyone you haven't verified by comparing codes.
- The Ghost vault and the key store use Android Keystore-backed EncryptedSharedPreferences. (If that can't be created, the key store falls back to plain app-private preferences; the Ghost vault has no fallback.)
- NEXA data is left out of Android cloud backup and device-to-device transfer.
- Logs never contain device, peer or account IDs, names or message text.

What it does not do (About, "How NEXA protects you", covers all but the advertised name and the unencrypted database):

- Open mode, the default, sends plain text that every relaying phone can read.
- There is no forward secrecy: if a phone's key leaks, its past Trusted-only messages can be read.
- One key pair per phone is shared by every account on it, Ghost included; a Ghost account has the same device ID, QR code and fingerprint as the phone's other accounts.
- Incoming messages aren't authenticated, so another device can pretend to be a contact.
- Relaying phones see which devices talk to each other and when.
- While NEXA advertises, nearby phones see your device ID and your display name (your profile name or username; for Ghost, its `ghost-` name).
- Messages are stored unencrypted in the app's private database and stay there after sign-out.
- There are no delivery receipts.

## Documentation

| Document | Contents |
|---|---|
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Package tree, layers, navigation, DI, mesh, messaging, session, contracts, known limitations |
| [docs/DESIGN_SYSTEM.md](docs/DESIGN_SYSTEM.md) | Colour, type, shape and motion tokens, components, icons, accessibility, Ghost theming, spec deviations |
| [docs/design-patterns-used.md](docs/design-patterns-used.md) | The patterns the code uses, with file pointers |
| [CONTRIBUTING.md](CONTRIBUTING.md) | Setup, conventions, testing rules and the merge gate |

## Licence

NEXA is licensed under the Apache License 2.0; see [LICENSE](LICENSE). The libraries and icons it ships with are listed in the app under About, Open-source licences, with copyright notices and licence texts where the app can ship them (the Android SDK terms that cover Play services are linked, not included). One of them, libsodium-jni, declares GPL-3.0 in its POM and project licence; see [Known limitations](docs/ARCHITECTURE.md#known-limitations).
