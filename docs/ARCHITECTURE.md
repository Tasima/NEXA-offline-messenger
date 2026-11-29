# NEXA Architecture Guide

How the source is organised, which way dependencies are allowed to point, and how new code gets wired in. All Kotlin lives under one root package, `com.asylo.nexa` (Gradle `namespace`). The installed `applicationId` is still `com.example.nexausingnearby`, so on-device data and keys survive upgrades.

## Folder structure

```
app/src/main/java/com/asylo/nexa/
├── NexaApp.kt                     # Application: device id, startup after permissions, Nearby start/stop
├── service/
│   └── NexaMessagingService.kt    # Foreground service hosting live messaging (app shell)
├── di/
│   └── AppModule.kt               # Manual DI: owns every app-wide data-layer singleton
├── core/                          # Shared, framework-light building blocks
│   ├── domain/                    # Business contracts. No Android or Play Services types.
│   │   ├── model/                 # Data models shared by UI and logic
│   │   ├── repository/            # Interfaces the data layer implements
│   │   └── util/                  # Pure helpers over domain models (ProfileUtils)
│   ├── navigation/                # Activity transition helpers
│   └── permissions/               # Runtime-permission sets
├── data/                          # Implementations of the domain contracts
│   ├── repository/                # DatabaseRepository (accounts, peers, messages)
│   ├── local/                     # SQLiteOpenHelper database, session prefs, persistence-only entities
│   ├── crypto/                    # libsodium EncryptionService, KeyManager (EncryptedSharedPreferences)
│   ├── network/
│   │   ├── nearby/                # Google Nearby Connections transport
│   │   └── dtn/                   # Delay-tolerant routing: bundles, config, manager
│   └── messaging/                 # MessageCenter + EnhancedMsgHandler (encrypt, send, persist, emit)
└── feature/                       # UI only: Activities, adapters and UI models, one folder per feature
    ├── onboarding/                # LoginActivity, SignUpActivity
    ├── networking/                # HomeActivity (nearby peers hub), NearbyPeersAdapter
    ├── conversations/             # ChatsActivity, ChatListAdapter
    ├── chat/                      # ChatActivity, MessageAdapter
    ├── identity/                  # ProfileActivity, QRCodeActivity, QRCodeGenerator
    ├── groups/                    # GroupActivity (stub)
    └── settings/                  # SettingsActivity
```

Tests mirror these packages under `app/src/test/java/com/asylo/nexa/`.

### Not created yet
These parts of the reference brief aren't built yet, so they have no folders. Add each one when its first real code arrives:
- `core/designsystem/` (themes live in `res/values`; the UI is View-based, not Compose)
- `feature/safety/` and `feature/controlpanel/`
- `GroupsRepository` and `SafetyRepository`
- A single-Activity `MainActivity`: `LoginActivity` is the launcher, exposed through the `ui.LoginScreen` activity-alias so existing launcher shortcuts keep working

## Dependency rules

```
feature/  ──►  core/domain (interfaces + models)  ◄──  data/
   │                                                     ▲
   └──────────────►  di/AppModule  ──────────────────────┘
NexaApp / service/  ──►  di/AppModule, data/ (concrete), feature/ (notification target)
```

- **`feature/`** depends only on `core/` and gets its dependencies from `AppModule`'s domain-typed properties (`accountRepository`, `peerRepository`, `messageRepository`, `settingsRepository`, `identityRepository`, `networkingRepository`). It must not construct `data/` classes. Deliberate exceptions, which are app-shell APIs:
  - `NexaApp`'s lifecycle methods
  - `NexaMessagingService.MessagingBinder` (used by `ChatActivity`)
- **`core/domain/`** has no Android framework or Play Services imports. Known exception: `MessageEntity` logs through `android.util.Log`.
- **`data/`** implements the domain interfaces and may depend on Android, Play Services and libsodium. It must not import `feature/`, `service/` or `NexaApp`: app-level state such as the device ID and active user arrives through constructor lambdas (see `NearbyService`).
- **`NexaApp` and `service/`** form the app shell. They may use concrete `data/` classes through `AppModule`.

**Known cycle:** `NearbyService` and `DTNMessageManager` reference each other. Both live in `data/network`, so the cycle stays inside the data layer.

## Repository interfaces

| Interface | Implemented by | Purpose |
|---|---|---|
| `AccountRepository` | `DatabaseRepository` | Registration, login, current user, profile and password, logout, active owner id |
| `PeerRepository` | `DatabaseRepository` | Persisted peer profiles and trust |
| `MessageRepository` | `DatabaseRepository` | Stored conversation history |
| `SettingsRepository` | `SessionManager` | Remember-me, active session and messaging security mode |
| `IdentityRepository` | `KeyManager` | Device key pair, peer and group keys, handshake state |
| `NetworkingRepository` | `NearbyService` | Discovery, connections and peer flows, independent of transport |

Default argument values live on the interface methods (Kotlin forbids them on overrides).

## Wiring a new implementation

1. Add or extend the interface in `core/domain/repository/`.
2. Implement it in the matching `data/` folder.
3. Expose it in `di/AppModule.kt`: keep the concrete instance `by lazy`, and add a domain-typed getter for features.
4. In the screen, take it from `AppModule`, for example `private val peers = AppModule.peerRepository`.

`AppModule` gets its `Context` from `NexaApp.getInstance()`, so it is safe from any point after the Application is constructed.

## NEXA design principles

1. **Relay blindness:** relays handle DTN bundles without ever seeing the peer or message plaintext.
2. **SSI dominance:** fingerprints are the only identifiers. No names, no IPs.
3. **Strategy pattern:** transport and routing are pluggable (BLE / Wi-Fi Direct / Tor) behind `NetworkingRepository`.
4. **Engine isolation:** business rules in `core/domain` never touch Android Bluetooth or Keystore APIs.

## Values that must never change

These are wire or storage contracts, not code names. Renaming a package is safe; changing any of these is not:
- Nearby service ID: `AppModule.NEARBY_SERVICE_ID` = `"com.example.nexausingnearby.SERVICE_ID"`.
- Database `nexa_local.db`; prefs files `NexaPrefs`, `nexa_session` and `nexa_secure_keys`.
- The `NEXA_HANDSHAKE|` and `NEXA_HEARTBEAT|` prefixes, and the DTN bundle JSON keys.
- Enum constant names stored in the database or sent on the wire: `PeerVisibility`, `MessageMode`, `MessagingSecurityMode`.
