# NEXA Design Doc

## 1) Overview
NEXA is an Android peer‑to‑peer messaging app designed to operate without central servers. It relies on **Nearby Connections** for short‑range discovery and transport, augmented by a **DTN (delay‑tolerant networking) layer** to route messages when direct connectivity is unavailable. Messages and peer state are stored locally for resilience, and an optional **trusted messaging mode** enables encryption for sensitive exchanges.

## 2) Goals
- **Offline‑first** local messaging between nearby devices.
- **Seamless mesh routing** via DTN when peers are not directly reachable.
- **Optional end‑to‑end protection** using libsodium.
- **Simple UX** for discovery, chat, and QR onboarding.

## 3) Non‑Goals
- Cloud synchronization or server‑side delivery guarantees.
- Multi‑device account roaming.
- Full contact discovery over the internet.

## 4) Architecture

### 4.1 Application Lifecycle
**`Nexa` (Application)** is the entry point. It:
- Generates/loads device ID.
- Initializes crypto keys.
- Initializes Nearby services **after** permissions are granted.
- Provides access to the DTN manager and Nearby service.
- Seeds the signed-in account from the session prefs and checks it against the database in the
  background (`ownerReconciled`), so no database work blocks app start.

### 4.2 Data Layer
Local storage is a Room database, `NexaDatabase` (file `nexa_local.db`, schema version 9), with
four tables: `users`, `peers`, `messages` and `dtn_pending`.

- **Access:** screens and services use `DatabaseRepository`, a facade over suspend-only DAOs
  (`UserDao`, `PeerDao`, `MessageDao`, `PendingBundleDao`). Room never runs queries on the main thread.
- **Owner scoping:** each local account only sees its own peers and messages. `peers` is keyed by
  `(owner_user_id, device_id)`. The signed-in account id is cached in `OwnerSession.shared`, shared
  by every repository instance.
- **Peer updates** are partial merges (`PeerMerge`): fields a caller doesn't know are kept, and
  trust is dropped if a peer presents a different public key.
- **Migrations:** v8 (the old SQLiteOpenHelper schema) → v9 is a data-preserving table rebuild
  (`Migration8To9`). Databases older than v8 are recreated. Downgrades fail rather than drop data.
  Schemas are exported to `app/schemas/`.
- **Journal mode:** not WAL, because `allowBackup` has no backup rules for `-wal` files.

### 4.3 Comms Layer
