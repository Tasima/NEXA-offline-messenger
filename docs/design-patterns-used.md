# Design patterns used in NEXA

This page lists the patterns the code actually uses, where to find them, and the rules that keep them working. Paths are relative to `app/src/main/java/com/asylo/nexa/` unless they start with `app/`. [ARCHITECTURE.md](ARCHITECTURE.md) explains the layers these patterns sit in.

## MVVM with unidirectional data flow

Every screen is a Route, a stateless Screen, a ViewModel and a UiState file. State flows down as one immutable object; user input flows up as actions; one-shot effects leave as events.

```
XxxScreen ──onAction(XxxAction)──► XxxViewModel ──StateFlow<XxxUiState>──► XxxScreen
                                        │
                                        └──Channel<XxxEvent>──► XxxRoute (ObserveAsEvents) ──► navigation, snackbar
```

| Piece | Example |
|---|---|
| Route (stateful entry, builds the ViewModel, maps events to navigation) | `feature/chat/ChatRoute.kt`, `feature/networking/NearbyRoute.kt` |
| Screen (stateless, previewable) | `feature/chat/ChatScreen.kt`, `feature/networking/NearbyScreen.kt` |
| ViewModel (`stateIn` + `WhileSubscribed`, `onAction`, event `Channel`) | `feature/chat/ChatViewModel.kt`, `feature/networking/NearbyViewModel.kt` |
| UiState, `sealed interface` actions and events | `feature/chat/ChatUiState.kt`, `feature/networking/NearbyUiState.kt` |
| Event collection | `core/ui/ObserveAsEvents.kt` |
| Text without a `Context` | `core/ui/UiText.kt` |

The shell uses the same shape: `shell/AuthGateViewModel.kt` drives `shell/NexaRoot.kt`, and `shell/StatusBarViewModel.kt` drives the global status bar.

Rules: Screens never see a ViewModel; ViewModels never see a `Context` or a navigator; state holds UI models only.

## Repositories behind domain interfaces

Features depend on interfaces in `core/domain/repository/`, and the data layer implements them. A feature never knows whether peers come from SQLite or messages from DTN.

| Interface | Implementation |
|---|---|
| `AccountRepository`, `PeerRepository`, `MessageRepository` | `data/repository/DatabaseRepository.kt` |
| `SettingsRepository` | `data/local/SessionManager.kt` |
| `UiPreferencesRepository` | `data/local/UiPreferences.kt` |
| `IdentityRepository` | `data/crypto/KeyManager.kt` |
| `NetworkingRepository` | `data/network/nearby/NearbyService.kt` |
| `SessionRepository` | `data/session/SessionController.kt` |
| `MessagingRepository` | `data/messaging/MessagingEngine.kt` |
| `DeviceStatusRepository` | `data/device/AndroidDeviceStatusRepository.kt` |
| `MeshController` | `shell/NexaMeshController.kt` |

Rules: interfaces use domain models from `core/domain/model/` only; default argument values live on the interface; a new method gets a fake implementation in the test fakes in the same change.

## Composition root with CompositionLocal injection

There is no DI framework. One object builds everything and Compose hands it down.

- `di/AppModule.kt` is the composition root: an `object` holding every singleton `by lazy`, wired through constructor arguments and lambdas.
- `di/FeatureDependencies.kt` is the domain-only view of it, provided through `LocalFeatureDependencies`.
- Routes build ViewModels with `viewModelFactory { initializer { ... } }` from `LocalFeatureDependencies.current`; `ChatViewModel` and `ConversationsViewModel` keep that in a `factory(...)` companion function.
- Features that need several dependencies take a small bundle: `feature/chat/ChatDependencies.kt`, `feature/conversations/ConversationsDependencies.kt`, `shell/ShellDependencies.kt`.
- `MessageCenter` instances are created per signed-in owner through the `centerFactory` lambda that `AppModule` passes to `MessagingEngine`.

Tests swap the whole graph by providing `FakeFeatureDependencies` (`app/src/test/java/com/asylo/nexa/testing/FakeFeatureDependencies.kt`) through the same CompositionLocal.

## Seams and fakes

Code that touches the platform, the radios or libsodium sits behind a small interface (a seam), so the logic around it runs in JVM tests with a hand-written fake. There is no mocking library.

| Seam | Production | Test fake |
|---|---|---|
| `FeatureDependencies` | `AppModule` | `FakeFeatureDependencies` |
| `MeshHost` (`shell/NexaMeshController.kt`) | `shell/NexaAppMeshHost.kt` (backed by `NexaApp`) | `FakeMeshHost` in `NexaMeshControllerTest` |
| `OutboundTransport` (`data/messaging/OutboundTransport.kt`) | `DtnOutboundTransport` (DTN plus libsodium) | `FakeTransport` in `MessagingFakes.kt` |
| `ConversationStore`, `OwnerMessageCenter` (`data/messaging/ConversationStore.kt`) | `RepositoryConversationStore`, `MessageCenter` | `FakeConversationStore`, `FakeOwnerCenter` |
| `GhostCredentialStore` (`data/local/GhostCredentialStore.kt`) | `EncryptedGhostCredentialStore` | `FakeGhostVault` in `SessionFakes.kt` |
| `IdentityImages` (`feature/identity/IdentityImages.kt`) | `AndroidIdentityImages` | `FakeImages` in `IdentityFakes.kt` |
| `SensitiveClipboard` (`core/ui/SensitiveClipboard.kt`) | `rememberSensitiveClipboard()` | a lambda |
| Domain repositories | see the table above | `FakeSessionRepository`, `FakeMeshController` (`ShellFakes.kt`), `FakeMessagingRepository` (`ChatFakes.kt`), `RecordingMesh` (`NearbyFakes.kt`), and others per feature |

Smaller seams are plain constructor lambdas: the device ID and active owner providers given to `NearbyService` and `SessionController`, the `clock` in `MessagingEngine`, and the sign-in and sign-out hooks that `SessionController` calls.

Where a wiring line can't run on the JVM (because it would load libsodium), a source-reading test pins it instead, for example `SignedSendKeyTest` and `MessagingEngineWiringTest`.

## State machines

Flows with several steps and failure modes are written as explicit states, so every screen can say exactly where things stand and tests can walk every transition.

| Machine | States | Where |
|---|---|---|
| Mesh lifecycle | `Idle`, `Starting`, `Running`, `Failed(reason)`, `Stopped` | `MeshPhase` in `core/domain/model/MeshStatus.kt`, driven by `shell/NexaMeshController.kt` |
| Session | `Loading`, `SignedOut`, `SignedIn` | `core/domain/model/SessionState.kt`, `data/session/SessionController.kt` |
| Connecting to a nearby peer | `Idle`, `Requesting`, `Handshaking`, `Failed`, `TimedOut` per row | `ConnectUi` in `feature/networking/NearbyUiState.kt`, `feature/networking/NearbyViewModel.kt` |
| Connecting to a scanned device | `Checking`, `Connecting`, `NotFound`, `Blocked` | `FindPhase` in `feature/identity/finddevice/FindDeviceUiState.kt`, `FindDeviceViewModel.kt` |
| Ghost setup | `GhostSetupUiState` steps; a crash-safe vault-first sequence underneath | `feature/onboarding/ghost/GhostSetupViewModel.kt`, `data/session/GhostFlow.kt` |
| Trust after a handshake or a comparison | Open, Trusted, Blocked with key-change rules | `core/domain/util/TrustTransition.kt`, `HandshakeVisibilityRule.kt`, `PeerKeyRules.kt` |
| Bundle delivery | `PENDING`, `IN_TRANSIT`, `IN_MESH`, `DELIVERED`, `FAILED`, `EXPIRED` | `data/network/dtn/DTNMessageState.kt`, mapped to `DeliveryState` by `data/messaging/DeliveryMapper.kt` |

Rules: each transition happens in one place (for the mesh, under the controller's `Mutex`); a stale attempt can't overwrite a newer one (`NexaMeshController` numbers its attempts); and every failure has a named reason the UI can explain.

## Pure mappers and rules

Logic that turns data into UI state, or decides a rule, is a pure function or `object` with no Android types, so it is tested with plain JUnit.

| Mapper or rule | Where |
|---|---|
| Delivery state and relay queue | `data/messaging/DeliveryMapper.kt` |
| Global status bar | `shell/StatusBarMapper.kt` |
| Nearby sections, gates and rows | `feature/networking/NearbyMapper.kt`, `feature/networking/PeerLabels.kt` |
| Control panel | `feature/controlpanel/ControlPanelMapper.kt` |
| Conversation list filters and search | `feature/conversations/ConversationsLogic.kt` |
| Chat send gates, security claim, header and bubble list | `feature/chat/ChatLogic.kt` |
| Fingerprints, QR payloads, usernames, Ghost handles, trust | `core/domain/util/` (`KeyFingerprint`, `QrPayload`, `UsernamePolicy`, `GhostHandle`, `TrustTransition`, `PeerKeyRules`) |
| Route metadata | `RouteMetadata` in `shell/NavTransitions.kt` |
| Reduce motion resolution | `resolveReducedMotion` in `core/designsystem/theme/Motion.kt` |

## Sealed results

Operations that can fail in ways the user must hear about return a sealed type instead of throwing, so the caller has to handle each case.

- `SendResult` and `SendFailure` (`core/domain/model/SendResult.kt`)
- `AuthenticationResult`, `RegistrationResult`, `ProfileUpdateResult`, `PasswordChangeResult` (`core/domain/model/AccountResults.kt`)
- `GhostResult` and `GhostStatus` (`core/domain/model/SessionState.kt`)
- `UsernameCheck` (`core/domain/model/UsernameCheck.kt`)

## Observable state

Data reaches the UI as Kotlin flows, never as callbacks into screens.

- Repositories expose `StateFlow` for current state (`SessionRepository.session`, `MeshController.status`, `DeviceStatusRepository.status`) and `Flow` or `SharedFlow` for streams (`MessagingRepository.observeConversation`, `conversationChanges`, `NetworkingRepository` events).
- `data/network/nearby/NearbyStateHolder.kt` publishes the connectivity, events and key changes that `NearbyService` learns from Nearby's callbacks.
- `data/network/nearby/PeerCatalogSync.kt` keeps the in-memory peer catalog in step with the database: for each event on `DatabaseRepository.peerWrites` it re-reads the stored row and applies it under one `Mutex`. Direct applies (`applyWritten`) and full reloads (`reloadAll`, used by `NearbyService.loadPeersForOwner`) take the same lock, so the catalog always ends on the last stored row.
- Composables collect with `collectAsStateWithLifecycle`, so nothing runs while the screen is stopped.

## Reference counting

`SecureScreenCounter` in `core/ui/SecureScreen.kt` counts the screens that asked for `FLAG_SECURE` on an Activity and clears the flag only when the last one leaves, so overlapping screens (the Ghost theme, "Block screenshots" and Ghost setup) never turn screen security off for each other.
