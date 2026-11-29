# Design Patterns Used (GoF)

This document maps GoF patterns to Kotlin production code under `app/src/main/java/com/asylo/nexa`. See [ARCHITECTURE.md](ARCHITECTURE.md) for the package layout.

## Pattern Catalog

### Creational
| Pattern | Where | Explanation |
| --- | --- | --- |
| Singleton | `app/src/main/java/com/asylo/nexa/NexaApp.kt`<br>`app/src/main/java/com/asylo/nexa/data/local/AppDatabase.kt`<br>`app/src/main/java/com/asylo/nexa/data/network/dtn/DTNConfig.kt`<br>`app/src/main/java/com/asylo/nexa/core/permissions/PermissionUtils.kt`<br>`app/src/main/java/com/asylo/nexa/core/domain/util/ProfileUtils.kt` | Single shared instance or access point for app-wide state or utilities. |
| Service Locator (composition root) | `app/src/main/java/com/asylo/nexa/di/AppModule.kt` | Lazily builds each data-layer singleton once and hands feature screens domain interfaces. |
| Factory Method | `app/src/main/java/com/asylo/nexa/data/messaging/MessageCenter.kt` | Creation function centralizes construction and enforces invariants before returning an instance. |

### Structural
| Pattern | Where | Explanation |
| --- | --- | --- |
| Adapter | `app/src/main/java/com/asylo/nexa/feature/conversations/ChatListAdapter.kt`<br>`app/src/main/java/com/asylo/nexa/feature/chat/MessageAdapter.kt`<br>`app/src/main/java/com/asylo/nexa/feature/networking/NearbyPeersAdapter.kt` | Adapters translate domain data into RecyclerView rows. |
| Facade | `app/src/main/java/com/asylo/nexa/NexaApp.kt`<br>`app/src/main/java/com/asylo/nexa/data/network/nearby/NearbyService.kt`<br>`app/src/main/java/com/asylo/nexa/data/repository/DatabaseRepository.kt`<br>`app/src/main/java/com/asylo/nexa/data/crypto/KeyManager.kt`<br>`app/src/main/java/com/asylo/nexa/data/crypto/EncryptionService.kt`<br>`app/src/main/java/com/asylo/nexa/data/local/SessionManager.kt`<br>`app/src/main/java/com/asylo/nexa/feature/identity/QRCodeGenerator.kt` | Simplified interface over complex subsystems (Nearby, DB, crypto, prefs, QR). |

### Behavioral
| Pattern | Where | Explanation |
| --- | --- | --- |
| Strategy | `app/src/main/java/com/asylo/nexa/core/domain/repository/NetworkingRepository.kt` (implemented by `app/src/main/java/com/asylo/nexa/data/network/nearby/NearbyService.kt`) | Features depend on the transport-neutral interface, so BLE/Wi-Fi Direct/Tor transports can be swapped in. |
| Observer | `app/src/main/java/com/asylo/nexa/data/network/nearby/NearbyService.kt`<br>`app/src/main/java/com/asylo/nexa/data/network/dtn/DTNMessageManager.kt`<br>`app/src/main/java/com/asylo/nexa/data/messaging/EnhancedMsgHandler.kt`<br>`app/src/main/java/com/asylo/nexa/data/messaging/MessageCenter.kt`<br>`app/src/main/java/com/asylo/nexa/service/NexaMessagingService.kt`<br>`app/src/main/java/com/asylo/nexa/feature/networking/HomeActivity.kt`<br>`app/src/main/java/com/asylo/nexa/feature/conversations/ChatsActivity.kt`<br>`app/src/main/java/com/asylo/nexa/feature/chat/ChatActivity.kt` | StateFlow/SharedFlow or callbacks notify subscribers of state or message events. |
| Mediator | `app/src/main/java/com/asylo/nexa/data/network/dtn/DTNMessageManager.kt`<br>`app/src/main/java/com/asylo/nexa/data/messaging/MessageCenter.kt`<br>`app/src/main/java/com/asylo/nexa/service/NexaMessagingService.kt` | Central coordinators route messages between components to reduce direct coupling. |
| Template Method | `app/src/main/java/com/asylo/nexa/NexaApp.kt`<br>`app/src/main/java/com/asylo/nexa/data/local/AppDatabase.kt`<br>`app/src/main/java/com/asylo/nexa/feature/networking/HomeActivity.kt`<br>`app/src/main/java/com/asylo/nexa/feature/conversations/ChatsActivity.kt`<br>`app/src/main/java/com/asylo/nexa/feature/chat/ChatActivity.kt`<br>`app/src/main/java/com/asylo/nexa/feature/onboarding/LoginActivity.kt`<br>`app/src/main/java/com/asylo/nexa/feature/settings/SettingsActivity.kt`<br>`app/src/main/java/com/asylo/nexa/feature/onboarding/SignUpActivity.kt`<br>`app/src/main/java/com/asylo/nexa/feature/identity/QRCodeActivity.kt`<br>`app/src/main/java/com/asylo/nexa/feature/identity/ProfileActivity.kt`<br>`app/src/main/java/com/asylo/nexa/service/NexaMessagingService.kt` | Android framework defines lifecycle skeleton; subclasses override hooks to customize steps. |

## Multi-pattern Cases
| File | Patterns | Explanation |
| --- | --- | --- |
| `app/src/main/java/com/asylo/nexa/NexaApp.kt` | Singleton, Facade, Template Method | Application singleton exposes subsystem accessors (Facade) while participating in lifecycle callbacks. |
| `app/src/main/java/com/asylo/nexa/data/messaging/MessageCenter.kt` | Factory Method, Mediator, Observer | Factory creates validated instances; the class mediates between DTN and persistence and emits message events. |
| `app/src/main/java/com/asylo/nexa/data/network/dtn/DTNMessageManager.kt` | Mediator, Observer | Coordinates routing between peers and publishes delivery state. |
| `app/src/main/java/com/asylo/nexa/service/NexaMessagingService.kt` | Template Method, Mediator, Observer | LifecycleService hooks manage startup while the service mediates messaging and re-emits events. |
| `app/src/main/java/com/asylo/nexa/data/local/AppDatabase.kt` | Singleton, Template Method | Singleton database helper overriding framework lifecycle methods. |
| `app/src/main/java/com/asylo/nexa/data/network/nearby/NearbyService.kt` | Facade, Observer | Wraps Nearby Connections and publishes peer state via flows and callbacks. |
| `app/src/main/java/com/asylo/nexa/feature/networking/HomeActivity.kt` | Template Method, Observer | Activity lifecycle plus peer stream collection. |
| `app/src/main/java/com/asylo/nexa/feature/conversations/ChatsActivity.kt` | Template Method, Observer | Activity lifecycle plus peer stream collection. |
| `app/src/main/java/com/asylo/nexa/feature/chat/ChatActivity.kt` | Template Method, Observer | Activity lifecycle plus message stream collection. |

## File-by-file Classification
| File | Pattern(s) | Notes |
| --- | --- | --- |
| `app/src/main/java/com/asylo/nexa/di/AppModule.kt` | Singleton, Service Locator | Manual DI: owns the data-layer singletons. |
| `app/src/main/java/com/asylo/nexa/core/domain/repository/*.kt` | Strategy (interfaces) | Domain contracts implemented in `data/`. |
| `app/src/main/java/com/asylo/nexa/core/domain/model/AccountResults.kt` | None | Sealed result types for account operations. |
| `app/src/main/java/com/asylo/nexa/data/network/dtn/MessageMode.kt`<br>`app/src/main/java/com/asylo/nexa/data/network/dtn/DTNMessageState.kt` | None | DTN routing/delivery enums (split out of the old `DTNMessage.kt`). |
| `app/src/main/java/com/asylo/nexa/NexaApp.kt` | Singleton, Facade, Template Method | Application singleton that exposes subsystem accessors and overrides lifecycle hooks. |
| `app/src/main/java/com/asylo/nexa/data/messaging/EnhancedMsgHandler.kt` | Observer | Registers DTN callbacks and forwards results to consumers. |
| `app/src/main/java/com/asylo/nexa/data/messaging/MessageCenter.kt` | Factory Method, Mediator, Observer | Central message coordinator and event emitter. |
| `app/src/main/java/com/asylo/nexa/core/permissions/PermissionUtils.kt` | Singleton | Kotlin object consolidating permission sets. |
| `app/src/main/java/com/asylo/nexa/core/domain/model/MessagingSecurityMode.kt` | None | Enum defining messaging security modes. |
| `app/src/main/java/com/asylo/nexa/data/crypto/KeyManager.kt` | Facade | Simplifies key storage and crypto operations. |
| `app/src/main/java/com/asylo/nexa/data/crypto/EncryptionService.kt` | Facade | Simplifies libsodium crypto API usage. |
| `app/src/main/java/com/asylo/nexa/feature/identity/QRCodeGenerator.kt` | Facade | Simplifies ZXing QR generation and verification. |
| `app/src/main/java/com/asylo/nexa/core/domain/util/ProfileUtils.kt` | Singleton | Stateless profile formatting helpers. |
| `app/src/main/java/com/asylo/nexa/data/local/SessionManager.kt` | Facade | Simplified interface to SharedPreferences session data. |
| `app/src/main/java/com/asylo/nexa/feature/chat/ChatActivity.kt` | Template Method, Observer | Activity lifecycle plus message stream collection. |
| `app/src/main/java/com/asylo/nexa/feature/networking/HomeActivity.kt` | Template Method, Observer | Activity lifecycle plus Nearby flows collection. |
| `app/src/main/java/com/asylo/nexa/feature/groups/GroupActivity.kt` | None | Placeholder Activity with no overrides yet. |
| `app/src/main/java/com/asylo/nexa/feature/identity/QRCodeActivity.kt` | Template Method | Activity lifecycle overrides (`onCreate`, `onActivityResult`, `onDestroy`). |
| `app/src/main/java/com/asylo/nexa/feature/identity/ProfileActivity.kt` | Template Method | Activity lifecycle overrides (`onCreate`). |
| `app/src/main/java/com/asylo/nexa/feature/onboarding/LoginActivity.kt` | Template Method | Activity lifecycle overrides (`onCreate`, `onStart`). |
| `app/src/main/java/com/asylo/nexa/feature/settings/SettingsActivity.kt` | Template Method | Activity lifecycle overrides (`onCreate`, `onResume`). |
| `app/src/main/java/com/asylo/nexa/feature/onboarding/SignUpActivity.kt` | Template Method | Activity lifecycle overrides (`onCreate`, `onBackPressed`). |
| `app/src/main/java/com/asylo/nexa/feature/conversations/ChatsActivity.kt` | Template Method, Observer | Activity lifecycle plus Nearby flows collection. |
| `app/src/main/java/com/asylo/nexa/data/network/nearby/NearbyService.kt` | Facade, Observer | Wrapper around Nearby Connections with observable state. |
| `app/src/main/java/com/asylo/nexa/data/local/AppDatabase.kt` | Singleton, Template Method | SQLiteOpenHelper singleton with `onCreate` and `onUpgrade`. |
| `app/src/main/java/com/asylo/nexa/data/repository/DatabaseRepository.kt` | Facade | High-level data access API over AppDatabase. |
| `app/src/main/java/com/asylo/nexa/data/network/dtn/DTNMessageManager.kt` | Mediator, Observer | Routes bundles and exposes delivery status. |
| `app/src/main/java/com/asylo/nexa/data/network/dtn/DTNBundle.kt` | None | Data types for DTN bundles and metadata. |
| `app/src/main/java/com/asylo/nexa/data/network/dtn/DTNConfig.kt` | Singleton | Kotlin object holding shared DTN configuration constants. |
| `app/src/main/java/com/asylo/nexa/core/domain/model/UserEntity.kt` | None | Data class for user records. |
| `app/src/main/java/com/asylo/nexa/core/domain/model/StoredMessageEntity.kt` | None | Data class for stored message records. |
| `app/src/main/java/com/asylo/nexa/data/local/entity/PendingBundleEntity.kt` | None | Data class for pending bundle records. |
| `app/src/main/java/com/asylo/nexa/core/domain/model/PeerVisibility.kt` | None | Enum for peer visibility values. |
| `app/src/main/java/com/asylo/nexa/core/domain/model/PeerProfile.kt` | None | Data class for peer profiles. |
| `app/src/main/java/com/asylo/nexa/core/domain/model/PeerEntity.kt` | None | Data class for discovered peers. |
| `app/src/main/java/com/asylo/nexa/core/domain/model/MessageEntity.kt` | None | Data class for message payloads and helpers. |
| `app/src/main/java/com/asylo/nexa/core/domain/model/GroupEntity.kt` | None | Data class for group metadata and helpers. |
| `app/src/main/java/com/asylo/nexa/feature/conversations/Chat.kt` | None | UI model for conversation previews. |
| `app/src/main/java/com/asylo/nexa/feature/chat/Message.kt` | None | UI model for message rows. |
| `app/src/main/java/com/asylo/nexa/feature/networking/NearbyPeerItem.kt` | None | UI model for nearby peer list entries. |
| `app/src/main/java/com/asylo/nexa/feature/networking/NearbyPeersAdapter.kt` | Adapter | RecyclerView adapter for nearby peers. |
| `app/src/main/java/com/asylo/nexa/feature/chat/MessageAdapter.kt` | Adapter | RecyclerView adapter for message bubbles. |
| `app/src/main/java/com/asylo/nexa/feature/conversations/ChatListAdapter.kt` | Adapter | RecyclerView adapter for chat list rows. |
| `app/src/main/java/com/asylo/nexa/service/NexaMessagingService.kt` | Template Method, Mediator, Observer | Service lifecycle hooks plus message routing and event streaming. |
