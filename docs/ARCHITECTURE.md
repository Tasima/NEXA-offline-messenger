# NEXA architecture

This guide covers how the app is built: where code lives, which way dependencies point, how the single Activity, navigation, the mesh and messaging work, and which values must never change. The visual layer is covered in [DESIGN_SYSTEM.md](DESIGN_SYSTEM.md), and the patterns behind the code in [design-patterns-used.md](design-patterns-used.md).

NEXA is one Gradle module, `:app`. All Kotlin lives under the package `com.asylo.nexa` (the Gradle `namespace`). The installed `applicationId` is still `com.example.nexausingnearby`, so data and keys from older installs survive an upgrade. The UI is Jetpack Compose (Material 3 Expressive) in a single Activity with Navigation 3. Dependencies are wired by hand in `di/AppModule.kt`; there is no DI framework.

Paths below are relative to `app/src/main/java/com/asylo/nexa/` unless they start with `app/`.

## Goals and non-goals

Goals:

- Text messaging between nearby phones with no internet and no server.
- Store and forward: other NEXA phones carry a message when the recipient is out of range.
- Encryption for contacts the user verified in person, as an explicit choice.
- A UI that never claims more than the app does (delivery, encryption, anonymity).

Non-goals:

- Servers, cloud sync, cloud backup or server-side delivery guarantees.
- Accounts that roam between devices, or contact discovery over the internet.

## Package tree

```
com/asylo/nexa/
├── NexaApp.kt                 Application: loads libsodium, builds the session, core start-up, radios
├── MainActivity.kt            The only Activity: splash, edge-to-edge, deep links, setContent
├── di/
│   ├── AppModule.kt           Manual DI: lazy singletons; implements FeatureDependencies
│   └── FeatureDependencies.kt Domain-typed getters + LocalFeatureDependencies
├── shell/                     App shell: session gate, graphs, navigation state, mesh controller
│   ├── NexaRoot.kt            Picks the graph and theme from the session
│   ├── AuthGateViewModel.kt   Session restore, pending deep link, per-user ViewModelStore
│   ├── OnboardingGraph.kt     Signed-out NavDisplay (Welcome, sign-in, Ghost setup, About)
│   ├── MainGraph.kt           Signed-in scaffold: tabs, status bar, NavDisplay, shell effects
│   ├── NavigationState.kt     Per-tab back stacks and the Navigator
│   ├── MainEntryProvider.kt   Route -> screen mapping for the main graph
│   ├── NavTransitions.kt      Transitions and RouteMetadata
│   ├── SessionViewModelStoreOwner.kt
│   ├── DeepLinkHandler.kt     Notification intents -> NotificationRoute -> pending deep link
│   ├── ShellEffects.kt        MeshAutoStart
│   ├── ShellNoticeHost.kt / ShellNoticeViewModel.kt   One-time notices after sign-in
│   ├── StatusBarViewModel.kt / StatusBarMapper.kt     Global status bar state
│   ├── NexaMeshController.kt  MeshController implementation (state machine)
│   ├── NexaAppMeshHost.kt     MeshHost backed by NexaApp
│   └── ShellDependencies.kt
├── service/
│   ├── NexaMessagingService.kt          Foreground service (dataSync) that keeps the relay alive
│   ├── ForegroundNotification.kt        Notification content (Standard vs neutral)
│   └── ForegroundNotificationPoster.kt  When to post, repost or never post
├── core/
│   ├── domain/
│   │   ├── model/             Plain models: SessionState, MeshStatus, DeliveryState, PeerProfile, ...
│   │   ├── repository/        Interfaces the data layer and the shell implement
│   │   └── util/              Pure rules: KeyFingerprint, PeerKeyRules, TrustTransition, QrPayload,
│   │                          HandshakeVisibilityRule, GhostHandle, UsernamePolicy, ProfileUtils, ...
│   ├── navigation/            NexaRoute, TopLevelDestination, NotificationRoute, ScanResult
│   ├── permissions/           PermissionUtils, PermissionState, PermissionGate
│   ├── ui/                    UiText, ObserveAsEvents, SecureScreen, SensitiveClipboard, Ticker, ...
│   │   └── messaging/         Message time and delivery helpers shared by chat screens
│   └── designsystem/
│       ├── theme/             Colours, scheme, type, shapes, dimens, motion, NexaTheme
│       ├── component/         Shared composables (buttons, cards, fields, sheets, avatar, chips, ...)
│       │   ├── ephemeral/     TTL ring, delivery indicator, fading text
│       │   └── statusbar/     Global status bar and its indicators
│       ├── icon/              NexaIcons (vector drawables)
│       └── preview/           NexaPreviews, NexaPreviewMatrix
├── data/
│   ├── DataLog.kt             Log wrapper that is a no-op in JVM unit tests
│   ├── repository/            DatabaseRepository (accounts, peers, messages), PeerWrites
│   ├── local/                 AppDatabase (SQLiteOpenHelper), queries, SessionManager,
│   │   │                      UiPreferences, GhostCredentialStore
│   │   └── entity/            PendingBundleEntity
│   ├── crypto/                EncryptionService (libsodium), KeyManager
│   ├── device/                AndroidDeviceStatusRepository (battery, radios, location)
│   ├── session/               SessionController, GhostFlow
│   ├── messaging/             MessagingEngine, MessageCenter, EnhancedMsgHandler, DeliveryMapper,
│   │                          OutboundTransport, ConversationStore
│   └── network/
│       ├── nearby/            NearbyService (Nearby Connections), handshake and peer catalog helpers
│       └── dtn/               DTNMessageManager, DTNBundle, DTNConfig, DTNMessageState, MessageMode
└── feature/                   UI only, one folder per feature
    ├── onboarding/            welcome/, auth/ (Standard sign-in and create), ghost/, permissions/
    ├── conversations/         Chats tab: conversation list, filters, new chat sheet
    ├── chat/                  One conversation; component/ (bubble, composer, ...), info/ (sheets)
    ├── networking/            Nearby tab: peers in range, mesh state
    ├── peers/                 Peer detail and in-person verification
    ├── identity/              You tab, QR share; finddevice/, profile/, scanner/
    ├── controlpanel/          Control panel and relay queue
    ├── settings/              Settings
    ├── safety/                Message security, screen security, panic sign-out
    ├── groups/                Placeholder screen (groups are not built)
    └── about/                 About and open-source licences
```

Unit tests mirror this tree under `app/src/test/java/com/asylo/nexa/`; shared fakes live in `testing/FakeFeatureDependencies.kt` and next to the tests that use them (for example `feature/chat/ChatFakes.kt`). Instrumented tests live in `app/src/androidTest/java/com/asylo/nexa/`: `LauncherSmokeTest` (application ID and the `ui.LoginScreen` launcher alias), `GhostEndToEndTest` (Ghost sign-in, screen security and sign-out through the real UI) and `DeepLinkTest` (notification deep links while signed out, signed in, warm and cold, and forged routes), with shared helpers in `DeviceTestSupport.kt`.

## Layers and dependency rules

```
   MainActivity ──► shell/ ──► feature/ ──► core/ (domain, navigation, ui, permissions, designsystem)
                     │            │                ▲
                     │            ▼                │ implements core/domain/repository
                     └──────► di/ (AppModule, FeatureDependencies) ──► data/
   NexaApp ◄──► service/ ──► di/AppModule, core/
```

| Package | May import | Must not import |
|---|---|---|
| `core/domain` | Kotlin, coroutines | Android UI, Play Services, `data`, `feature`, `shell`, `di` |
| `core/designsystem` | Compose, Material 3, `core/ui` | `core/domain`, `data`, `feature`, `shell`, `di` |
| `core/ui`, `core/navigation`, `core/permissions` | `core/domain`, `core/designsystem`, Compose, AndroidX | `data`, `feature`, `shell`, `di` |
| `feature/*` | `core/*`, `FeatureDependencies` and `LocalFeatureDependencies` from `di/` | `data`, `shell`, `service`, `NexaApp`, `AppModule` |
| `data/*` | `core/domain`, Android, Play Services, libsodium | `feature`, `shell`, `service`, `di`, `NexaApp` |
| `shell/` | `core/*`, the feature entry points, `di/`, `NexaApp` (in `NexaAppMeshHost`) | `data` (concrete data classes are reached only through `AppModule`, in `NexaAppMeshHost`) |
| `service/` | `core/*`, `AppModule`, `NexaApp` | `feature`, `data` |
| `di/` | `core/domain`, `data`, `shell` (it builds `NexaMeshController` with `NexaAppMeshHost`), `NexaApp` | `feature` |
| `NexaApp` | `di/AppModule`, `service/` (it starts and stops `NexaMessagingService` and asks `ForegroundNotificationPoster` whether a start is needed), `core/domain`, libsodium-jni (to load it) | `feature`, `shell` |

App-level values such as the device ID and the active owner reach `data` through constructor lambdas (see the `NearbyService` and `SessionController` constructors in `AppModule`).

No test enforces these rules; reviewers do. The code base has these known exceptions:

- `NetworkingRepository` uses the `androidx.annotation.MainThread` annotation (the only Android import in `core/domain`).
- `core/navigation/TopLevelDestination.kt` imports `core/designsystem/icon` for the tab icons.
- Two features share small pieces: `feature/controlpanel` uses `PeerLabels` from `feature/networking`, and `feature/networking` uses `SystemPanels` from `feature/controlpanel`. Move these into `core/ui` if a third user appears.
- `NearbyService` and `DTNMessageManager` reference each other. Both live in `data/network`, so the cycle stays inside the data layer.
- `NexaApp` and `service/NexaMessagingService` import each other: the app starts and stops the service, and the service tells `NexaApp` when it is destroyed.

## App start and the single Activity

1. `NexaApp.onCreate` loads libsodium, builds `SessionController` (which reads the persisted owner) and reads or creates the device ID. It does not start the radios.
2. The launcher component is the activity-alias `ui.LoginScreen`, which targets `MainActivity`. Old home-screen shortcuts keep working because the alias name never changes.
3. `MainActivity` is a `ComponentActivity` launched `singleTop`. It installs the splash screen and keeps it up while `AuthGateViewModel` is loading, enables edge-to-edge, hands the launch intent (first creation only) and every later intent to `DeepLinkHandler`, and calls `setContent { NexaRoot(authGate) }`.
4. `NexaRoot` reads the session from `AuthGateViewModel`:
   - `SessionState.Loading`: a black screen under the splash.
   - `SessionState.SignedOut`: `OnboardingGraph` inside `NexaTheme` in Standard mode.
   - `SessionState.SignedIn`: `MainGraph` inside `NexaTheme` in Ghost or Standard mode, keyed by the user ID so nothing from one account survives into the next. While Ghost setup shows its last step, the onboarding graph stays up until the user continues.
   - Screen security: `SecureScreenEffect` is on for a signed-in Ghost account, or when the user turned on "Block screenshots".

`AuthGateViewModel` is scoped to the Activity. It calls `SessionRepository.restore()`, keeps the pending deep link in its `SavedStateHandle` (applied only once signed in; dropped if it arrives or waits while signed out), and owns one `ViewModelStore` per signed-in user plus one for onboarding. A user's store is cleared on sign-out, when another user signs in, and when the Activity finishes for good, so no screen state leaks between accounts.

## Navigation 3

Every destination is a `@Serializable` case of `NexaRoute` (`core/navigation/NexaRoute.kt`), a `NavKey`:

| Graph | Routes |
|---|---|
| Onboarding | `Welcome`, `StandardAuth(mode)`, `GhostSetup`, `About`, `Licenses` |
| Main, tab roots | `Conversations` (Chats), `Nearby`, `You` (`TopLevelDestination`) |
| Main, pushed | `Chat(peerId)`, `PeerDetail(peerId)`, `VerifyPeer(peerId)`, `Scanner(purpose, verifyPeerId)`, `FindDevice(deviceId)`, `ControlPanel`, `RelayQueue`, `Settings`, `Safety`, `ProfileEdit`, `ChangePassword`, `Groups`, `PermissionsPrimer(reason)`, `About`, `Licenses` |

- **Onboarding** (`OnboardingGraph.kt`): one back stack rooted at `Welcome`, created with `rememberNexaBackStack` so it survives process death, and driven by `OnboardingNavigator`.
- **Main** (`MainGraph.kt`, `NavigationState.kt`): `NavigationState` keeps one back stack per tab; Chats is the start tab. Only the start tab's stack and the selected tab's stack are rendered. `Navigator` applies the rules:
  - Back at the root of Nearby or You goes to Chats; Back at the root of Chats leaves the app.
  - Selecting the current tab again pops it to its root.
  - Pushing a route that is already on the stack pops back to it instead of adding a copy.
  - Scanner is replaced by FindDevice, and FindDevice by Chat, so Back skips finished steps.
  - A notification deep link opens Chats with the conversation on top.
  - A scan result goes back to Verify through the results API, with `pendingScanResult` as a fallback.
- **Entries** (`MainEntryProvider.kt`): each `NavEntry` uses the content key `"<tab>:<route>"`. Entries are decorated with `rememberSaveableStateHolderNavEntryDecorator()` and `rememberViewModelStoreNavEntryDecorator()`, the latter backed by `SessionViewModelStoreOwner`, so ViewModels live in the signed-in user's store and are cleared with it.
- **Chrome**: `NavigationSuiteScaffold` picks a bottom bar or a rail from the window size and hides it away from tab roots. `RouteMetadata` hides the global status bar on Scanner and FindDevice and collapses it in Chat while the keyboard is open.
- **Transitions** (`NavTransitions.kt`): a quarter-width slide plus fade, mirrored for right-to-left layouts, with specs from `MaterialTheme.motionScheme`; Reduce motion swaps in snap specs (see [DESIGN_SYSTEM.md](DESIGN_SYSTEM.md#motion-and-reduce-motion)).
- **Shell effects** (`MainGraph.kt`, `ShellEffects.kt`, `DeepLinkHandler.kt`): `MeshAutoStart` starts the mesh after sign-in, `PendingDeepLinkEffect` applies a parked deep link, `FirstRunPrimerEffect` offers the permissions primer once (`shouldOfferFirstRunPrimer`), and `ShellNoticeHost` shows one-time notices ("Encryption keys couldn't be set up; encrypted chats are unavailable" after a sign-in that could not set up the device keys, "Message security is Open (not encrypted)" after a Trusted-only account's sign-out reset it, and "Trust is now set by comparing codes; verify your contacts again" after the legacy trust reset).

## Dependency injection

- `AppModule` (`di/AppModule.kt`) is an `object` that owns every app-wide singleton `by lazy` and implements `FeatureDependencies`. It gets its `Context` from `NexaApp`, so it is safe to touch once the Application exists.
- `FeatureDependencies` (`di/FeatureDependencies.kt`) exposes only domain types. Compose reads it through `LocalFeatureDependencies`, which defaults to `AppModule`; tests and previews provide `FakeFeatureDependencies` instead.
- A feature that needs several dependencies groups them, for example `ChatDependencies.from(features)`; the shell does the same with `ShellDependencies`.

| Domain interface (`core/domain/repository`) | Implementation |
|---|---|
| `AccountRepository`, `PeerRepository`, `MessageRepository` | `DatabaseRepository` |
| `SettingsRepository` | `SessionManager` |
| `UiPreferencesRepository` | `UiPreferences` |
| `IdentityRepository` | `KeyManager` |
| `NetworkingRepository` | `NearbyService` |
| `SessionRepository` | `SessionController` |
| `MessagingRepository` | `MessagingEngine` |
| `DeviceStatusRepository` | `AndroidDeviceStatusRepository` |
| `MeshController` | `NexaMeshController` (in `shell/`) |

To add a dependency: extend or add the interface in `core/domain/repository/`, implement it in `data/` (or `shell/` for app-shell concerns), add a `by lazy` instance and a domain-typed getter to `AppModule`, add the getter to `FeatureDependencies` and to `FakeFeatureDependencies`, and read it in the route through `LocalFeatureDependencies.current`. Default argument values belong on the interface (Kotlin forbids them on overrides).

## ViewModel convention

Each screen is four files in its feature folder:

| File | Role |
|---|---|
| `XxxRoute.kt` | Stateful entry. Builds the ViewModel, collects state with `collectAsStateWithLifecycle`, collects one-shot events with `ObserveAsEvents`, and maps them to navigation callbacks. |
| `XxxScreen.kt` | Stateless and previewable: takes the UI state and an `onAction` lambda. Has `@NexaPreviews`. |
| `XxxViewModel.kt` | Holds the logic. No Android `Context`, no navigation. |
| `XxxUiState.kt` | The `@Immutable` UI state, the `sealed interface XxxAction`, and the events. |

- The route creates the ViewModel with `viewModel(factory = viewModelFactory { initializer { ... } })` from `LocalFeatureDependencies.current`; `ChatViewModel` and `ConversationsViewModel` keep that factory in a `factory(...)` companion function.
- State is a `StateFlow` built with `stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), initial)`, where `STOP_TIMEOUT_MS` is 5 000 ms.
- Input arrives as one `onAction(action)` call with a `sealed interface XxxAction`.
- One-shot events (navigate, show a snackbar) go through `Channel<XxxEvent>(Channel.BUFFERED)` exposed with `receiveAsFlow()`, and the route collects them with `ObserveAsEvents` (`core/ui/ObserveAsEvents.kt`), which collects while the lifecycle is at least STARTED on `Dispatchers.Main.immediate`.
- User-visible text in state is `UiText` (`Raw`, `Res`, `Plural`), resolved in composition, so ViewModels need no `Context`.
- Text input uses `TextFieldState`. Sign-in, Edit profile and Change password keep it in the ViewModel; the chat draft is a `rememberTextFieldState` in `ChatRoute`.
- Route arguments (such as `peerId`) are passed to the ViewModel constructor explicitly.
- UI state holds UI models only, never repository entities.

## Mesh

`MeshController` (`core/domain/repository/MeshController.kt`) is the only way screens start or stop the radios. Its `status` is a `MeshStatus`: a `MeshPhase` plus whether advertising or discovery is paused.

| Phase | Meaning |
|---|---|
| `Idle` | Nothing asked yet. |
| `Starting` | The radios were asked to start and the transport has not confirmed either. |
| `Running` | Advertising, discovering or connected (or both radios are paused). |
| `Failed(reason)` | See the reasons below. |
| `Stopped` | Stopped by sign-out, or a restart found nothing to start. |

| `MeshPhase.Failed` reason | When |
|---|---|
| `REASON_PERMISSIONS` (`"permissions"`) | The Nearby permissions are missing. The foreground service is stopped too. |
| `REASON_START_TIMEOUT` (`"start-timeout"`) | The transport neither confirmed nor failed within 45 s. If the radios come up later, the phase turns `Running`. |
| `REASON_START_FAILED` (`"start-failed"`) | The start threw without a message. |
| `REASON_CORE_FAILED` (`"core-failed"`) | Encryption, DTN or the messaging engine could not be set up, so the radios never started. |
| `REASON_RELAY_PAUSED` (`"relay-paused"`) | Android stopped the foreground service at its dataSync time limit (Android 15+). Radios and service are stopped; `restartAll` resumes. `isRelayPaused` tests for it. |
| any other text | Nearby's own failure message. |

`NexaMeshController` (`shell/NexaMeshController.kt`) is the implementation:

- Every call runs under one `Mutex` in the app scope, and every radio call runs on the main thread (Nearby's start and stop are `@MainThread`).
- It talks to the app through the `MeshHost` interface. `NexaAppMeshHost` backs it with `NexaApp`, which makes it testable with a fake host.
- `ensureStarted()` starts only for a signed-in user with the Nearby permissions. It sets up the core once, starts the unpaused radios and the foreground service, and watches the transport until it confirms, fails or times out.
- `restartDiscovery()` and `restartAll()` publish `Starting` before stopping the radios, so a refresh never flashes "Mesh off". Cancelling the screen that asked does not cancel the restart.
- `setAdvertisingPaused` and `setDiscoveryPaused` are the Control panel switches.
- `stopForSignOut()` stops both radios, disconnects every endpoint, stops the service and sets `Stopped`.

`MeshAutoStart` and the sign-in hook call `ensureStarted()`; so does the foreground service when Android restarts it.

## Foreground service

`NexaMessagingService` (`service/NexaMessagingService.kt`) is a `LifecycleService` with `foregroundServiceType="dataSync"`. It is not bindable; it only keeps the process, and with it the relay, alive.

- On every start command it stops itself (not sticky) when no mesh owner is known or the Nearby permissions are missing. Otherwise it posts the notification, calls `MeshController.ensureStarted()` and returns sticky.
- The mesh owner (`SessionController.meshOwner()`) is the signed-in user; while the session is still loading it is the persisted owner only if remember-me is on for that same user.
- `onTimeout` (the Android 15+ dataSync limit) stops the notification and the service and reports `REASON_RELAY_PAUSED` through `NexaMeshController.onRelayServiceTimedOut()`.
- A start that Android refuses (`ForegroundServiceStartNotAllowedException`) is caught.
- The notification channel `nexa-messaging` has low importance and is re-created on every start with names from resources.
- Content (`ForegroundNotification.kt`): a Standard account sees "NEXA is running" and "Relaying messages nearby" with private lock-screen visibility. Ghost, loading and signed-out states see the title only, with secret visibility. Tapping it opens Chats through `NotificationRoute`.
- `ForegroundNotificationPoster` never posts for a signed-out session or after the service stopped.

## Session

`SessionController` (`data/session/SessionController.kt`) implements `SessionRepository` and owns `SessionState`.

- **restore()**: resets legacy trust once (older builds marked peers trusted without a code comparison, so those rows become Open), then resumes the remembered user if remember-me is on and that account still exists in the database (it reuses the current user row only when that row is the remembered account). Otherwise it runs the sign-out hook for a leftover owner and reports `SignedOut`.
- **Sign-in and create**: usernames pass `UsernamePolicy`. Remember-me is written only after the password was verified. The device keys are set up (failure shows once as `LocalAccount.keysReady = false`), the active user is set, and the sign-in hook starts the mesh.
- **Sign-out** (normal and panic run the same steps):
  1. stop the mesh and the service
  2. trim the owner's caches
  3. log the account out
  4. clear the session prefs; a Trusted-only account is reset to Open and told so at its next sign-in
  5. clear the active user
  6. clear the key cache and the shared QR images
  7. report `SignedOut`

  It never deletes messages and never deletes the Ghost vault.
- **Ghost**: `GhostFlow` creates a handle (`ghost-` plus 10 hex digits, see `GhostHandle`) and a 32-byte random secret, writes them to the vault first, then registers the account (up to 5 attempts) and records its user ID, so a crash at any step can resume. The vault is `EncryptedGhostCredentialStore` (`data/local/GhostCredentialStore.kt`), an EncryptedSharedPreferences file under its own Keystore master key with no plaintext fallback. An account is Ghost when its user ID equals the vault's.

## Messaging

**Send** (`MessagingEngine.sendText`, run in the app scope so leaving the chat does not cancel it):

1. Refuse without a session (`NO_SESSION`) or for a blocked peer (`PEER_BLOCKED`).
2. In Trusted-only mode, refuse unless the peer is trusted (`RECIPIENT_NOT_TRUSTED`), has a stored key (`NO_PEER_KEY`), and that key is still the one the user compared (`PeerKeyRules.isTrustedKeyCurrent`). The checked key is the one used to encrypt.
3. Hand the text to `OutboundTransport` (production: `DtnOutboundTransport`). Trusted-only content is encrypted; Open content is sent as plain text.
4. Store the message under the DTN bundle ID for the active owner (`ConversationStore`, production: `RepositoryConversationStore`). A bundle that already failed is not stored as sent.

**Route** (`DTNMessageManager`): a bundle goes straight to the recipient if it is connected (state `DELIVERED`); otherwise it is copied to every connected peer that meets the bundle's visibility requirement and has not had it yet (state `IN_MESH`). Blocked peers never receive or relay. Pending bundles, including other people's bundles this phone relays, are kept in the `dtn_pending` table and retried every 5 s until they expire (1 hour) or reach 12 hops.

**Receive**: `EnhancedMsgHandler` decrypts Trusted-only bundles with the key shared with the sender's stored public key and passes the message to `MessagingEngine`, which stores it through the active owner's `MessageCenter`. Messages that arrive while signed out are dropped. One `MessageCenter` exists per active owner and is detached when the owner changes.

**Delivery state** (`DeliveryMapper`, `DeliveryState`):

| DTN state | Shown as |
|---|---|
| `PENDING`, `IN_TRANSIT` | `QUEUED` |
| `IN_MESH` | `FORWARDED` |
| `DELIVERED` | `DELIVERED` ("Sent directly": handed to a connected recipient) |
| `EXPIRED` | `EXPIRED` |
| `FAILED` | `FAILED` |
| unknown (for example after a restart) | `UNKNOWN` |

There are no end-to-end receipts. States live in memory only. The relay window shown in chat ends at the message time plus `DTNConfig.STORE_AND_FORWARD_TTL_MS`. The relay queue (`MessagingRepository.relayQueue`) lists the pending bundles the signed-in account sent; bundles carried for other people, and those sent by other accounts on the same phone, only add to a count and their contents are never shown.

**Trust and keys**:

- Each phone has one libsodium key pair (`KeyManager`), shared by every account on it, Ghost included. Peers learn it from the handshake.
- A key is trusted only through `NetworkingRepository.trustPeerKey(deviceId, comparedKey)`, which pins the exact key the user compared in person (`VerifyPeer`). `setPeerVisibility` refuses `TRUSTED`. A QR scan proves only the device ID.
- `HandshakeVisibilityRule`, `PeerKeyRules` and `TrustTransition` (all in `core/domain/util`) decide what a new or changed key does to trust. A changed key drops trust and is flagged.
- The peer catalog screens read (`NetworkingRepository.peerContacts`) follows the database. Every peer-row write is published on `DatabaseRepository.peerWrites`; `PeerCatalogSync` (`data/network/nearby/PeerCatalogSync.kt`) re-reads the stored row and applies it under one lock. `setPeerVisibility` and `trustPeerKey` apply their write through the same lock (`applyWritten`) before they return, so Peer detail and Verify see the change at once. A full reload of the account's rows (sign-in, restore, the owner fallback, the startup preload) reads and refills the catalog under the same lock (`reloadAll`). So a handshake stored in between is never overwritten by an older row.
- `KeyFingerprint` is the upper-case SHA-256 hex of a public key, shown in groups: 16 digits short, 32 to verify, 64 in full.

## Screen security (FLAG_SECURE)

`SecureScreen` (`core/ui/SecureScreen.kt`) counts requests per Activity (`SecureScreenCounter`) and sets `FLAG_SECURE` while at least one is active; on Android 13+ it also turns off the Recents screenshot. A configuration change does not drop the flag in between. `SecureScreenEffect` is the composable entry point; `NexaRoot` uses it for Ghost accounts and for "Block screenshots", and `GhostSetupRoute` turns it on for the whole Ghost setup flow.

## Logging

No device, peer, endpoint, group or account ID, no name and no message text may appear in a log or in an exception message. Data-layer classes that run in JVM tests log through `DataLog`, which does nothing there. `IdentityFreeLogsTest` and `NearbyServiceLoggingTest` scan the sources for log calls and exception messages that carry identifiers.

## Contracts

These values are stored on phones or sent between them. Renaming code is safe; changing any of these is not.

| Contract | Value |
|---|---|
| Application ID | `com.example.nexausingnearby` |
| Launcher component | activity-alias `ui.LoginScreen` targeting `.MainActivity` |
| Database | `nexa_local.db` (`AppDatabase`, `DATABASE_VERSION` 8; tables `users`, `peers`, `messages`, `dtn_pending`) |
| Preference files | `NexaPrefs` (device ID), `nexa_session` (remember-me, active user, message security mode), `nexa_secure_keys` (key material), `nexa_ghost_identity` (Ghost vault), `nexa_ui_prefs` (Reduce motion, screen security, primer and notice flags) |
| Nearby service ID | `AppModule.NEARBY_SERVICE_ID` = `"com.example.nexausingnearby.SERVICE_ID"` |
| Handshake | `NEXA_HANDSHAKE|` followed by JSON with `deviceId`, `displayName`, `serviceId` and an optional Base64 `publicKey` |
| Heartbeat | `NEXA_HEARTBEAT|` followed by a timestamp |
| DTN bundle | UTF-8 JSON in a Nearby BYTES payload: `bundleId`, `messageType`, `sourceId`, `destinationId`, `timestamp`, `hopCount`, `maxHops`, `messageTtl`, `copyCount`, `routingPath`, Base64 `content`, and `metadata` (`requiredVisibility`, `originIdentityHash`, `originServiceId`, `previousHopDeviceId`) |
| Message types | `DTNConfig.TYPE_P2P_MESSAGE` 1, `TYPE_GROUP_MESSAGE` 2, `TYPE_DTN_BUNDLE` 3, `TYPE_GROUP_ANNOUNCEMENT` 4 |
| Trusted-only content | 24-byte nonce followed by the libsodium secretbox ciphertext; the key comes from `crypto_box_beforenm` of the peer's public key and the own private key |
| Enum names on the wire or in the DB | `PeerVisibility`, `MessageMode`, `MessagingSecurityMode` |
| QR payload | the raw device ID (`QrPayload`) |
| Notification deep link | extras `com.asylo.nexa.extra.ROUTE` (`conversations` or `chat`) and `com.asylo.nexa.extra.PEER_ID` (`NotificationRoute`) |
| File provider | authority `${applicationId}.fileprovider`, cache path `images/` (`app/src/main/res/xml/file_paths.xml`) |
| Backup | `app/src/main/res/xml/backup_rules.xml` and `app/src/main/res/xml/data_extraction_rules.xml` leave the database and every NEXA preference file out of cloud backup and device transfer |
| Version code | `versionCode` 2 (`versionName` "2.0", shown in About as "NEXA 2.0 (2)"). It only ever goes up, so a new build installs over an old one and keeps its data |

Why backup excludes everything: the key files are encrypted under Keystore keys that never leave the phone, so a restored copy cannot be decrypted; a restored device ID would put a second phone with the same ID on the mesh; restored session and UI flags would do harm; and the database holds Open messages as plain text.

`ManifestContractTest` pins the launcher alias, `MainActivity` as the only Activity, the backup settings, the file provider paths, the permissions that were removed, the monochrome launcher-icon layer, and two library components the app removes from the merged manifest with `tools:node="remove"`: ZXing's `CaptureActivity` and Play services' Exposure Notifications `WakeUpService` (exported, and its classes aren't even in the library; NEXA uses only Nearby Connections).

## Known limitations

- **Encryption is opt-in and partial.** Open mode, the default, sends plain text that every relay can read. Trusted-only encrypts content with libsodium secretbox, with no forward secrecy.
- **One key per phone.** Every account on a phone, Ghost included, shares the device key pair, fingerprint and QR code.
- **One peer row per device.** The `peers` table has `device_id` as its only primary key, so with several accounts on one phone a handshake seen under one account replaces another account's row (and trust) for that device. Fixing it needs a schema change (see `HandshakeVisibilityRule`).
- **Incoming messages are not authenticated.** The sender ID in a bundle is not signed.
- **Relays see metadata.** Source, destination, timing and hop data travel in the clear.
- **No delivery receipts.** `DELIVERED` means "handed to a connected recipient"; delivery states are lost on restart.
- **Fixed relay window.** Bundles live for one hour. The other relay windows in the UI are shown as not supported.
- **Key storage fallback.** `KeyManager` falls back to plain SharedPreferences for `nexa_secure_keys` if EncryptedSharedPreferences cannot be created. The Ghost vault has no fallback.
- **The database is not encrypted.** Messages sit in `nexa_local.db` in app-private storage, and sign-out never deletes them.
- **Background limits.** Android 15+ stops a dataSync foreground service after its daily limit; the mesh then reports `relay-paused` until the user restarts it.
- **Not built:** groups (placeholder screen; the wire types exist), attachments, voice, Tor, disappearing messages, message notifications, app lock and duress PIN, full wipe.
- **16 KB pages.** Lint's `Aligned16KB` warning, kept visible on purpose, flags `x86_64/libsodiumjni.so` from `com.github.joshjdevl.libsodiumjni:libsodium-jni-aar:2.0.2`. Its ELF program headers confirm it: both `PT_LOAD` segments have `p_align` 0x1000 (4 KB) in the x86_64, x86 and armeabi-v7a copies, while the arm64-v8a copy uses 0x10000 (64 KB), which works with 16 KB pages. Only 64-bit ABIs run on 16 KB-page devices, so the gap is x86_64 (16 KB emulator images and x86_64 devices): there libsodium-jni can't load unless Android runs the app in its 16 KB page-size compatibility mode, and although `NexaApp` catches the failure, the device keys and the mesh's encryption core can't be set up. It also matters for release: Google Play requires apps that target Android 15 (API 35) or higher, as NEXA does, to support 16 KB pages on 64-bit devices, and from 1 February 2027 Play won't release an update that doesn't. So the 2.0 build as it stands can't be published as a Play update from that date. Every other native library (Lazysodium's `libsodium.so`, AndroidX's `libandroidx.graphics.path.so`) is 16 KB aligned in all four ABIs, and the APK stores each `.so` uncompressed at a 16 KB-aligned offset. The fix is a libsodium-jni build linked with `-z max-page-size=16384`, or moving the crypto calls to Lazysodium (which would also settle the licence question below). Until one of those lands, a Play release can leave x86_64 out (`defaultConfig { ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86") } }`), which drops x86_64 devices.
- **libsodium-jni licence.** NEXA's crypto calls go through libsodium-jni (`org.libsodium.jni`). Its Maven POM and its project LICENSE say GPL-3.0, while most of its source files carry Apache-2.0 headers. The Licences screen shows both and opens both texts. This needs a licence decision: accept GPL-3.0, or move the crypto calls to Lazysodium, which is already bundled.
- **Unused crypto libraries and no R8.** Lazysodium for Android and JNA are bundled but nothing imports them; JNA is the desktop jar, so the APK also carries its non-Android `jnidispatch` binaries. Release builds are not minified: enabling R8 needs keep rules for the libsodium-jni classes (and for JNA and Lazysodium while they stay) and a check of Tink, which EncryptedSharedPreferences uses.
- **Large legacy files.** `NearbyService`, `DTNMessageManager`, `AppDatabase` and `DatabaseRepository` (and the test `SessionControllerTest`) are over the 400-line limit; new code must not add to them without splitting.
