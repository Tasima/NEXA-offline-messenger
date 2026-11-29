# NEXA Compose redesign: synthesized implementation blueprint

## 0. What I re-checked in the working tree

**Confirmed against code:**
- F1: `NexaApp.kt:146-149` returns early when `nearbyServiceStarted` is set, so `startNearbyServices()` and `ensureMessagingServiceStarted()` (`:163-164`) are skipped.
- S1: `KeyManager.getOrDeriveSharedKey` (`:179-185`) returns the cached `peer_shared_` key before it looks at the public key.
- S2/F5: `EnhancedMsgHandler.getSharedKey` (`:200-205`) falls back to `getPeerKey`, which generates a random key (`KeyManager:190-205`).
- F4: the handshake passes `visibility = OPEN` and a possibly null `publicKey` into a CONFLICT_REPLACE upsert (`NearbyService:766-781`).
- D6/S5: cleanup (`DTNMessageManager:653-669`) sets FAILED whatever the state. `fanOutToPeers` can still mark an IN_MESH bundle DELIVERED (`:283-288`).
- F16: `res/values/styles.xml:4` defines `Theme.Nexa` (AppCompat parent) and nothing references it. The manifest uses `Theme.LoginScreen` (`theme.xml`, M3 DayNight).
- F15: legacy vectors use `android:tint="?attr/colorControlNormal"`. `ic_chat.xml` has a black fill and no tint.
- F17: `LoginActivity:111-116` has a `currentUser?.id == rememberedId` check.
- C-A2.6: outgoing messages are stored with `payloadType=0` (`NexaMessagingService:243`), incoming ones with `bundle.messageType=1` (`DTNConfig.TYPE_P2P_MESSAGE`).
- Contrast ratios: I recomputed all of them (python, nothing written to disk). The spec reviewer's numbers are correct.
- Git: 78 files are staged. The working tree also holds an unstaged wrapper (8.14.8; it drops `validateDistributionUrl` and `networkTimeout`), an unstaged foojay 0.10.0 line, an untracked `gradle/gradle-daemon-jvm.properties` (JetBrains 21), and modified `.idea/*`.

**New issue none of the reviewers flagged:**
- **N1. Duplicate KeyManager and DatabaseRepository instances.** `NearbyService` builds its own `KeyManager(context)` (`:72`) and `DatabaseRepository(context)` (`:73`). `EnhancedMsgHandler` uses `AppModule.keyManager`. Each `KeyManager` has its own `keyCache` (`KeyManager:36`). So a new `peer_pub_` key stored by the handshake can stay stale in the cache of the instance that actually encrypts.
  - Fix: inject the AppModule singletons into `NearbyService`.
  - This is a prerequisite for the key-change revoke (S1/F4) and for fixing the owner-cache split (F3).

---

## 1. Target architecture

**Package layout** (under `app/src/main/java/com/asylo/nexa/`)
```
NexaApp.kt  MainActivity.kt
shell/        NexaRoot, AuthGateViewModel, SessionViewModelStoreOwner, OnboardingGraph, MainGraph,
              OnboardingEntryProvider, MainEntryProvider, NavigationState(+Navigator), DeepLinkHandler,
              StatusBarViewModel, StatusBarMapper(pure), NexaMeshController, MeshAutoStart, ScreenSecurityEffect
core/navigation/  NexaRoute, TopLevelDestination, NotificationRoute, ScanResult   (ActivityTransitions.kt deleted)
core/designsystem/ theme/{Color,NexaColors,ColorScheme,Type,Shape,Dimens,Motion,Theme}.kt
                   icon/NexaIcons.kt  component/{NexaButton,NexaCard,NexaTopBar,NexaTextField,NexaModalBottomSheet,
                   NexaConfirmDialog,NexaSnackbarHost,FingerprintText,PeerAvatar,TrustChip,PresenceLabel,
                   NotAvailable,EmptyState,SectionHeader,SettingsRow,HoldToConfirmButton,NavigationColors}.kt
                   component/statusbar/{StatusBarModels,GlobalStatusBar,PowerProfileIndicator,
                   ConnectivityIndicators,BatteryImpactIndicator,LastContactLabel}.kt
                   component/ephemeral/{TtlIndicator,EphemeralText,DeliveryStateIcon}.kt  preview/NexaPreviews.kt
core/ui/      UiText, ObserveAsEvents, Ticker(rememberNow), RelativeTime, SensitiveClipboard, image/AvatarDecoder
core/permissions/ PermissionUtils(+notifications), PermissionState, PermissionGate
core/domain/{model,repository,util}   (pure Kotlin, no Android imports)
data/{crypto,local,messaging,network/{dtn,nearby},repository,session,device}
feature/onboarding/{welcome,auth,ghost,permissions}  feature/conversations  feature/chat(+component,info)
feature/peers(PeerDetail,VerifyPeer)  feature/networking(Nearby)  feature/controlpanel(ControlPanel,RelayQueue)
feature/identity(You,QRCodeGenerator, scanner/, finddevice/, profile/)  feature/settings  feature/safety
feature/groups  feature/about
service/NexaMessagingService.kt   di/AppModule.kt
```
The Omerta file names map to `core/designsystem` (Color, Type, Theme, GlobalStatusBar, NexaButton, NexaCard, DeliveryStateIcon, TtlIndicator, EphemeralText). `StandardOnboardingScreen.kt` lives in `feature/onboarding/auth` and `ChatScreen.kt` in `feature/chat`.

**Dependency rules** (update `docs/ARCHITECTURE.md`):
- `shell` may depend on `feature`.
- `feature` may depend on `core/{domain,designsystem,ui,permissions,navigation-free}` and the domain-typed `AppModule` getters.
- Features take navigation lambdas and never import routes.
- `core/designsystem` takes only its own UI enums and models; it never imports `core/domain`.
- `data` never imports `NexaApp`, `feature` or `service`; it gets app hooks through constructor lambdas.

**MainActivity:** `ComponentActivity`, launched `singleTop`.
- `installSplashScreen()`, kept on screen while the session is `Loading`.
- `enableEdgeToEdge(SystemBarStyle.dark(TRANSPARENT), SystemBarStyle.dark(TRANSPARENT))`.
- Deep links are parsed in `onCreate` and in `addOnNewIntentListener`, and handed to `AuthGateViewModel`.
- `setContent { NexaRoot(authGate) }`.

**Navigation 3**
- Signed out: one back stack, `rememberSerializable(serializer = NavBackStackSerializer(NexaRoute.serializer())) { NavBackStack<NexaRoute>(Welcome) }`. Fallback: `rememberNavBackStack`, which is NavKey-typed.
- Signed in: the nav3-recipes multiple-stacks `NavigationState`, with one stack per tab.
- Entry decorators, in this order:
  1. `rememberSaveableStateHolderNavEntryDecorator()`
  2. `rememberViewModelStoreNavEntryDecorator(viewModelStoreOwner = sessionOwner)`
- `NavDisplay` uses `MaterialTheme.motionScheme` specs. `predictivePopTransitionSpec` takes `(Int)` (verified by F).

**Session-scoped ViewModels (F2 fix)**
- `AuthGateViewModel` is Activity-scoped and holds `Map<userId, ViewModelStore>`. It clears the store on sign-out and in `onCleared()`.
- `SessionViewModelStoreOwner` implements `ViewModelStoreOwner` and `HasDefaultViewModelProviderFactory`, delegating the factory and creation extras to the Activity.
- `MainGraph` is wrapped in `key(userId)`.

**ViewModel convention**
- Each feature has `XxxRoute.kt` (stateful), `XxxScreen.kt` (stateless and previewable), `XxxViewModel.kt` and `XxxUiState.kt`, each file at most 400 lines.
- State: `StateFlow<@Immutable UiState>` via `stateIn(viewModelScope, WhileSubscribed(5_000), initial)`.
- Input: `sealed interface XxxAction` plus `onAction()`.
- One-shot events: `Channel<XxxEvent>(BUFFERED).receiveAsFlow()`, collected with `ObserveAsEvents` (`repeatOnLifecycle(STARTED)`, `Main.immediate`).
- Strings: `UiText` (Res / Plural / Raw). No `Context` inside a ViewModel.
- UI state holds UI models only. Never `MessageEntity` (its `equals` throws), `UserEntity`/`PeerProfile`, or a `ByteArray`.
- `TextFieldState` is owned by the ViewModel and observed through `snapshotFlow`. Passwords are never saved.
- `createSavedStateHandle()` per entry is UNVERIFIED with the custom owner. Fallback: pass arguments explicitly and keep drafts in `rememberSaveable`.

**DI:** manual `viewModelFactory { initializer { XViewModel(AppModule.<domain getters>, createSavedStateHandle()) } }`. Constructors take only domain interfaces, so tests pass fakes.
- New `AppModule` members:
  - `appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)`
  - lazies: `ghostCredentialStore`, `uiPreferences`, `sessionController`, `messagingEngine`, `deviceStatusRepo`, `meshController`
  - domain getters: `sessionRepository`, `messagingRepository`, `deviceStatusRepository`, `meshController`, `uiPreferencesRepository`
  - `deviceIdProvider`
- `NearbyService` is constructed with `keyManager = keyManager, databaseRepository = databaseRepository` (N1).

---

## 2. Toolchain and build

**`gradle/libs.versions.toml`** (new)
```toml
[versions]
agp = "9.5.3"                 # newest 9.5.x that resolves (notes page lists 9.5.1; Maven 9.5.3)
kotlin = "2.2.21"             # root compose/serialization plugins align built-in KGP (verified by F)
composeBom = "2026.11.01"     # ui 1.13.0, material3 1.5.0, adaptive 1.3.0
activityCompose = "1.13.0"
lifecycle = "2.11.1"
core = "1.19.1"
coreSplashscreen = "1.2.0"
navigation3 = "1.2.2"
kotlinxSerialization = "1.9.0"
coroutines = "1.10.2"         # UNVERIFIED newest
playServicesNearby = "19.3.0"
zxingEmbedded = "4.3.0"
zxingCore = "3.5.3"
securityCrypto = "1.1.0-alpha06"   # do not bump (nexa_secure_keys behaviour)
lazysodium = "5.2.0"
jna = "5.17.0"
libsodiumJni = "2.0.2"
junit = "4.13.2"
orgJson = "20240303"
robolectric = "4.18.1"
androidxTestCore = "1.7.0"         # UNVERIFIED
androidxTestExtJunit = "1.3.0"     # UNVERIFIED
roborazzi = "1.79.0"               # P7 trial only
# legacy, P1 to P6 only (removed in P7); bumped in P1 to coexist with activity 1.13: versions UNVERIFIED
appcompat = "1.7.1"
material = "1.13.0"
constraintlayout = "2.1.4"
circleimageview = "3.1.0"
recyclerview = "1.3.1"

[libraries]
androidx-compose-bom = { module = "androidx.compose:compose-bom", version.ref = "composeBom" }
androidx-compose-ui = { module = "androidx.compose.ui:ui" }
androidx-compose-ui-graphics = { module = "androidx.compose.ui:ui-graphics" }
androidx-compose-foundation = { module = "androidx.compose.foundation:foundation" }
androidx-compose-material3 = { module = "androidx.compose.material3:material3" }
androidx-compose-material3-adaptive-navigation-suite = { module = "androidx.compose.material3:material3-adaptive-navigation-suite" }
androidx-compose-ui-tooling-preview = { module = "androidx.compose.ui:ui-tooling-preview" }
androidx-compose-ui-tooling = { module = "androidx.compose.ui:ui-tooling" }
androidx-compose-ui-test-junit4 = { module = "androidx.compose.ui:ui-test-junit4" }
androidx-compose-ui-test-manifest = { module = "androidx.compose.ui:ui-test-manifest" }
androidx-activity-compose = { module = "androidx.activity:activity-compose", version.ref = "activityCompose" }
androidx-lifecycle-runtime-compose = { module = "androidx.lifecycle:lifecycle-runtime-compose", version.ref = "lifecycle" }
androidx-lifecycle-viewmodel-compose = { module = "androidx.lifecycle:lifecycle-viewmodel-compose", version.ref = "lifecycle" }
androidx-lifecycle-viewmodel-navigation3 = { module = "androidx.lifecycle:lifecycle-viewmodel-navigation3", version.ref = "lifecycle" }
androidx-lifecycle-service = { module = "androidx.lifecycle:lifecycle-service", version.ref = "lifecycle" }
androidx-core = { module = "androidx.core:core", version.ref = "core" }
androidx-core-splashscreen = { module = "androidx.core:core-splashscreen", version.ref = "coreSplashscreen" }
androidx-navigation3-runtime = { module = "androidx.navigation3:navigation3-runtime", version.ref = "navigation3" }
androidx-navigation3-ui = { module = "androidx.navigation3:navigation3-ui", version.ref = "navigation3" }
androidx-security-crypto = { module = "androidx.security:security-crypto", version.ref = "securityCrypto" }
kotlinx-serialization-core = { module = "org.jetbrains.kotlinx:kotlinx-serialization-core", version.ref = "kotlinxSerialization" }
kotlinx-coroutines-android = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-android", version.ref = "coroutines" }
kotlinx-coroutines-test = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-test", version.ref = "coroutines" }
play-services-nearby = { module = "com.google.android.gms:play-services-nearby", version.ref = "playServicesNearby" }
zxing-android-embedded = { module = "com.journeyapps:zxing-android-embedded", version.ref = "zxingEmbedded" }
zxing-core = { module = "com.google.zxing:core", version.ref = "zxingCore" }
lazysodium-android = { module = "com.goterl:lazysodium-android", version.ref = "lazysodium" }
jna = { module = "net.java.dev.jna:jna", version.ref = "jna" }
libsodium-jni-aar = { module = "com.github.joshjdevl.libsodiumjni:libsodium-jni-aar", version.ref = "libsodiumJni" }
junit = { module = "junit:junit", version.ref = "junit" }
org-json = { module = "org.json:json", version.ref = "orgJson" }
robolectric = { module = "org.robolectric:robolectric", version.ref = "robolectric" }
androidx-test-core = { module = "androidx.test:core", version.ref = "androidxTestCore" }
androidx-test-ext-junit = { module = "androidx.test.ext:junit", version.ref = "androidxTestExtJunit" }
legacy-appcompat = { module = "androidx.appcompat:appcompat", version.ref = "appcompat" }
legacy-material = { module = "com.google.android.material:material", version.ref = "material" }
legacy-constraintlayout = { module = "androidx.constraintlayout:constraintlayout", version.ref = "constraintlayout" }
legacy-circleimageview = { module = "de.hdodenhof:circleimageview", version.ref = "circleimageview" }
legacy-recyclerview = { module = "androidx.recyclerview:recyclerview", version.ref = "recyclerview" }
# NEVER: androidx.compose.material:material-icons-extended (frozen) -> Material Symbols XML

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
kotlin-serialization = { id = "org.jetbrains.kotlin.plugin.serialization", version.ref = "kotlin" }
```

**Root `build.gradle.kts`**
```kotlin
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
```

**`app/build.gradle.kts`** (end state after P7)
```kotlin
plugins { alias(libs.plugins.android.application); alias(libs.plugins.kotlin.compose); alias(libs.plugins.kotlin.serialization) }
android {
    namespace = "com.asylo.nexa"
    compileSdk { version = release(37) { minorApiLevel = 1 } }   // UNVERIFIED module form; fallback: compileSdk = 37; compileSdkMinor = 1
    defaultConfig {
        applicationId = "com.example.nexausingnearby"            // CONTRACT
        minSdk = 24; targetSdk = 36                               // 35 until P6 cutover
        versionCode = 2; versionName = "2.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildTypes { release { isMinifyEnabled = false; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro") } }
    buildFeatures { compose = true }                              // viewBinding removed in P7
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
    testOptions { unitTests { isIncludeAndroidResources = true } }
}
// no kotlin{} jvmTarget block (defaults to targetCompatibility under built-in Kotlin)
dependencies {
    val bom = platform(libs.androidx.compose.bom)
    implementation(bom); testImplementation(bom); androidTestImplementation(bom)
    implementation(libs.androidx.core); implementation(libs.androidx.core.splashscreen); implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose); implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3); implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.navigation3.runtime); implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.compose.ui); implementation(libs.androidx.compose.ui.graphics); implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3); implementation(libs.androidx.compose.material3.adaptive.navigation.suite)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling); debugImplementation(libs.androidx.compose.ui.test.manifest)
    implementation(libs.kotlinx.serialization.core); implementation(libs.kotlinx.coroutines.android)
    implementation(libs.play.services.nearby); implementation(libs.zxing.android.embedded); implementation(libs.zxing.core)
    implementation(libs.androidx.security.crypto); implementation(libs.lazysodium.android); implementation(libs.jna); implementation(libs.libsodium.jni.aar)
    testImplementation(libs.junit); testImplementation(libs.org.json); testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric); testImplementation(libs.androidx.test.core); testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit); androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}
// keep the existing tasks.withType<Test> listener block (:84-110) verbatim
```

**Interim build state (P1 to P6)**
- Kept: `libs.legacy.*` and `viewBinding = true`.
- Removed in P1:
  - the force block (`:51-56`) and core-ktx 1.12 (`:59`)
  - `activity-ktx` (covered by activity-compose)
  - `lifecycle-*-ktx` (merged into the base artifacts) and `lifecycle-process` (unused)
- espresso stays until P7.

**`settings.gradle.kts`, wrapper, properties**
- foojay → `1.0.0`. Re-add it explicitly in P1, because the 0.10.0 line is not committed. Whether 1.0.0 is required for Gradle 9 is UNVERIFIED; let the build decide.
- Wrapper: run `./gradlew wrapper --gradle-version 9.6.0`, which sets `distributionUrl=…gradle-9.6.0-bin.zip`, plus add `distributionSha256Sum`, `validateDistributionUrl=true` and `networkTimeout=10000`.
- `gradle-daemon-jvm.properties`: regenerate with `./gradlew updateDaemonJvm --jvm-version=21` and commit it.
- `gradle.properties`: `org.gradle.jvmargs=-Xmx4g -Dfile.encoding=UTF-8` and `android.suppressUnsupportedCompileSdk=37.1`.
  - Keep `useAndroidX`, `nonTransitiveRClass` and `kotlin.code.style`.
  - Do **not** enable the configuration cache; the test listener's compatibility is UNVERIFIED.
  - Do **not** set `android.builtInKotlin=false` or `android.newDsl=false`.

**Fallbacks** (if AGP 9.5 with compileSdk 37.1 fails `checkAarMetadata` or the suppress property does not cover a minor API level)

| Fallback | AGP | compileSdk | BOM / material3 | Other versions | Notes |
|---|---|---|---|---|---|
| F1 (preferred) | 9.5.x | 37 | 2026.09.00 (material3 1.4) | lifecycle, activity, core and Nav3 unchanged | Expressive APIs need `@OptIn(ExperimentalMaterial3ExpressiveApi::class)`, in `Theme.kt` only. Drop `motionScheme` if it is missing. |
| F2 | 9.6 preview, if it supports 37.1 | 37.1 | 2026.11.01 | root plugin pin still controls KGP | Not for main. |
| F3 (last resort) | 8.13.2 + `org.jetbrains.kotlin.android` | 36.1 | 2026.06.01 | activity-compose **1.12.4**, lifecycle 2.10.0, core 1.17.0, Nav3 1.2.2 | `lifecycle-viewmodel-navigation3` 2.10.x existence UNVERIFIED |

---

## 3. Design system

### 3.1 Tokens (`Color.kt` → `NexaPalette`; contrast measured against Black unless noted)

| Token | Hex | Role | Key contrast |
|---|---|---|---|
| Black | `#0A0A0C` | background; M3 `background` / `surface` | — |
| Surface | `#121215` | status bar, nav bar, sticky composer; M3 `surfaceContainer` | OnSurface 15.30 |
| SurfaceElevated (= SurfaceVariant) | `#1A1A1E` | cards, incoming bubble, **bottom sheets**; M3 `surfaceContainerHigh` / `surfaceVariant` | OnSurface 14.20, Muted 6.06 |
| SurfaceOverlay | `#222226` | dialogs, menus, snackbar, critical card; M3 `surfaceContainerHighest` / `surfaceBright` | OnSurface 12.97, Muted 5.54 |
| Primary | `#7C8CA8` | interactive, focus ring, ttlFresh | 5.82 |
| OnPrimary | `#0A0A0C` | label on Primary | 5.82 (white would be 3.40 ✗) |
| PrimaryContainer | `#2A3140` | outgoing bubble | OnSurface 10.66, Muted 4.55 |
| NeonBlue (Standard accent) | `#00D4FF` | Standard onboarding CTA, own-identity marker | 11.17; Black label 11.17 |
| NeonBlueContainer | `#08303A` | Standard identity chip | — |
| GhostViolet (Ghost accent) | `#A58CE0` | Ghost CTA, Ghost marker; M3 `tertiary` | 7.00; Black label 7.00; on SurfaceElevated 6.14; ΔE vs Primary 35.2 (deutan 22.6) |
| GhostVioletContainer | `#2E2840` | Ghost chip; M3 `tertiaryContainer` | accent on it 4.97 (UI only); OnSurface 11.5 |
| Success | `#5C9A6C` | delivered, connected, trusted, granted | 5.93; in bubble 3.90; label on fill = Black 5.93 |
| Warning | `#B89C5C` | queued, forwarded, low battery, power save, ttlAging | 7.49; in bubble 4.93 |
| Error | `#A85C5C` | Danger fill, error glyphs on dark surfaces | 4.10. **Icons and fills only**: fails as text on Surface/Elevated/Overlay; in bubble 2.70 ✗ |
| OnError | `#FFFFFF` | Danger label | 4.83 |
| ErrorText (= ttlCriticalOnContainer) | `#D08A8A` | error text; in-bubble error and critical glyphs and arcs | 7.24; Elevated 6.35; Overlay 5.80; PrimaryContainer 4.77 |
| ErrorContainer / OnErrorContainer | `#3A2222` / `#E8B4B4` | error banners | 8.11 |
| OnSurface | `#E8E8EC` | primary text | 16.19 |
| OnSurfaceMuted | `#9898A0` | secondary text | 6.91 |
| Outline | `#74747E` | Secondary button border, chip border, switch | 4.28; Elevated 3.75; Overlay 3.43 |
| OutlineVariant | `#2E2E34` | decorative dividers and ring track only | — |
| ttlFresh / ttlAging / ttlCritical | `#7C8CA8` / `#B89C5C` / `#A85C5C` | ring arcs | arc on track 3.97 / 5.11 / 2.79 ✗; in bubbles and over the track use `#D08A8A` (4.94) |
| Scrim | `#000000` at 60% | — | — |

**Rules**
- Primary and every state colour are identical in Standard and Ghost. Only `accent` / `accentContainer` swap.
- State colours appear only for connectivity, battery, delivery, TTL and trust.
- Charging uses OnSurface, not Success. Neutral placeholders never use Warning or Error.
- **Naming trap:** spec "Surface" = M3 `surfaceContainer`; M3 `surface` = Black. Document this in KDoc.
- Bottom sheets must use `NexaModalBottomSheet(containerColor = SurfaceElevated)`. The default `surfaceContainerLow` is 1.03:1 against Black, which is invisible.
- Focus: a 2dp Primary border (5.82) on clickable cards, rows, bubbles and the status bar.

**M3 `darkColorScheme` mapping**

| Role group | Assignment |
|---|---|
| primary | `#7C8CA8`, onPrimary `#0A0A0C`, primaryContainer `#2A3140`, onPrimaryContainer `#E8E8EC`, inversePrimary `#4A5874` |
| secondary | secondary `#8A93A6`, onSecondary `#0A0A0C`, secondaryContainer `#24282F` (nav indicator), onSecondaryContainer `#E8E8EC` |
| tertiary | `#A58CE0`, onTertiary `#0A0A0C`, tertiaryContainer `#2E2840`, onTertiaryContainer `#E8E8EC` |
| error | `#A85C5C`, onError `#FFFFFF`, errorContainer `#3A2222`, onErrorContainer `#E8B4B4` |
| background / surface | background and surface `#0A0A0C`, onBackground and onSurface `#E8E8EC`, surfaceVariant `#1A1A1E`, onSurfaceVariant `#9898A0`, surfaceTint `#0A0A0C` (no tonal tint) |
| containers | surfaceDim and containerLowest `#0A0A0C`, containerLow `#0F0F12`, container `#121215`, containerHigh `#1A1A1E`, containerHighest and surfaceBright `#222226` |
| outline / inverse | outline `#74747E`, outlineVariant `#2E2E34`, scrim `#000000`, inverseSurface `#E8E8EC`, inverseOnSurface `#121215` |
| fixed roles | set `*Fixed`, `*FixedDim`, `on*Fixed`, `on*FixedVariant` to the same values if the material3 1.5 `ColorScheme` exposes them (UNVERIFIED) |

### 3.2 Type (`FontFamily.Default`)
- **Spec styles:**
  - headlineMedium 20/28 Medium (screen titles, including the Chat title)
  - titleMedium 14/20 SemiBold
  - bodyLarge 15/22 Normal (message text)
  - bodyMedium 14/20 Normal
  - labelSmall 10/14 Medium, +0.4sp (non-essential metadata only)
- **Derived:**
  - display 32/28/24
  - headlineLarge 24, headlineSmall 18
  - titleLarge 18 SemiBold, titleSmall 13 SemiBold
  - bodySmall 12
  - labelLarge 14 Medium (buttons)
  - **labelMedium 12/16 Medium**: essential captions (Not sent, time left, nav labels, fingerprint subtitle)
- **`NexaTextStyles` (`LocalNexaTextStyles`), monospace:**
  - `mono` 13/18 Medium, +0.5sp: inline fingerprints, the minimum size for comparison
  - `monoSubtitle` 12/16: subtitles
  - `monoVerify` 20/28: VerifyPeer
  - Check that 0/D and 8/B are distinguishable on device.

### 3.3 Shapes, dimensions and motion
- **Shapes:** `Shapes(extraSmall 4, small 8 (Text button), medium 12 (buttons, cards), large 16, extraLarge 20 (dialogs))`.
- **Bubbles (RTL-aware):** outgoing `RoundedCornerShape(16,16,4,16)`; incoming `(16,16,16,4)`.
- **Dimensions:**
  - spacing 2/4/8/12/16/24/32
  - `statusBarMinHeight` 40
  - `buttonHeight` 52, `textButtonHeight` 44 (48dp touch target)
  - `minTouch` 48
  - icons 16/20/24
  - avatar 40/64, ttlRing 20
- **Motion (`NexaMotion(reduced, pulseMs=1000, rotationMs=2000, criticalPulseMs=800)`):**
  - `reduced` = in-app "Reduce motion" preference (System / On / Off, stored in `nexa_ui_prefs`), resolved as On, or System with `ANIMATOR_DURATION_SCALE == 0` (tracked by a `ContentObserver`), or `LocalInspectionMode`.
  - `ReducedMotionScheme : MotionScheme` returns `snap()` for all six specs. Implementing it is verified as allowed by F.
  - Every infinite animation checks `NexaTheme.motion.reduced`.

### 3.4 Theme
```kotlin
enum class NexaIdentityMode { Standard, Ghost }
@Composable fun NexaTheme(identityMode: NexaIdentityMode = Standard, reducedMotion: Boolean = rememberReducedMotion(), content: @Composable () -> Unit)
 -> CompositionLocalProvider(LocalNexaColors (Standard|Ghost), LocalNexaTextStyles, LocalNexaMotion) {
      MaterialExpressiveTheme(colorScheme = NexaDarkColorScheme /*fixed, never dynamic*/,
        motionScheme = if (reducedMotion) ReducedMotionScheme else MotionScheme.standard(),
        shapes = NexaShapes, typography = NexaTypography, content = content) }
object NexaTheme { val colors; val textStyles; val motion; val dimens }   // @ReadOnlyComposable getters
```
- `NexaColors` (`@Immutable`) fields:
  - surfaces: background, surface, surfaceElevated, surfaceOverlay
  - primary: primary, onPrimary, primaryContainer, onPrimaryContainer
  - accent: accent, onAccent, accentContainer
  - state: success, warning, error, onError, errorText, errorContainer, onErrorContainer
  - text and lines: onSurface, onSurfaceMuted, outline, outlineVariant
  - TTL: ttlFresh, ttlAging, ttlCritical, ttlCriticalOnContainer
  - bubbles: bubbleOutgoing, bubbleIncoming
  - focus, scrim, isGhost
- Ghost = Standard with `accent = #A58CE0`, `accentContainer = #2E2840`, `isGhost = true`.
- Onboarding hero moments may nest `MaterialTheme(motionScheme = MotionScheme.expressive())`.
- `GhostSetup` is always wrapped in `NexaTheme(Ghost)` (F46).

### 3.5 Component catalog
All components take `modifier` and ship `@NexaPreviews`: Pixel 7, `fontScale` 1.5 and 2.0, `ar` RTL, both identity modes, reduced motion on.

| File | Signature (abridged) | Behaviour, animation, a11y |
|---|---|---|
| NexaButton | `NexaButton(text, onClick, modifier, variant: NexaButtonVariant = Primary, enabled, loading, @DrawableRes leadingIcon?, containerColorOverride: Color?)` | Variants: Primary (fill, 12dp, 52dp); Secondary (1dp Outline); Danger (Error fill + white label); **Text** (= spec's "Ghost button", 8dp corners, 44dp visual / 48dp touch). Loading: 20dp spinner, width kept, clicks ignored, `stateDescription` "Loading". The override exists for NeonBlue / GhostViolet CTAs. |
| NexaCard | `NexaCard(modifier, onClick?, critical=false, contentPadding=16.dp, content: ColumnScope.()->Unit)` | Normal: SurfaceElevated, 0dp, 12dp. Critical: SurfaceOverlay + 4dp + 1dp OutlineVariant (recorded deviation; shadows don't read on black). |
| NexaTopBar | `NexaTopBar(title, modifier, subtitle?, subtitleMono=false, navigation: Back\|Close\|None, onNavigate, actions, scrollBehavior?, windowInsets = TopAppBarDefaults.windowInsets)` | headlineMedium. The shell consumes the status-bar inset when GlobalStatusBar is visible, so the default insets resolve correctly either way (F14). |
| NexaTextField / NexaSecureTextField | `TextFieldState`-based (`state, label, supportingText?, isError, trailing?, keyboardOptions, onKeyboardAction, lineLimits, inputTransformation?`) | `OutlinedSecureTextField` with a reveal toggle. Labels persistent. `semantics { error() }`. Autofill content types. |
| NexaModalBottomSheet | wraps `ModalBottomSheet` (`@ExperimentalMaterial3Api`) | SurfaceElevated container. Back dismisses. |
| NexaConfirmDialog | `(title, body, confirmLabel, dismissLabel, onConfirm, onDismiss, destructive=false, icon?)` | SurfaceOverlay. Destructive confirm = Danger button. |
| NexaSnackbarHost | `(hostState, modifier)` | SurfaceOverlay, OnSurface text, Primary action. |
| FingerprintText | `FingerprintText(fp: FingerprintUi, form: Short\|Verify\|Full, layout: Inline\|Grid, color, onCopy?)` | Short = 4 groups (16 hex); Verify = 8 groups (32 hex, 2×4); Full = 16 groups (64 hex, 4×4). Thin-space separators. Semantics spell each group ("7 F 3 A, …"). Visible 48dp copy button plus a custom action; copies are marked sensitive. |
| PeerAvatar | `PeerAvatar(seed: ByteArray?, photo: ImageBitmap?, size=40.dp, presence: Boolean?, ghost=false, initials: String?)` | Photo only for the local Standard user. Otherwise a 5×5 mirrored identicon, monochrome Primary on SurfaceOverlay (no state hues, S33). Initials if there is no key. Ghost adds a GhostViolet ring. KDoc: "recognition aid, not a security check". |
| PresenceLabel | `(state: Connected\|InRange\|Away(lastSeen)\|Connecting)` | 8dp dot **plus** text, never colour alone. |
| TrustChip | `TrustChip(level: Trusted\|Unverified\|Blocked, onClick?)` | `verified_user` + "Trusted by you" (Success); `gpp_maybe` + "Unverified" (muted); `block` + "Blocked" (ErrorText). 24dp pill, 48dp touch when clickable. |
| NotAvailable | `NotAvailableBadge()` ("Soon"), `NotAvailableBanner(title, body, icon=info)`, `NotAvailableScreen(title, body, onBack)` | Neutral colours. Copy rule: what is missing plus what not to assume. Disables the control only; text stays OnSurface/Muted (S26). |
| EmptyState | `(icon, title, body?, action?)` | — |
| SectionHeader | `(title)` | labelSmall upper-case muted, `heading()`. |
| SettingsRow | `(title, subtitle?, icon?, trailing: None\|Chevron\|Value(text)\|Switch(checked,onChange)\|Radio(selected), onClick?, enabled, notAvailable)` | Switch: `toggleable(role=Switch)` on the whole row. Radio: `selectable(role=RadioButton)` inside `selectableGroup`. |
| HoldToConfirmButton | `(text, onConfirmed, holdMillis=2000)` | Danger, 52dp, fill ring, haptic ticks. **A semantics `onClick` always opens a confirm dialog** (works for TalkBack, Switch Access and Voice Access). Announces 50% and done. |
| GlobalStatusBar | `GlobalStatusBar(state: StatusBarState, nowMillis, onClick)` | See below. |
| PowerProfileIndicator | `(state: PowerUi)` | Charging: `battery_charging_full`, OnSurface, "Charging". Saver: `energy_savings_leaf`, Warning, "Saver". Low (≤20%, on battery): `battery_alert`, Warning, "Low 14%". Critical (≤10%): `battery_alert`, Error glyph, ErrorText label. Normal: `battery_full`, muted, "Normal". Ghost: a `visibility_off` glyph in accent comes first. |
| ConnectivityIndicators | `(bt: LinkState, wifi: LinkState, tor: LinkState=Unavailable, connectedCount, override: NoAccess\|MeshOff?)` | Off: `bluetooth_disabled` / `wifi_off`, muted. Idle: base glyph, muted. Active: `bluetooth_searching` / `wifi_find` (UNVERIFIED symbol), OnSurface. Tor: `layers_clear`, full muted, labelled "Tor not available in this build". Connected count "·N" in Success text, hidden at 0. Override: `warning` + "No access" / "Mesh off" (Warning). |
| BatteryImpactIndicator | `(impact: Low\|Moderate\|High)` | **Shape-coded:** hollow muted / half OnSurface / filled Warning. Description says "estimated". |
| LastContactLabel | `(lastContactAt?, connectedCount, now)` | "now" / "3m" / "2h" / "—". Wording is "last contact", never "sync". |
| TtlIndicator | `TtlIndicator(consumed: () -> Float, remainingLabel: String, size=20.dp, stroke=2.dp, onContainer=false)`; pure `ttlPhaseOf(c)` | Fresh <0.5 (ttlFresh), Aging 0.5–0.8 (ttlAging), Critical >0.8 (ttlCritical; `#D08A8A` when `onContainer`), Expired ≥1. Canvas depletion arc, no track inside bubbles. Critical pulse = **stroke 2→3dp + alpha 1→0.7**, 800ms (static when reduced). `progressBarRangeInfo` plus `stateDescription` ("42 minutes left") via `derivedStateOf` at minute granularity. **Bind only to real relay windows.** |
| EphemeralText | `EphemeralText(text, consumed: () -> Float, style, color)`; pure `ephemeralAlpha/blur/colorFraction` | t = clamp((c−0.5)/0.5): alpha 1→0.3, blur 0→4dp (API 31+ `graphicsLayer.renderEffect`), colour → ttlCritical in the last 20%. API < 31: alpha plus colour only, no scrim. Semantics always carry the full text. **Used only on RelayQueue captions whose value is duplicated elsewhere; never on message bodies.** |
| DeliveryStateIcon | `DeliveryStateIcon(state: DeliveryIndicator, retrying: Boolean, onContainer=false, size=14.dp)` | Table below. |
| NexaIcon / NexaIcons | `NexaIcon(@DrawableRes icon, contentDescription?, tint, size)` | `painterResource`. |
| nexaNavigationSuiteItemColors | indicator `secondaryContainer`, selected OnSurface + **FILL=1 icon**, unselected muted + outline icon | — |

**DeliveryStateIcon**

| State | Glyph | Tint (in bubble) | Motion (static when reduced) | Label / TalkBack |
|---|---|---|---|---|
| Sending (optimistic, UI only) | 12dp indeterminate spinner (reduced: `schedule` outline, muted) | muted | spinner | "Sending" |
| Queued | `schedule` inside TtlIndicator | Warning | alpha 0.5↔1.0, 1000ms, reversing (spec); always paired with a text caption | "Queued · retrying, 42m left" |
| Forwarded, retrying (inside the 1h window) | `sync` | Warning | rotate 360° over 2000ms, linear, via `graphicsLayer.rotationZ` | "Forwarded · NEXA keeps retrying for up to 1 hour; delivery can't be confirmed" |
| Forwarded, window closed | `sync` | Warning | static | "Forwarded · delivery not confirmed" |
| Delivered | `done` (single check) | Success | static | **"Sent directly"** |
| Expired | `timer_off` | `#D08A8A` in bubble / Error elsewhere | static | "Expired · NEXA stopped retrying after 1 hour · delivery not confirmed" |
| Failed | `error` | `#D08A8A` in bubble / Error elsewhere | static | "Not sent" + reason |
| Unknown | no glyph | — | — | "Status unavailable" (one string covers both after-restart and legacy messages) |

**GlobalStatusBar**
- Layout: `windowInsetsPadding(statusBars)`, then a row with `heightIn(min = 40.dp)` on Surface, `SpaceBetween`, 12dp horizontal padding.
- Left: PowerProfileIndicator. Centre: ConnectivityIndicators. Right: BatteryImpactIndicator + LastContactLabel.
- Text: `maxLines = 1`, ellipsis; the left label gets `weight(1f, fill = false)`.
- At font scale ≥ 1.5 both labels are hidden visually but stay in semantics.
- Accessibility: `semantics(mergeDescendants)` with role Button and `onClickLabel` "Open connectivity and power". One sentence summarises everything. A hidden polite live region speaks only connected-count changes.
- Touch target: 40dp is below 48dp, accepted because the bar is full width and a second route exists (You → Connectivity & power). At font scale ≥ 1.3 the bar grows to 48dp.

### 3.6 Icons
- Material Symbols Rounded (fill 0, weight 400, 24px) as Android XML, prefixed `ic_sym_`.
- **Remove the `android:tint` attribute** from every file (F15). Use `fillColor="@android:color/white"` and tint at runtime.
- `autoMirrored="true"` on arrow_back, chevron_right, send and logout.
- Selected-tab variants with FILL=1: `ic_sym_forum_fill`, `ic_sym_radar_fill`, `ic_sym_fingerprint_fill`.

| Group | Icons |
|---|---|
| Navigation and actions | arrow_back, close, more_vert, search, send, add, check, chevron_right, expand_more, edit, refresh, share, content_copy, settings, logout |
| Tabs and identity | forum, radar, fingerprint, person, qr_code_2, qr_code_scanner, visibility_off (Ghost marker; `domino_mask` UNVERIFIED), key, lock, lock_open |
| Trust | verified_user, gpp_maybe, block |
| Delivery and TTL | schedule, sync, done, timer_off, error, hourglass_bottom |
| Connectivity | bluetooth, bluetooth_disabled, bluetooth_searching, wifi, wifi_off, wifi_find (UNVERIFIED), hub, layers_clear, location_on, location_off |
| Power | battery_full, battery_alert, battery_charging_full, energy_savings_leaf, bolt |
| Misc | info, warning, history, notifications, notifications_off, photo_camera, attach_file, mic, group, emergency, flashlight_on, flashlight_off |

`NexaIcons` is an object of `@DrawableRes` IDs. Material Symbols are Apache-2.0; list them in Licences.

---

## 4. Information architecture and Nav3 routes

**Tabs:** Chats (`Conversations`) · Nearby · You. Settings is pushed from You.

**Status bar visibility:** NavEntry metadata `showStatusBar`. It is **shown on every main-graph route except Scanner and FindDevice**. In Chat it auto-collapses while the IME is visible (`WindowInsets.isImeVisible`). It never appears in the signed-out graph. When the bar is shown, the shell wraps the content in `consumeWindowInsets(WindowInsets.statusBars)`.

**Tab back behaviour:** Back from the root of Nearby or You goes to Conversations. Back from the Conversations root exits. Reselecting a tab pops to its root.

| Route key (`@Serializable`, `NexaRoute : NavKey`) | Screen file | Entry points | Back | Tab | Bar |
|---|---|---|---|---|---|
| **Signed-out graph** | | | | | |
| `Welcome` | onboarding/welcome/WelcomeScreen | AuthGate SignedOut; after sign-out or panic | exit | — | no |
| `StandardAuth(mode: SignIn\|Create)` | onboarding/auth/StandardOnboardingScreen | Welcome | Welcome (mode is state, not a route) | — | no |
| `GhostSetup` | onboarding/ghost/GhostOnboardingScreen | Welcome; StandardAuth "Go Ghost" | Welcome; **ignored while Creating** | — | no |
| `About`, `Licenses` | about/* | Welcome (also in main graph) | pop | — | no |
| **Main graph** | | | | | |
| `PermissionsPrimer(reason: FirstRun\|Fix)` | onboarding/permissions/* | auto after first sign-in if Nearby is missing and the primer was never shown; Nearby gate; ControlPanel | FirstRun → Conversations; Fix → caller | — | yes |
| `Conversations` | conversations/ChatsScreen | start | exit | Chats | yes |
| `Nearby` | networking/NearbyScreen | tab | → Conversations | Nearby | yes |
| `You` | identity/YouScreen | tab | → Conversations | You | yes |
| `Chat(peerId)` | chat/ChatScreen | Chats row; New-chat sheet; Nearby; FindDevice (replace); PeerDetail "Message" (pops to an existing Chat(peerId) if one is stacked); RelayQueue row; deep link (synthetic `[Conversations, Chat]`) | pop | — | yes (collapses with IME) |
| `PeerDetail(peerId)` | peers/PeerDetailScreen | Chat header; Chats/Nearby long-press; FindDevice; ControlPanel connected row | pop | — | yes |
| `VerifyPeer(peerId)` | peers/VerifyPeerScreen | PeerDetail; key-changed banner; composer "Verify & trust" | match → pop + snackbar; mismatch → dialog | — | yes |
| `Scanner(purpose: Connect\|Verify, verifyPeerId: String?)` | identity/scanner/ScannerScreen | Connect: You, Nearby top bar, New-chat sheet, Chats empty state. Verify: VerifyPeer | pop (camera released); Verify returns `ScanResult` via the Nav3 1.2 results API (UNVERIFIED API shape; fallback: shared `MutableStateFlow` in the navigator) | — | **no** |
| `FindDevice(deviceId)` | identity/finddevice/FindDeviceScreen | Scanner (replace) | cancels the job, then the scanner's caller | — | **no** |
| `ControlPanel` | controlpanel/ControlPanelScreen | status-bar tap (single-top); You row; Nearby radios-off banner | pop | — | yes |
| `RelayQueue` | controlpanel/RelayQueueScreen | ControlPanel | pop | — | yes |
| `Settings` | settings/SettingsScreen | You gear | pop | — | yes |
| `Safety` | safety/SafetyScreen | You; Settings; PeerDetail security card; Chat security banner | pop | — | yes |
| `ProfileEdit` | identity/profile/EditProfileScreen | You; Settings (Standard only; a Ghost restoring a saved stack sees NotAvailable) | discard dialog if dirty | — | yes |
| `ChangePassword` | identity/profile/ChangePasswordScreen | ProfileEdit (Standard only) | pop | — | yes |
| `Groups` | groups/GroupsScreen (placeholder) | New-chat sheet "New group"; You | pop | — | yes |
| `About`, `Licenses` | about/* | You; Settings | pop | — | yes |

**Not routes** (local ViewModel state; Back dismisses first): New-chat sheet, Message info sheet, Relay-window sheet, Forgot-password sheet, and all confirm dialogs (logout, security mode, block, discard, restart radios, panic).

**Graph switching**
- `NexaRoot` branches on `SessionState`:
  - `Loading`: Black screen while the splash is kept.
  - `SignedOut`: `NexaTheme(Standard) { OnboardingGraph }`.
  - `SignedIn(account)`: `NexaTheme(if GHOST then Ghost else Standard) { key(userId) { MainGraph } }`.
- Layout: `NavigationSuiteScaffold`, using the `navigationItems` + `navigationSuiteType` overload and hiding the bar via `NavigationSuiteScaffoldState` on non-top-level routes (UNVERIFIED overload). Fallback: `Scaffold` + `NavigationBar`.

**Deep link (`NotificationRoute`)**
- `EXTRA_ROUTE="com.asylo.nexa.extra.ROUTE"` with the values `conversations` | `chat`, and `EXTRA_PEER_ID` matching the UUID regex.
- Stored in `AuthGateViewModel` via `SavedStateHandle` and applied only after SignedIn.
- Chat opens only if the peer is in `peerContacts`, else a DB `getPeerProfile` / message lookup. Otherwise it lands on Conversations.

---

## 5. Screen specs

Shared conventions:
- Toasts are gone: inline errors plus `NexaSnackbarHost`.
- Every string comes from resources.
- **Identity display:** title = display name; subtitle = Short fingerprint (16 hex, mono 12sp). Ghost user or peer: title = Short fingerprint, subtitle "Ghost". No key: "No key yet".
- Ghost peers are detected with `isGhostHandle(displayName)` (case-insensitive).

### 5.1 Welcome
```
[NEXA vector mark]  Messages that travel without the internet.
┌ Standard (NeonBlue border) ─ Pick a name and password. People nearby see your name. ┐
┌ Ghost (Violet border) ─ No name or password. A random identity on this phone.       ┐
[ I already have an account ] (Secondary)      About NEXA (Text)
```
- **States:** default; snackbar "Your previous Ghost identity is no longer available" (orphaned vault).
- **Actions:** Standard → `StandardAuth(Create)`; Ghost → `GhostSetup`; Sign in → `StandardAuth(SignIn)`; About.
- **A11y:** each card is a merged role=Button node. Mode is conveyed by icon and text, not only colour.
- **Fixes:** the logo is invisible on black (H12), so a new vector mark replaces `app_logo.webp`.

### 5.2 StandardAuth (`StandardOnboardingScreen.kt`; NeonBlue accent)
```
Welcome to NEXA · Accounts are stored only in NEXA on this phone. No server.
[ Sign in | Create account ]   Row + ToggleButton (connected shapes, Role.RadioButton)
Username [________ (spinner|check)]  "Available in NEXA on this phone"
Password [******** eye]   Confirm (create only, AnimatedVisibility)
[x] Stay signed in on this device
[====== Create account (NeonBlue fill, Black label) ======]   Forgot password? (sign-in only)
─ or ─   Go Ghost: no name, no password (Text, Violet)
```
- **UiState:** `mode`, `usernameStatus` (Idle / Checking / Available / Taken / Reserved / Invalid / CheckFailed), `usernameError`, `passwordError`, `confirmError`, `rememberMe`, `isSubmitting`, `canSubmit`, `showForgotSheet`. The fields are ViewModel-owned `TextFieldState`s.
- **Actions:** ModeChange, RememberMe, Submit, Forgot, DismissSheet, GoGhost.
- **Events:** NavigateGhost.
- **Data:**
  - `SessionRepository.checkUsername(name)`: debounce 350ms, then `mapLatest(UsernamePolicy + isUsernameAvailable)`; opt in to `FlowPreview` / `ExperimentalCoroutinesApi`.
  - `signIn(u, p, rememberMe)` and `registerStandard(u, p, rememberMe)`.
- **Rules:**
  - Create: password ≥ 6 and confirmation must match.
  - Sign in: non-empty only.
  - **Passwords are never trimmed.** Usernames are trimmed.
  - Reject `(?i)^ghost-` as "Names starting with ghost- are reserved".
  - Remember-me is written only after successful auth.
- **Errors:**
  - UserNotFound → username field + [Create account].
  - InvalidCredentials → password field.
  - Taken → "Already used on this phone" + [Sign in instead] (switches mode, keeps the username).
  - Key init failure → land, then snackbar "Encryption keys couldn't be set up; encrypted chats are unavailable".
- **Forgot sheet:** "Passwords can't be recovered: there's no server." [Create a new account] [Go Ghost] [Close].
- **Fixes:**
  - two Activities and a duplicate Login on the stack
  - forgot-password stub drawn at y = 0
  - remember-me forced on at sign-up, and cleared on uncheck before login
  - IME Done not submitting
  - blanket permission request at login
  - toasts

### 5.3 GhostSetup (`GhostOnboardingScreen.kt`; `NexaTheme(Ghost)`)
```
INTRO: Ghost mode · A random identity stored in NEXA on this phone.
 ┌ ✓ No name, photo or password · ✓ Screenshots blocked (also blocks screen sharing and
 │   screenshot-based assistive tools) · ✓ Share-as-image off                           ┐
 ┌ What Ghost can't hide (info, neutral):
 │ • Same QR code, device key and fingerprint as other accounts on this phone
 │ • Your ghost-… name stays the same until you start a new Ghost
 │ • Messages are encrypted only in Trusted-only mode with people you've verified
 │ • Incoming messages aren't checked: another device can impersonate a contact
 │ • Signing out keeps its messages in NEXA on this phone; NEXA can't wipe them yet
 │ • Android backup may copy NEXA data (until the backup decision lands)             ┐
 [x] I understand   [ Create Ghost identity ] (Violet)   Use a Standard account (Text)
 If a vault exists:  [ Resume Ghost · A1B2 C3D4 E5F6 0718 ]  [ Start a new Ghost ]
CREATING: CircularWavyProgressIndicator (static when reduced) "Creating your Ghost identity…" (min 600ms)
READY: You're a Ghost · fingerprint (Short) · "Older NEXA versions show you as ghost-7k2…" [ Enter NEXA ]
ERROR: "Ghost mode needs secure storage, which isn't available on this phone." [Use Standard] [Try again]
```
- **UiState:** `Intro(acknowledged, resumable: ResumableGhost?)` | `Creating` | `Ready(shortFp, handle)` | `Error(SecureStorageUnavailable | RegistrationFailed)`.
- **Actions:** Acknowledge, Create (single flight behind a Mutex), Resume, StartNew (confirm: "The old Ghost's messages stay in NEXA on this phone but become unreachable"), Enter, UseStandard.
- **Data:** `SessionRepository.ghostStatus()`, `continueAsGhost(newIdentity)`.
- **Process death:** if the vault is complete → Ready; otherwise → Intro.
- **Placeholders:** wipe is not offered (out of scope).

### 5.4 PermissionsPrimer
```
Set up nearby messaging · NEXA talks to phones around you directly.
┌ Find people nearby [Needed]: Bluetooth & Wi-Fi; Android may call it "Location".
│ NEXA never reads your location.   [Allow] | ✓ Allowed | Try again | [Open settings] ┐
┌ Background notice [Optional, API33+]: one quiet notification while NEXA relays. [Allow] ┐
 Camera: asked when you scan (info row)
 ┌ Bluetooth is off [Turn on] ┐  ┌ Location is off [Settings] (API ≤ 30; UNVERIFIED need) ┐
[ Continue ]   Continue without nearby (Text, only while Nearby is not granted)
```
- **UiState:** `nearby: PermState`, `notifications: PermState?`, `bluetoothOn`, `locationNeeded`, `locationOn`, `reason`.
- **PermState values:** NotRequested, Granted, Denied, PermanentlyDenied. "Asked" flags live in `nexa_ui_prefs`.
- **Data:** `PermissionUtils.getNearbyPermissions()`, `getNotificationPermissions()`, `DeviceStatusRepository`, and `MeshController.ensureStarted()` once granted.
- **On Continue:** write `permissions_primer_done`.
- **Re-check:** `LifecycleResumeEffect`.
- **Not requested:** storage, media, RECORD_AUDIO.

### 5.5 Conversations (tab "Chats") + New-chat sheet
```
[status bar]
( search Search chats )             SearchBar slot (inputField only), query in SavedStateHandle
[All][Connected][Trusted][Blocked]  FilterChip, selected = check icon + Outline border
┌ Mesh banner (only when blocking): No access [Allow] | Bluetooth & Wi-Fi off [Turn on] | Mesh off [Open Nearby] ┐
(A)● Amara Okafor  [Trusted by you]                  14:03
     7F3A 9C12 4B8E 0D1F · You: Yes, north side  [schedule]
(##) A1B2 C3D4 E5F6 0718 · Ghost                       Tue
                                       [ + New chat ] ExtendedFAB (collapses on scroll)
```
- **Sheet:** Scan a QR code → Scanner. Nearby devices (n in range) → Nearby tab. KNOWN CONTACTS: peers without a conversation, blocked excluded → Chat. New group → Groups (placeholder).
- **UiState:** `isLoading`, `rows: List<ConversationRowUi(peerId, title, titleIsFingerprint, shortFp?, preview?, previewOutgoing, lastDelivery: DeliveryIndicator?, timestamp, presence, trust)>`, `filter`, `query`, `empty: EmptyReason?`, `banner`, `loadError`, `newChat: NewChatSheetUi?`.
- **Data:**
  - `MessagingRepository.observeConversationSummaries()` (one query, newest per peer)
  - `NetworkingRepository.peerContacts`, `connectivity.connectedDeviceIds`
  - `SessionRepository.session` (owner)
  - permission state, `MeshController.state`
- **Rules:**
  - "All" excludes BLOCKED.
  - Sort by last timestamp, then lastSeen, then name.
  - Exclude self.
  - Timestamps via `DateUtils` (no java.time on minSdk 24).
  - **No unread badge** (no data).
  - Back with a query clears it first.
- **States:** loading (3 static rows after 300ms); empty-all ("No conversations yet" [Find nearby] [Scan QR]); empty-filter; empty-search; load error [Retry].
- **A11y:** a merged row node plus a "Peer details" custom action.
- **Fixes:** preview showing the oldest message; N+1 query; `runBlocking` (`ChatsActivity:275`); no refresh on new messages; mislabelled "Nearby" chip; blocked peers listed; bottom-nav duplication.

### 5.6 Chat (`ChatScreen.kt`)
```
← (A) Amara Okafor                                  (i)→PeerDetail   headlineMedium title
      7F3A 9C12 4B8E 0D1F · [lock_open] Open · ● Connected            subtitle labelMedium/mono 12sp
┌ Security banner (first item, collapsible to a chip) ┐
          ── Today ──
┌ Are you at the gate? ┐ (incoming, SurfaceElevated, left)   received 14:02
                ┌ Yes, north side ┐ (outgoing, PrimaryContainer, right, ≤80%)
                │ 14:03 [ring+schedule] Queued · 42m left │  footer = 48dp tap target → Message info
                │ ok · (!) Not sent · Retry               │  ErrorText #D08A8A
                                         [↓ 2 new]
[+ attach] [ Message…            ] [schedule 1h] [send]   Surface, imePadding + navigationBarsPadding
```
- **Security banner** ("Messages you send…" scope; incoming-auth disclaimer required):
  - OPEN mode, peer not blocked: Warning, `lock_open`. "Messages you send aren't encrypted. Relays can read them, and anyone can fake a message from Amara." [Security settings]
  - Trusted-only, peer TRUSTED with key: Success, `lock`. "Messages you send are encrypted for Amara's phone (7F3A 9C12 4B8E 0D1F). Messages you receive aren't checked: another device can send one that looks like it's from Amara."
- **Composer gate** (replaces the composer):
  - Trusted-only and peer not trusted: "Trusted-only is on and Amara isn't trusted. Nothing can be sent." [Verify & trust] [Use Open mode → Safety]
  - No key: "No key for Amara yet. Connect nearby once to exchange keys." [Connect now]
  - BLOCKED: "You blocked this device." [Unblock]
- **Sheets and placeholders:**
  - The "schedule 1h" chip never cycles. It opens the Relay-window sheet: "NEXA retries unsent messages for 1 hour, then stops. Messages don't disappear. Custom timers and disappearing messages aren't supported yet." (5m / 15m / 24h shown disabled, "Not supported yet").
  - Attach and mic → snackbar "Not available yet".
- **Message info sheet:** preview, state + caption (§3.5 table), Sent/Received time, relay window ring (QUEUED only), To: name + Short fingerprint. Banner: "NEXA can't confirm when a message reaches them." Actions [Copy (sensitive)] [Close]. FAILED due to trust → [Verify].
- **Bubble long-press:** Copy, Retry (failed only), Info. No delete (no API).
- **UiState:**
  - `peer: PeerHeaderUi(title, titleIsFp, shortFp, hasKey, trust, presence, lastSeen)`
  - `security: SecurityBannerUi?`, `sendBlock: NotTrusted|NoKey|Blocked?`
  - `items: List<DayHeader | Bubble(key, text?, outgoing, time, delivery, retrying, relayEndsAt?, failedReason?)>`
  - `isLoading`, `isConnecting`, `meshBanner: MeshOff|RadiosOff?`, `sheet: MessageInfo(id)|RelayWindow?`
  - Draft `TextFieldState` in the ViewModel; draft text saved in SavedStateHandle.
- **Actions:** Send, Retry(key), Copy(key), OpenInfo(key), ConnectNow, OpenPeer, OpenSafety, Unblock, DismissSheet, Attach, Mic.
- **Optimistic send:**
  - Insert a `Sending` bubble keyed by `clientId`.
  - On `SendResult.Sent(bundleId)`, map `clientId → bundleId` so the LazyColumn key stays stable.
  - On `Failed`: the bubble shows "Not sent · reason", the text goes back to the composer, and nothing is persisted.
- **Data:**
  - `MessagingRepository.observeConversation(peerId)` and `sendText(peerId, text)` (runs in `appScope`, so rotation can't lose the record)
  - `peerContacts[peerId]`, `identityRepository.getPeerPublicKey` (IO) + `KeyFingerprint`
  - `SettingsRepository.messagingSecurityModeFlow`, `connectivity`, `discoveredPeers`
  - `NetworkingRepository.ensureActiveConnection`, `setPeerVisibility`
- **Rendering:**
  - `LazyColumn(reverseLayout = true)`, keyed by ID.
  - Auto-scroll only when already at the bottom.
  - Enter inserts a newline.
  - Bodies are decoded as UTF-8 for `payloadType` 0 and 1; otherwise "Unsupported message".
- **A11y:**
  - Bubble = merged node ("You, 14:03: …. Queued, 42 minutes left") with Copy / Retry / Info actions.
  - The disabled send button states its reason.
  - Composer icons are 48dp.
- **Fixes:**
  - inverted bubble sides
  - the false static E2E banner
  - input cleared on failure; silent disappearance
  - REQUIRE_TRUSTED silent failure
  - "User-xxxx" names
  - dead attach / camera buttons
  - messages missed while stopped
  - exported `FRIEND_ID`

### 5.7 PeerDetail
```
← Contact                                      ⋮ (Copy device ID · Disconnect)
        (identicon 64)  Thandi  · A1B2 C3D4 E5F6 0718 [copy]
        [● Connected] [Trusted by you]
┌ ErrorContainer: Their key changed, so trust was removed. Verify again. [Verify] ┐ (keyChanged)
[ Message ] [ Verify ]   plain Row of NexaButtons
┌ Security: Not encrypted | Encrypted for their phone | Can't send until verified | Blocked ┐
┌ Details: Keys exchanged 2h ago · Last seen · Full fingerprint Show ▸ (Grid)          ┐
Remove trust (Text) · Block this device (Text, ErrorText) | Unblock
```
- **Block confirm:** "NEXA stops sending to this device and stops relaying through it. It can still see you nearby and connect. Messages it sends are kept but hidden under Blocked."
- **UiState:** `Loading` | `NotFound` | `Content(deviceId, title, isGhostPeer, shortFp?, fullFp?, trust, presence, keysExchangedAt?, keyChanged, security, dialog?, busy)`.
- **Data:** `peerContacts` or `peerRepository.getPeerProfile`; `connectivity`; `keyChangedPeers`; security-mode flow; **`NetworkingRepository.setPeerVisibility` only** (never `markPeerTrusted`).
- **No key:** Verify disabled with "Meet nearby once to exchange keys".

### 5.8 VerifyPeer
```
← Verify Thandi · Compare in person or on a call you trust. Every group must match.
┌ Their code: FingerprintText(Verify, monoVerify 20sp) [Show full 64] ┐
┌ Your code (Surface): own Verify code · "They should see this as 'Their code'" ┐
[ Codes match: trust ] (Primary)   [ Codes don't match ] (Secondary)   ≥52dp, 12dp apart
Check device ID with QR (Text) → Scanner(Verify)   ⓘ A QR only proves the device ID, not the code.
```
- **QR result:** "Device ID matches. This doesn't check their code." Neutral styling: no check glyph, no Success colour. Mismatch: "Different device".
- **Outcomes:**
  - Match → `setPeerVisibility(TRUSTED)` (also clears `keyChanged`), snackbar "Thandi is trusted", pop.
  - Mismatch → dialog "Don't trust this device. Someone may be pretending to be them." [Block] [Cancel].
- **UiState:** `peerTitle`, `theirCode?`, `yourCode?`, `qrCheck: None|SameDevice|DifferentDevice`, `busy`. No key → NoKey state with buttons disabled.
- **A11y:** groups are read one by one ("group 1 of 8").

### 5.9 Nearby (tab)
```
[status bar]
Nearby                                  [qr_code_scanner][refresh]   PullToRefreshBox (default indicator)
┌ Visible as "Amara Okafor" (Ghost: "Visible as ghost-…") · Discoverable · Scanning
│ LinearWavyProgressIndicator while discovering (static label when reduced)
│ Any NEXA device in range can see this name. [Battery saver on: Android may limit scanning] ┐
CONNECTED   (A)● Amara · 7F3A…        [Message]
IN RANGE    (B)  Ben K. · 8A1C…       [Connect]   → Connecting… [Cancel] → No response [Retry]
NOT IDENTIFIED (?) Pixel 7 · name is self-declared  [Connect]
BLOCKED (1) ▾ collapsed → row → PeerDetail
```
- **Gates** (replace the list body): PermissionsMissing [Allow / Open settings]; RadiosOff [Bluetooth settings] [Wi-Fi panel API29+]; LocationOff (API ≤ 30); Starting; Failed(reason) [Retry]; Empty "Looking for NEXA devices…" [Show my code] [Scan a code]; ScanningPaused [Start scanning].
- **Connect state machine:** Idle → Requesting (`requestConnection` on Main) → Handshaking (endpoint connected, device ID unresolved) → Connected (open Chat). Also Failed (`NetworkingEvent.ConnectionRequestFailed|Rejected|Error` by endpointId) and TimedOut (10s). Cancel cancels the job and disconnects a half-open link.
- **UiState:** `gate?`, `mesh: MeshCardUi`, `connected`, `inRange`, `unidentified`, `blocked: List<NearbyPeerUi(key, endpointId?, deviceId?, title, shortFp?, trust, connect, lastSeenLabel?)>`, `blockedExpanded`.
- **Data:** `discoveredPeers` + `peerContacts` + `connectivity` + `events`; `MeshController.restartDiscovery()` (refresh restarts discovery only); `setPeerVisibility`; `DeviceStatusRepository`.
- **Rules:** exclude self; "Last seen 2m" when older than 60s; blocked peers never auto-connect.
- **Fixes:**
  - mojibake separators
  - 120s radio restart loop (`HomeActivity:491-500`)
  - duplicate permission dialogs and collectors
  - "Scan QR" debug toast
  - `runBlocking` (`:575`)
  - 250ms `awaitDeviceId` polling (replaced by flows)
  - encryption-error dialog's Exit / "Continue without"

### 5.10 You (tab)
```
You                                                      [settings]
┌ (photo|identicon) Amara Okafor  @amara · [Standard] (NeonBlue chip)   Ghost: "Ghost" title, Violet chip
│ Device fingerprint  FingerprintText(Full, Grid) [copy]
│ "Shared by every account on this phone" ┐
┌ QR 240dp (dark modules on #E8E8EC quiet zone)
│ "Scan to connect. Contains only your device ID. It doesn't verify you; compare codes for that."
│ [ Scan a code ] [ Share ] (Share hidden in Ghost) ┐
Edit profile › (Standard) · Connectivity & power › · Safety › · Groups › · About ›
```
- **UiState:** `isGhost`, `displayName?`, `username?`, `avatar?` (decoded off main with `inSampleSize`/ImageDecoder), `fp?`, `keyMissing`, `qr: Loading|Ready(ImageBitmap)|Error`, `isSharing`.
- **Data:** session account; `identityRepository.getDevicePublicKey()` (IO); `AppModule.deviceIdProvider`; `QRCodeGenerator.generateQRCodeBitmapFromString` (stays in `feature/identity`, so `QRCodeGeneratorTest` stays); share writes `cacheDir/images/nexa_qr_code.png` via `"${packageName}.fileprovider"` with no storage permission.
- **Key missing:** [Set up keys] → `initializeDeviceKeys`.
- **Fixes:** no-op Regenerate; recycled bitmap still displayed; storage-permission gate; fake tabs.

### 5.11 Scanner
```
[X] Scan a NEXA code                [torch]   on a top gradient scrim
   ┌──  viewfinder brackets (Primary) ──┐     outside: Black at 60%
   Point at the QR code on their phone   (polite live region)
```
- **Implementation:**
  - `DecoratedBarcodeView` in `AndroidView`, with its own viewfinder and status text hidden.
  - `DefaultDecoderFactory(listOf(QR_CODE))` and `decodeSingle`; resume/pause from the lifecycle (API names UNVERIFIED).
  - No beep (`BeepManager` isn't used outside `CaptureManager`). Haptic tick on a hit.
  - **No frames are persisted.** The bitmap is never read; the result is not logged.
  - Torch only when `FEATURE_CAMERA_FLASH` is present.
- **Camera gate:** Allow / Open settings / NoCamera ("Ask them to scan your code" [Show my code]).
- **Result handling:**
  - `QrPayload.parse` fails → "Not a NEXA code", resume after 2s.
  - Own ID → "That's your own code".
  - Connect purpose → replace with `FindDevice(id)`.
  - Verify purpose → return `ScanResult(id)` and pop.
- **Fixes:** light, unthemable `CaptureActivity`; frames written to cache; no camera permission request; device ID logged.

### 5.12 FindDevice
```
← Find device · (3F) Device 3F2A 91C0 (device-ID prefix, not a fingerprint)
LinearWavyProgressIndicator  "Looking for this phone nearby…"  [Cancel]
```

| Case | Outcome |
|---|---|
| BLOCKED | "You blocked this device" [Unblock] [Cancel] |
| Already connected | replace with `Chat(id)` |
| Connecting (`ensureActiveConnection(id, 10s)`) | progress; Cancel cancels the job and **does not open the chat** |
| Connected | replace with `Chat(id)` |
| NotFound sheet | "Not identified nearby. NEXA can only connect to a device it has already identified. Make sure NEXA is open on their phone, then tap their name in Nearby." [Open Nearby] [Save & message anyway] |

- "Save & message anyway" warns: "Not encrypted. Any device claiming this ID could receive it." It is disabled in Trusted-only mode and calls `upsertPeerProfile(displayName = null, visibility = OPEN)`.
- **Not built:** probing unidentified endpoints (decision pending).
- **Fixes:** device ID passed as endpoint ID (`QRCodeActivity:320`); `@MainThread` violation; Cancel that still opened the chat; the 8-dialog chain.

### 5.13 ControlPanel ("Connectivity & power")
```
┌ Mesh: Visible · Scanning · 2 connected · 5 nearby · wavy while discovering
│ [Visible][Scanning] Row+ToggleButton (session-only; "Resets when NEXA restarts") · Visible as "…" ┐
RADIOS   Bluetooth On › · Wi-Fi On › (Panel API29+) · Location (API ≤ 30) · Tor: Not available in this build [Soon]
CONNECTED NOW  (TS) Thandi · A1B2… [Disconnect] → PeerDetail
POWER ┌ 64% · Normal · Saver off · "NEXA scans while running; Battery Saver may pause relaying."
      │ Battery settings › (ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS list) · Relay power profiles [Soon] ┐
RELAY QUEUE  Queued 1 · Forwarded 2 · Expired 0 · Carrying 3 for others    See all › → RelayQueue
Last contact with a peer: 3 min ago      [ Restart radios ] (Secondary, confirm "Drops current connections")
```
- **UiState:** `meshStatus`, `advertising`, `discovering`, `visibleAs`, `isGhost`, `connected`, `nearbyCount`, `bt`/`wifi`/`location` link states, `power`, `queue: QueueSummary`, `lastContactAt`, `permissionsMissing`, `confirmRestart`.
- **Data:** `MeshController` (pause flags, `restartAll`, `disconnect(deviceId)`), `connectivity`, `DeviceStatusRepository`, `MessagingRepository.relayQueue`.
- **Last contact:** owner-scoped, from `connectivity.lastPeerContactAt`, falling back to `max(peerContacts.handshakeTimestamp)`. Never from device-wide handshake prefs.

### 5.14 RelayQueue
```
← Relay queue · Messages wait up to 1 hour for a route, then NEXA stops trying.
YOUR MESSAGES  ◔(32dp) To Thandi · EphemeralText("Queued · 42 min left") · Tried 2 relays → Chat
CARRYING FOR OTHERS  3 bundles. "NEXA doesn't show these here. Open-mode messages aren't encrypted,
                     and relays can see which devices are talking."
Empty: Nothing waiting.
```
- **Ring progress:** `(now − bundle.timestamp) / STORE_AND_FORWARD_TTL_MS`. Never `PendingBundleEntity.expiryAt`, which slides forward on every persist (`:554`).
- **Data:** `MessagingRepository.relayQueue` (snapshot), peer names from `peerContacts`.

### 5.15 Settings
- **ACCOUNT:**
  - Account row → ProfileEdit (Ghost: "Ghost identity · fingerprint", no chevron).
  - "Stay signed in" switch (Ghost: on, locked).
  - Log out, or "Sign out of Ghost" for Ghost (ErrorText).
- **SECURITY:** "Message security: Open (not encrypted)" → Safety.
- **PERMISSIONS:** Nearby / Camera / Notifications rows with text status (Allowed / Not allowed [Allow] / Blocked in settings ›).
- **NOTIFICATIONS:** "Message alerts: Not available yet" (text only); "Notification settings ›" (`ACTION_APP_NOTIFICATION_SETTINGS` on API 26+, else `APPLICATION_DETAILS_SETTINGS`).
- **ACCESSIBILITY:** Reduce motion (System / On / Off).
- **MESH & STORAGE:** "Relay window: 1 hour (fixed)"; "History: last 500 messages kept per account".
- **ABOUT:** version from PackageManager; About ›; "Stored on this phone. Android backup may copy it" (until the backup decision lands).
- **Logout confirm:** "Nearby connections close and NEXA stops relaying until you sign in again. Your messages stay in NEXA on this phone. Message security resets to Open." [Log out] (Danger). After the next sign-in, show the snackbar "Message security is Open (not encrypted)".
- **UiState:** `account`, `rememberMe`, `rememberMeLocked`, `securityModeLabel`, `permissions: List<PermissionRowUi>`, `reduceMotion`, `appVersion`, `showLogoutConfirm`, `isLoggingOut`.
- **Fixes:** dead back button; fake notification toggle; fake permission switches; security toggle filed under Permissions; logout leaving the service and networking broken.

### 5.16 Safety
- **MESSAGE SECURITY:** radio rows, inside `selectableGroup`.
  - Open: "Not encrypted. Relays can read your messages."
  - Trusted only: "Encrypted. Sends only to people you've verified. You trust N."
- **Guard dialogs:**
  - Trusted only with N = 0: "No trusted contacts yet. NEXA will refuse to send to everyone until you verify someone." [Verify someone] [Turn on anyway] [Cancel].
  - Trusted only with N > 0: "You can message N trusted contacts; chats with M others pause until you verify them."
  - Back to Open: "Messages you send won't be encrypted and relays can read them."
- **SCREEN:** Block screenshots (Standard: default OFF; Ghost: on, locked "Always on in Ghost mode").
- **EMERGENCY:** Panic sign-out card (1dp Error outline).
  - Lists what it does: stops radios and the background service, signs you out, turns off auto-login.
  - Says: "Doesn't erase messages; a full wipe isn't available yet."
  - Control: `HoldToConfirmButton`.
- **COMING SOON** (focusable, Soon badge): Full wipe; App lock and duress PIN; Disappearing messages.
- **UiState:** `isGhost`, `securityMode`, `trustedCount`, `untrustedChatCount`, `screenSecurity`, `screenSecurityLocked`, `dialog?`, `panic: Idle|Running`.
- **Data:** `settingsRepository.setMessagingSecurityMode` (the shell applies it to DTN); `peerContacts` counts; `UiPreferencesRepository`; `SessionRepository.signOut(Panic)`.
- **Ships only in P5.7**, after Verify and FAILED surfacing exist.

### 5.17 ProfileEdit (Standard only)
```
← Edit profile                              [Save] (enabled when dirty and valid)
  (photo 96) [photo_camera]  Change photo · "Your photo stays on this phone. Peers never receive it."
  Username [ amara (check) ]   availability excludes own ID
  First / Last name · "Your name is sent in plain text to any NEXA device in range."
  SECURITY  Change password ›
```
- **Photo pipeline:** PhotoPicker (`PickVisualMedia(ImageOnly)`), decode (ImageDecoder on 28+, BitmapFactory + `inSampleSize` below), centre-crop 256², JPEG 80, on `Dispatchers.Default`. EXIF on API 24–27 needs `androidx.exifinterface` (optional dependency).
- **UsernamePolicy:** also rejects a first+last name that forms a Ghost handle.
- **Data:** `updateCurrentUserProfile`, then `networking.refreshLocalDisplayName()`, then `session.refreshAccount()`. No "Remove photo" (`null` means keep).
- **States:** loading; saving; UsernameTaken / InvalidInput; Discard dialog; success snackbar, then back.

### 5.18 ChangePassword
- Three secure fields, no trimming.
- Errors: IncorrectPassword → current field; TooShort → new field; mismatch → confirm field.
- Copy: "Passwords can't be recovered; there is no server."
- Data: `changeCurrentUserPassword`.

### 5.19 Groups (placeholder)
- `NotAvailableBanner`: "Group messaging isn't available yet. Groups need a safe way to share a key with every member. Until NEXA can do that, groups stay off rather than send messages people can't read."
- Disabled [Create group], with its reason announced.
- `GroupActivity` is deleted.

### 5.20 About / Licences
- **About:**
  - Mark, "NEXA x.y (code)" from PackageManager.
  - "How NEXA protects you" sheet: no servers; Open mode = plain text; Trusted-only = secretbox with verified peers; no forward secrecy; one key per phone shared by all accounts; relays see who talks to whom; incoming messages aren't authenticated; no delivery receipts.
  - Licence: Apache-2.0.
  - Own Short fingerprint, only when signed in.
- **Licences:** a static Kotlin list with expandable rows.
  - Confirmed: AndroidX/Compose, Kotlin, zxing and zxing-embedded, Material Symbols (all Apache-2.0); libsodium (ISC); Play services (Google terms).
  - UNVERIFIED IDs: lazysodium (MPL-2.0), JNA, libsodium-jni.

---

## 6. Minimal data adapters

All additive. **No schema change, no wire change.** New prefs files only: `nexa_ghost_identity`, `nexa_ui_prefs`.

### 6.1 `core/domain/model` (new)

| File | Content |
|---|---|
| DeliveryState.kt | `enum DeliveryState { QUEUED, FORWARDED, DELIVERED, EXPIRED, FAILED, UNKNOWN }` |
| ConversationMessage.kt | `data class ConversationMessage(id: String, peerDeviceId: String, body: String?, timestampMillis: Long, isOutgoing: Boolean, delivery: DeliveryState?, relayWindowEndsAt: Long?)` |
| ConversationSummary.kt | `(peerDeviceId, lastBody: String?, lastAt: Long, lastIsOutgoing: Boolean, lastDelivery: DeliveryState?)` |
| SendResult.kt | `sealed SendResult { Sent(messageId); Failed(reason: SendFailure) }`, `enum SendFailure { NO_SESSION, PEER_BLOCKED, RECIPIENT_NOT_TRUSTED, NO_PEER_KEY, ENCRYPTION_UNAVAILABLE, UNKNOWN }` |
| ConnectivityState.kt | `(isAdvertising, isDiscovering, advertisedName: String?, connectedEndpointIds: Set<String>, connectedDeviceIds: Set<String>, discoveredEndpointCount: Int, lastPeerContactAt: Long?)` |
| NetworkingEvent.kt | `sealed { DiscoveryFailed(reason?); AdvertisingFailed(reason?); ConnectionRequestSent(endpointId, label); ConnectionRequestFailed(endpointId, label, reason?); ConnectionRejected(endpointId); ConnectionError(endpointId); PeerKeyChanged(deviceId) }` |
| DeviceStatus.kt | `(batteryPercent: Int?, isCharging, isPowerSaveMode, bluetoothEnabled: Boolean?, wifiEnabled: Boolean?, locationEnabled: Boolean?)` |
| SessionState.kt | `sealed { Loading; SignedOut; SignedIn(account: LocalAccount) }`, `LocalAccount(userId, username, displayName, type: AccountType{STANDARD,GHOST}, hasPhoto)` |
| MeshStatus.kt | `(phase: Idle\|Starting\|Running\|Failed(reason)\|Stopped, advertisingPaused, discoveryPaused)` |
| RelayQueueSnapshot.kt | `(own: List<OutboundBundleInfo(bundleId, destinationId, createdAt, relayWindowEndsAt, state: DeliveryState, attemptedPeerCount)>, carryingForOthers: Int)` |
| UsernameCheck.kt | `enum { Blank, TooLong, Reserved, Taken, Available, CheckFailed }` |

### 6.2 `core/domain/util` (new; pure, JVM-tested)
- **KeyFingerprint.kt:**
  - `data class KeyFingerprint(val hex: String) { groups = hex.chunked(4); short = first 4 groups; verify = first 8; full = 16 }`
  - `object KeyFingerprints { fun of(publicKey: ByteArray): KeyFingerprint }`, uppercase SHA-256 via `java.security.MessageDigest`.
  - The input must be exactly the `peer_pub_` / device public-key bytes. `computeIdentityFingerprint` and `identity_hash` are untouched.
- **GhostHandle.kt:** `PREFIX = "ghost-"`; `generate(SecureRandom) = "ghost-" + 10 lowercase hex (40 bits)`; `isGhostHandle(name) = Regex("^ghost-[0-9a-f]{10}$", IGNORE_CASE)`. Add this format to the ARCHITECTURE contract list.
- **UsernamePolicy.kt:** `validate(name): UsernameCheck?` (trim, blank, ≤ 32, rejects `(?i)^ghost-`) and `validateDisplayName(first, last)`.
- **IdentityDisplay.kt:** `titleFor(displayName, fp, isGhost)`, `subtitleFor(...)`.
- **QrPayload.kt:** `parse(raw): String?`, extracted from `QRCodeActivity:232-244`.
- **HandshakeVisibilityRule.kt:**
  - `decide(existing: PeerVisibility?, storedKey: ByteArray?, incomingKey: ByteArray?): Decision(visibility, keyToPersist, keyChanged)`
  - Rules:
    - null → OPEN
    - BLOCKED stays BLOCKED
    - `keyToPersist = incomingKey ?: storedKey`
    - `keyChanged = incoming != null && stored != null && !contentEquals`
    - TRUSTED && (keyChanged || storedKey == null && incomingKey != null) → OPEN
    - otherwise keep existing

### 6.3 Domain interfaces (`core/domain/repository`)

| File | Change |
|---|---|
| MessagingRepository.kt (new) | `val conversationChanges: SharedFlow<String>`; `fun observeConversation(peerDeviceId: String, limit: Int = 200): Flow<List<ConversationMessage>>`; `fun observeConversationSummaries(): Flow<List<ConversationSummary>>`; `val relayQueue: Flow<RelayQueueSnapshot>`; `suspend fun sendText(peerDeviceId: String, text: String): SendResult` |
| SessionRepository.kt (new) | `val session: StateFlow<SessionState>`; `val activeUserId: StateFlow<String?>`; `suspend fun restore(): SessionState`; `suspend fun checkUsername(name: String, excludeUserId: String? = null): UsernameCheck`; `suspend fun signIn(u, p, rememberMe): AuthenticationResult`; `suspend fun registerStandard(u, p, rememberMe): RegistrationResult`; `suspend fun ghostStatus(): GhostStatus(None\|Resumable(shortFp))`; `suspend fun continueAsGhost(newIdentity: Boolean): GhostResult`; `suspend fun refreshAccount()`; `suspend fun signOut(mode: Normal\|Panic)` |
| DeviceStatusRepository.kt (new) | `val status: StateFlow<DeviceStatus>` |
| MeshController.kt (new) | `val status: StateFlow<MeshStatus>`; `fun ensureStarted()`; `suspend fun restartDiscovery()`; `suspend fun restartAll()`; `fun setAdvertisingPaused(b)`; `fun setDiscoveryPaused(b)`; `suspend fun disconnect(deviceId)`; `suspend fun stopForSignOut()` |
| UiPreferencesRepository.kt (new) | `reduceMotion: StateFlow<ReduceMotion>`, `screenSecurity: StateFlow<Boolean>`, `permissionsPrimerDone`, `wasAsked(group)` / `markAsked(group)`, `legacyTrustResetDone` (+ setters) |
| NetworkingRepository.kt | + `val connectivity: StateFlow<ConnectivityState>`; + `val events: SharedFlow<NetworkingEvent>`; + `val keyChangedPeers: StateFlow<Set<String>>`; + `suspend fun setPeerVisibility(deviceId: String, visibility: PeerVisibility): PeerProfile?`; + `fun disconnectAll()`; + `suspend fun onActiveOwnerChanged(ownerId: String?)` |
| SettingsRepository.kt | + `val messagingSecurityModeFlow: StateFlow<MessagingSecurityMode>` |
| AccountRepository.kt | + `suspend fun isUsernameAvailable(username: String, excludeUserId: String? = null): Boolean` |
| MessageRepository.kt | + `suspend fun getLatestMessagesByPeer(localDeviceId: String, ownerUserId: String): List<StoredMessageEntity>`; `limit` KDoc becomes "newest N, returned ascending" |

### 6.4 Implementations and hook points

**`data/local/AppDatabase.kt`**
- `:593-621` `getConversationMessages`: when `limit != null`, order by `timestamp DESC` with the limit, then `reverse()`; otherwise keep ASC.
- New `getLatestMessagePerPeer(ownerUserId, localDeviceId)` raw query:
  - inner query: `GROUP BY peer` with `MAX(timestamp)`, `peer = CASE WHEN sender_id = local THEN receiver_id ELSE sender_id END`
  - outer filter: `owner_user_id = ? AND (sender_id = local OR receiver_id = local) AND payload_type IN (0,1)`
  - Kotlin `distinctBy { peer }` handles timestamp ties.
- New `resetLegacyTrust(): Int` = `UPDATE peers SET visibility='OPEN' WHERE visibility='TRUSTED'`. It runs once, gated by `nexa_ui_prefs.legacy_trust_reset_done`, because TRUSTED rows come from the v7 `trusted=1` migration (`:266-275`), not from verification. This is a data change, not a schema change.

**`data/repository/DatabaseRepository.kt`**
- + `isUsernameAvailable`: wraps `findUserByUsername` (`AppDatabase:427`) and allows `id == excludeUserId`.
- + `getLatestMessagesByPeer`.
- + `updatePeerVisibility(deviceId, ownerUserId, visibility): PeerProfile?`: `getPeer`, then `upsertPeer` with every field copied (`handshake_ts`, `lastRelayAttempt`, `identityHash` unchanged).
- New methods use a non-caching `requireOwner()`, never `normalizeOwnerId` (`:44-49`, which writes the cache as a side effect).
- `markPeerTrusted` (`:159-201`) stays unused.

**`data/local/SessionManager.kt`:** `private val _mode = MutableStateFlow(getMessagingSecurityMode())`, updated in `setMessagingSecurityMode` (`:87-89`) and `clearSession` (`:70-78`, back to OPEN). Same prefs key.

**`data/local/GhostCredentialStore.kt`** (interface + `EncryptedGhostCredentialStore`)
- EncryptedSharedPreferences file **`nexa_ghost_identity`**.
- Dedicated `MasterKey.Builder(ctx, "nexa_ghost_master_key")` (constructor UNVERIFIED), AES256_SIV keys and AES256_GCM values.
- Keys: `vault_version`, `ghost_handle`, `ghost_secret`, `ghost_user_id`, `ghost_created_at`.
- **No plaintext fallback**: unlike `KeyManager:52-55`, an error fails Ghost creation.

**`data/local/UiPreferences.kt`:** plain prefs `nexa_ui_prefs`, implementing `UiPreferencesRepository`.

**`data/network/dtn/DTNMessageState.kt`:** + `EXPIRED` (in memory only).

**`data/network/dtn/DTNMessageManager.kt`**

| Hook | Change |
|---|---|
| `:264-270` (expiry / hop limit) | `if (state == IN_MESH) keep IN_MESH else EXPIRED` |
| `:666-668` (cleanup) | same rule, using the pending entry's last state |
| `:186`, `:253` (policy) | stay FAILED |
| `:680-684` | `_deliveryStatus.update { it + (id to status) }` (atomic); optional cap at the newest 2,000 entries |
| new `fun relayQueueSnapshot(): RelayQueueSnapshotRaw` | under `synchronized(pendingMessages)`: own = `sourceID == deviceID`, plus a count of the others. Read-only. |

**`data/network/nearby/NearbyService.kt`**

| Hook | Change |
|---|---|
| Constructor | + `keyManager: KeyManager = KeyManager(context)`, `databaseRepository: DatabaseRepository = DatabaseRepository(context)`, replacing `:72-73`. AppModule passes its singletons (N1, F3). |
| `:75-78` | `endpointPeers`, `endpointToDevice`, `deviceToEndpoint` → `ConcurrentHashMap`; `connectedEndpoints` → `ConcurrentHashMap.newKeySet()` (existing `synchronized` blocks stay valid) |
| `_connectivity` + `publishConnectivity()` | called after `:268/:276/:281/:295` (advertising), `:333/:340/:344/:359` (discovery), `:176` connected, `:192` disconnected, `:394` shutdown, `:551-553` `pushPeerUpdate`. `lastPeerContactAt` is set in `touchPeer` (`:510-517`) and in the handshake. |
| `_events = MutableSharedFlow(extraBufferCapacity = 16)` | emitted at `:181-186` (rejected / error), `:281` (advertising failure), `:344-346`, `:373`, `:377`. **Legacy toasts are kept until P6**; then `showToast` (`:121-125`) and the Toast import are deleted. |
| Handshake `:754-781` | 1. `stored = keyManager.getPeerPublicKey(id)`; `existing = db.getPeerProfile(id, owner)`<br>2. apply `HandshakeVisibilityRule`<br>3. if `keyChanged`: `keyManager.removePeerKey(id)` (removes `peer_pub_`, `peer_shared_`, `peer_key_` and the shared cache), add to `keyChangedPeers`, emit `PeerKeyChanged`<br>4. store the new pub key and derive `peer_key_` as today<br>5. upsert with `visibility = decision.visibility`, `publicKey = decision.keyToPersist` |
| + `setPeerVisibility` | `resolveOwnerUserId()` (`:108`), then `db.updatePeerVisibility`, then `upsertPeerCatalog` (`:574-581`, which notifies DTN at `:600-603`). Removes the peer from `keyChangedPeers` when TRUSTED. |
| + `disconnectAll()` | a subset of `shutdown` (`:388-401`): disconnect all endpoints and clear the maps; **never** `scope.cancel()` / `executor.shutdown()` |
| + `onActiveOwnerChanged(ownerId)` | set `cachedOwnerUserId`, `peerCatalog.clear()`, `refreshPeerContactsState()`, `dtn.replacePeerVisibilities(emptyMap())`, `cachedLocalDisplayName = null`. Then, if non-null: `loadPeersForOwner(ownerId)` (`:564`) and `refreshLocalDisplayName()`. |
| `:364` | requester name `Build.MODEL` → `deviceDisplayName` |
| `:137`, `:825` | fallback `Build.MODEL` → `"NEXA"` (value only; mesh peers see "NEXA" for signed-out devices) |

**`data/messaging/`** (new files)
- **`OutboundTransport.kt`** (testability seam): `interface OutboundTransport { suspend fun sendOpen(peer, bytes): String?; suspend fun sendSigned(peer, bytes): String?; val deliveryStatus: StateFlow<Map<String, DTNMessageState>>; fun relayQueueSnapshot(): RelayQueueSnapshotRaw }`. `DtnOutboundTransport(handler, dtn)` implements it.
- **`ConversationStore.kt`** (seam over `DatabaseRepository`): `getConversationMessages`, `getLatestMessagesByPeer`.
- **`DeliveryMapper.kt`** (pure):
  - outgoing: PENDING / IN_TRANSIT → QUEUED; IN_MESH → FORWARDED; DELIVERED; EXPIRED; FAILED; missing → UNKNOWN
  - incoming → null
  - `relayWindowEndsAt = timestamp + STORE_AND_FORWARD_TTL_MS` for QUEUED / FORWARDED
  - `retrying = now < relayWindowEndsAt`
- **`MessagingEngine.kt`** (implements `MessagingRepository`)
  - **Constructor:** `(deviceId: () -> String, activeOwner: StateFlow<String?>, handlerFactory: () -> EnhancedMsgHandler, store, transport, peerKeyPresent: (String) -> Boolean, peerVisibility: (String) -> PeerVisibility?, securityMode: StateFlow<MessagingSecurityMode>, centerFactory, appScope)`.
  - **Handler:** owns a single `EnhancedMsgHandler`, created eagerly from `NexaApp` core init **before** `dtnMessageManager.start()`.
  - **Message centre:** `currentCenter = activeOwner.map { it?.let(centerFactory) }.stateIn(appScope, Eagerly, null)`. On null, `handler.onMessageReceiveCallback = null` (F6; via a new `MessageCenter.detach()`).
  - **Changes:** `conversationChanges` emits the peer ID on incoming persistence (`center.messageEvents`) and on outgoing records.
  - **`observeConversation`:**
    - `conversationChanges.onSubscription { emit(peer) }.filter { it == peer }.conflate()`
    - `.mapLatest { store.query(newest N asc) }`
    - `combine(transport.deliveryStatus)` → `DeliveryMapper`, `flowOn(IO)`.
    - `MessageEntity` never enters `distinctUntilChanged`.
  - **`sendText`** runs as `appScope.async { … }.await()` (F2):
    1. no owner → `NO_SESSION`
    2. visibility BLOCKED → `PEER_BLOCKED`
    3. mode REQUIRE_TRUSTED: not TRUSTED → `RECIPIENT_NOT_TRUSTED`; `!peerKeyPresent` → `NO_PEER_KEY` (F5 / S2)
    4. send via `transport.sendSigned` or `sendOpen` according to the mode; null → `ENCRYPTION_UNAVAILABLE` / `UNKNOWN`
    5. backstop: `deliveryStatus[id] == FAILED` → `RECIPIENT_NOT_TRUSTED`, not persisted
    6. `center.recordOutgoingMessage(messageId = bundleId /*was random UUID, NexaMessagingService:229*/, payloadType = 0, timestamp = sendStartMillis)`, emit the change, return `Sent(bundleId)`
  - **`relayQueue`:** `transport.deliveryStatus.map { transport.relayQueueSnapshot() mapped }`.
  - **Signed-out behaviour:** incoming messages while signed out are dropped (no centre). Documented.

**`data/session/SessionController.kt`** (implements `SessionRepository`)
- **Constructor:** `(accounts, settings, identity, ghostStore, uiPrefs, deviceFingerprint: () -> KeyFingerprint?, onActiveUserChanged: suspend (String?) -> Unit, onSignedIn: suspend () -> Unit, onSignedOut: suspend () -> Unit, clearShareCache: () -> Unit)`. Lambdas are used because `data` must not import `NexaApp`.
- **`activeUserId: MutableStateFlow<String?>`** is the source of truth. `NexaApp.setActiveUserId` and NearbyService's provider read it.
- **`restore()`:** `if (rememberMe && rememberedId != null)`: `user = current?.takeIf { it.id == rememberedId } ?: restoreRememberedUser(id)` (F17). Account type = GHOST iff `ghostStore.read()?.userId == user.id` (C-A3.5). On failure: `clearRememberedUser()` and SignedOut.
- **`signIn` / `registerStandard`:** logic moved from `LoginActivity:152-187` and `SignUpActivity:91-134`. `UsernamePolicy` applies. Remember-me follows the user's choice. Then `initializeDeviceKeys` on IO, `onActiveUserChanged(id)`, `onSignedIn()`.
- **`continueAsGhost(new)`** (crash-safe order):
  1. if a vault exists and `!new`: restore by `userId`, else `authenticateUser(handle, secret)`; UserNotFound → clear the vault, return Orphaned
  2. otherwise generate the handle and a 32-byte secret (Base64 URL_SAFE | NO_WRAP | NO_PADDING)
  3. write handle and secret to the vault
  4. `registerUser`, re-rolling up to 5 times on Taken
  5. write `user_id`
  6. `setRememberMeEnabled(true)` + `rememberUser(id)`
  7. `initializeDeviceKeys`
  8. `onActiveUserChanged(id)` (which runs `refreshLocalDisplayName`, mandatory so the old real name isn't advertised)
- **`signOut(mode)`:**
  1. `onSignedOut()` → `meshController.stopForSignOut()`: on Main, stop advertising and discovery, `disconnectAll()`, `NexaMessagingService.stop(ctx)`
  2. `cleanupConversationCache` / `cleanupOldPeers`
  3. `logoutCurrentUser()`
  4. `clearSession()`
  5. `activeUserId = null` → `onActiveUserChanged(null)` (`networking.onActiveOwnerChanged(null)`; the engine centre detaches)
  6. `identity.clearKeyCache()` and `clearShareCache()`
  7. session = SignedOut
  - **Never** `NearbyService.shutdown()` or `DTNMessageManager.stop()`; both cancel their scopes permanently.
  - The Ghost vault is kept, so the Ghost can be resumed.

**`data/device/AndroidDeviceStatusRepository.kt`**
- A `callbackFlow` with one receiver via `ContextCompat.registerReceiver(…, RECEIVER_NOT_EXPORTED)` for: sticky `ACTION_BATTERY_CHANGED`, `PowerManager.ACTION_POWER_SAVE_MODE_CHANGED`, `BluetoothAdapter.ACTION_STATE_CHANGED`, `WifiManager.WIFI_STATE_CHANGED_ACTION`, `LocationManager.PROVIDERS_CHANGED_ACTION`.
- `stateIn(appScope, WhileSubscribed(5_000), snapshot())`.
- `SecurityException` → null.
- Radio and location state go **beyond decision 6** (battery and power only); flag this to the user.

**`shell/NexaMeshController.kt`** (implements `MeshController`; the shell may import `NexaApp`): delegates to the `NexaApp` methods below. `restartAll` = stop, 250ms, start (logic from `HomeActivity:459-489`). Stop/start calls run on Main (F30).

**`NexaApp.kt`**

| Hook | Change |
|---|---|
| `:66-70` onCreate | `NaCl.sodium()` (C-A2.5). Replace the `runBlocking` at `:68` with non-blocking `setActiveUserId(sessionManager.getActiveUserId())`; the DB check moves to `SessionController.restore()`. |
| `:143-168` | Split into `ensureCoreInitialized()` (encryption, attach DTN, create `messagingEngine` eagerly, `dtn.start()`, then `applyMessagingSecurityMode(get…)`, which fixes the missing re-apply at startup; guarded by a flag) and `startMesh()` (always: `startNearbyServices()` + `ensureMessagingServiceStarted()`). Keep `initializeServicesAfterPermissions()` = both, for legacy callers (F1). |
| `:170-186` | `runBlocking` display-name lookup → `appScope.launch { name; withContext(Main) { startAdvertising / startDiscovery } }` |
| + `onMessagingServiceDestroyed()` | resets `messagingServiceStarted` (C-A2.14) |
| `setActiveUserId` | also calls `AppModule.nearbyService.onActiveOwnerChanged` through `SessionController` |
| Security-mode setter | `updateMessagingSecurityMode` stays; the shell observes `messagingSecurityModeFlow` and calls `applyMessagingSecurityMode` |

**`service/NexaMessagingService.kt`**
- `onCreate` (`:80-84`) touches `AppModule.messagingEngine`. Delete `ensureMessageCenter` / `observeMessageEvents` / `resolveOwnerUserId` (`:156-212`, including `runBlocking` at `:211`).
- Until P6 the binder methods delegate:
  - `sendTextMessage` → `appScope.launch { engine.sendText }`
  - `messageStream` → engine changes mapped to `MessageDispatch`
  - `getConversationHistory` → store
- `onStartCommand`: if signed in and Nearby permissions are granted → `AppModule.meshController.ensureStarted()` (sticky restart, C-A2.4).
- Notification channel: `createNotificationChannel` on every start (updates name and description); strings from resources.
- + `companion fun stop(ctx)`; + `override fun onTimeout(startId, fgsType) = stopSelf()`; `onDestroy` → `NexaApp.onMessagingServiceDestroyed()`.
- Catch `ForegroundServiceStartNotAllowedException` (API 31+).
- **At P6:** PendingIntent (`:137-144`) → `PendingIntent.getActivity(this, REQ_CONVERSATIONS, NotificationRoute.intentFor(this, Conversations), UPDATE_CURRENT|IMMUTABLE)`; delete the binder API.
- Ghost: neutral text "NEXA is running", `VISIBILITY_SECRET`.

**`di/AppModule.kt`:** see §1.

**Contract check**
- DB file, tables, columns and enum constants unchanged. New SELECTs; existing upsert; one value UPDATE.
- Prefs: existing files and keys unchanged; new `nexa_ghost_identity` and `nexa_ui_prefs`.
- `removePeerKey` deletes values under the existing key names.
- Wire: handshake JSON, bundle JSON, prefixes and service ID unchanged. Only the requester and fallback name values change.
- QR payload, applicationId, alias and FileProvider authority unchanged.

---

## 7. Manifest, resources, strings, notification, FileProvider

**Manifest (end state, P6)**
- `<application android:theme="@style/Theme.Nexa" android:enableOnBackInvokedCallback="true" android:allowBackup="true" android:dataExtractionRules="@xml/data_extraction_rules" android:fullBackupContent="@xml/backup_rules">`
  - The rules exclude `sharedpref/nexa_ghost_identity.xml` and `sharedpref/nexa_secure_keys.xml`: undecryptable after restore.
  - Excluding `database/nexa_local.db` (plaintext messages) is a **user decision**. Until it is made, copy says "Android backup may copy it".
- `<activity android:name=".MainActivity" android:exported="true" android:launchMode="singleTop" android:theme="@style/Theme.Nexa.Splash" android:windowSoftInputMode="adjustResize"/>`, declared **above** the alias.
- `<activity-alias android:name="ui.LoginScreen" android:exported="true" android:targetActivity=".MainActivity">` with MAIN/LAUNCHER. Exact string, no leading dot.
- Delete the 9 activity entries (`:65-116`). The service and provider stay.
- `<activity android:name="com.journeyapps.barcodescanner.CaptureActivity" tools:node="remove"/>`.
- Remove `RECORD_AUDIO`, `READ_MEDIA_*` and `READ/WRITE_EXTERNAL_STORAGE` (recommended; confirm with the user). Camera stays `uses-feature required=false`.
- **P4 interim:** `app/src/debug/AndroidManifest.xml` adds a second alias, "NEXA (new)", targeting `.MainActivity`. It is removed at P6.

**Themes**
- **P4:** delete `values/styles.xml`. Its `Theme.Nexa` is unused (verified), so a name clash otherwise. Add `values/themes.xml`:
  ```xml
  <style name="Theme.Nexa" parent="android:Theme.Material.NoActionBar">
    <item name="android:windowBackground">@color/nexa_black</item>
    <item name="android:statusBarColor">@android:color/transparent</item>
    <item name="android:navigationBarColor">@android:color/transparent</item>
    <item name="android:windowLightStatusBar">false</item></style>
  <style name="Theme.Nexa.Splash" parent="Theme.SplashScreen">
    <item name="windowSplashScreenBackground">@color/nexa_black</item>
    <item name="windowSplashScreenAnimatedIcon">@drawable/ic_splash_mark</item>
    <item name="postSplashScreenTheme">@style/Theme.Nexa</item></style>
  ```
  `theme.xml` (`Theme.LoginScreen`) stays for legacy activities until P6.
- `colors.xml` shrinks to `nexa_black #0A0A0C` and `nexa_surface #121215` at P6.

**Delete at P6**
- All 16 layouts, `menu/bottom_navigation_menu.xml`, `anim/*`, `color/*`, `theme.xml`.
- Drawables: bg_bubble_me, bg_bubble_other, bg_message_received, bg_message_sent, bg_unread_count, bottom_nav_colors, btn_tab_selector, circle_bg, custom_edittext, ic_add, ic_arrow_forward, ic_attach, ic_back, ic_back_btn.png, ic_camera, ic_chat_empty, ic_discover, ic_email, ic_location, ic_lock, ic_login, ic_menu, ic_message_notification, ic_microphone, ic_notifications, ic_person, ic_public_chat, ic_qr_code, ic_refresh, ic_search, ic_send, ic_settings, ic_status_connected, ic_status_disconnected, ic_storage, ic_sync_foreground, ic_username, log_in_logo.png, online_indicator, rounded_edittext_bg, tab_selected_background, tab_unselected_background.
- Kotlin: the 9 Activities, `ChatListAdapter`, `MessageAdapter`, the Nearby adapter, `Chat.kt`, `Message.kt`, `NearbyPeerItem.kt`, `GroupActivity.kt`, `ActivityTransitions.kt`, the binder API, `showToast`.
- **Keep:** `ic_chat` (notification icon; change its fill to white), `ic_launcher_background`, `drawable-v24/ic_launcher_foreground`, the mipmaps, `app_logo.webp` (until `ic_splash_mark` / the vector mark replaces it), `QRCodeGenerator.kt`.
- Optional: a launcher refresh with a `#0A0A0C` background plus a `<monochrome>` layer.

**FileProvider:** `res/xml/file_paths.xml`: delete line 4 (`<external-path name="external_files" path="."/>`). Keep `<cache-path name="shared_images" path="images/"/>`. Code uses `"${packageName}.fileprovider"`, never the namespace.

**Strings**
- All UI copy lives in `strings.xml` with prefixes `common_`, `onboarding_`, `ghost_`, `chats_`, `chat_`, `delivery_`, `security_`, `nearby_`, `identity_`, `trust_`, `peer_`, `verify_`, `scanner_`, `control_`, `relay_`, `settings_`, `safety_`, `status_`, `permission_`, `placeholder_`, `notification_`, `about_`. Counts go in `plurals.xml`.
- `<string name="app_name" translatable="false">NEXA</string>`. Fix the "Nexa" casing at L7, L69, L73 and L74. Remove unused keys (Google sign-in, public chat and so on).
- The canonical honesty copy from §3.5 and §5.6 is single-sourced.
- No hardcoded strings in composables or ViewModels (`UiText`).
- **Notification text:** "NEXA is running" / "Relaying messages nearby" (Ghost: neutral title only). This replaces `:119` and `:148`.

---

## 8. Phased implementation

Every phase must compile and run.

**Gate for every phase**
- `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`.
- The over-400-line check: `git ls-files '*.kt' | xargs wc -l | awk '$1>400'`. Only NearbyService (857), DTNMessageManager (875), AppDatabase (819), KeyManager (456) and DatabaseRepository (420) may appear. Their additions go into helper files.
- **Two physical devices** (Nearby doesn't run on emulators). One stays on the BASELINE APK.

**P0: commit and worktree** (main checkout)
1. `git diff --cached --stat` shows 78 files. `git diff --cached --name-only | grep -E '^\.idea|wrapper|settings.gradle|daemon-jvm'` must print nothing.
2. Commit on `refactor/package-structure` with an imperative subject, a bullet body, and the trailer `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
3. Do **not** commit: the unstaged wrapper (8.14.8 drops `validateDistributionUrl` and `networkTimeout`), `settings.gradle.kts` (foojay), `gradle-daemon-jvm.properties`, the untracked `.iml`, `.idea/*`. Leave them dirty in the main checkout.
4. `git worktree add .claude/worktrees/compose-redesign -b feature/compose-redesign refactor/package-structure`. The path is ignored via `.git/info/exclude`. Open the worktree as its own project in Android Studio.
5. PRs target `refactor/package-structure` until it merges.
- **Verify:**
  - In the worktree on JDK 17+: assemble and test pass on Gradle 8.13 / AGP 8.11.2.
  - Install over the master build: account, messages and peers intact.
  - `adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER com.example.nexausingnearby` prints `…/ui.LoginScreen`.
  - Archive the APK as **BASELINE**, outside the repo.

**P1: toolchain** (legacy Views kept; targetSdk stays 35)
- Wrapper 9.6.0, foojay 1.0.0, daemon JVM 21 committed.
- Catalog, root and app builds per §2. AGP 9.5.x, built-in Kotlin, compileSdk 37.1.
- Delete the force-pin and core-ktx; add `core` 1.19.1, lifecycle 2.11.1, activity-compose 1.13.0. Drop `lifecycle-process` and `activity-ktx`.
- Bump legacy appcompat and material.
- Add the Compose BOM and plugin, no Compose code yet. Add a lint baseline.
- **Verify:**
  - `./gradlew --version` shows 9.6.0.
  - `:app:dependencies --configuration debugRuntimeClasspath | grep -E "core(-ktx)?:"` shows only 1.19.x (F49).
  - `connectedDebugAndroidTest` passes on API 24 and 36 emulators.
  - Manual sweep of every legacy screen.
  - Logcat "Encryption stack ready", including on a 16 KB page-size emulator; `zipalign -c -P 16 -v 4 app-debug.apk`.
  - P1 ↔ BASELINE: discover, handshake, and messages both ways.
  - Upgrade in place keeps data and the pinned icon.

**P2: data adapters** (legacy UI keeps working)
- **P2a, pure domain plus tests:** §6.1 and §6.2 models and utils, `DeliveryMapper`.
- **P2b, DB:** the newest-N fix, latest-per-peer, `isUsernameAvailable`, `updatePeerVisibility`, `resetLegacyTrust`; Robolectric tests.
- **P2c, flows:**
  - SessionManager flow
  - NearbyService injection (N1), concurrent maps, connectivity, events (toasts kept), handshake rule plus key-change invalidation, `setPeerVisibility`, `disconnectAll`, `onActiveOwnerChanged`, name values
  - DTN EXPIRED rule, atomic update, snapshot
  - `AndroidDeviceStatusRepository`, `UiPreferences`
  - NexaApp split init, `NaCl` in onCreate, non-blocking owner, security-mode re-apply
- **P2d, messaging and session:**
  - `MessagingEngine` + seams
  - service delegation plus `onTimeout` / `stop` / flag reset / sticky `ensureStarted`
  - `SessionController`, `GhostCredentialStore`, `NexaMeshController`, AppModule getters
  - **Rewire legacy Login, SignUp and Profile logout to `SessionController`** (C-A2.13)
- **Verify:**
  - Unit and Robolectric tests pass.
  - Sender `message_id` == receiver `message_id` (temporary debug log on both devices).
  - Legacy Chats preview shows the newest message.
  - **Same-process relogin:** logout, then sign in as a different account. The device is discoverable, sends work, only the new account's peers are listed. `adb shell dumpsys activity services com.example.nexausingnearby` shows the service stopped after sign-out and running after sign-in.
  - **Key change:** reinstall the peer → TRUSTED drops to OPEN and the next encrypted send uses the new key.
  - **Trusted-only to a key-less peer** → FAILED surfaced; nothing stored.
  - Android 15 time limit: `adb shell device_config put activity_manager data_sync_fgs_timeout_duration 60000` (verify the key). The service stops cleanly and restarts on the next start.

**P3: design system** (can run in parallel with P2)
- Tokens, theme, motion and Reduce motion, the components in §3.5, Material Symbols with `android:tint` stripped, the vector mark, `@NexaPreviews`.
- **Verify:**
  - Robolectric Compose tests inside `NexaTheme(reducedMotion = true)`.
  - A `ContrastTest` over every token pair in §3.1.
  - `git grep -i omerta` and `git grep material-icons-extended` print nothing.
  - Previews at font scale 2.0 and in `ar`.

**P4: shell, side by side**
- MainActivity, both graphs, `AuthGateViewModel` + session store owner, splash, GlobalStatusBar + `StatusBarViewModel`/`StatusBarMapper`, `PermissionGate`, `MeshAutoStart`, `ScreenSecurityEffect`, `DeepLinkHandler`.
- Every route renders `NotAvailableScreen` for now.
- Delete `styles.xml`; add `themes.xml`. The debug alias "NEXA (new)". The notification target is still legacy.
- **Verify:**
  - Both launchers work. Splash → Welcome, or Conversations when remembered.
  - The status bar tracks `adb shell dumpsys battery set level 10`, `adb shell settings put global low_power 1`, Bluetooth and Wi-Fi toggles, and legacy-triggered advertising.
  - Rotation keeps ViewModels (F2).
  - `adb shell am kill` and "Don't keep activities".
  - Predictive back on API 34 and 36.
  - Gesture and 3-button insets.
  - `ar-XB` at font scale 2.0 on a 320dp-wide device.

**P5: screens in dependency order** (each step replaces placeholders)
1. Welcome, StandardAuth, PermissionsPrimer, minimal Settings logout row.
2. Conversations + New-chat sheet.
3. Chat: composer gating, delivery icons, Message-info and Relay-window sheets, mesh-off banner, optimistic sends.
4. Nearby, ControlPanel, RelayQueue.
5. You, Scanner, FindDevice, QR share.
6. PeerDetail, VerifyPeer.
7. Safety (security toggle **only now**), Settings in full, ProfileEdit, ChangePassword.
8. Placeholders: Groups, Tor rows, Soon rows, About, Licences.
9. Ghost: setup, theme, FLAG_SECURE + `setRecentsScreenshotEnabled(false)` (API 33+), neutral notification, share disabled, resume / new.
- **Verify per step:**
  - ViewModel unit tests, a Robolectric screen test, and a TalkBack pass.
  - Two devices (one on BASELINE) for steps 2–6 and 9: QR connect including NotFound; trust then key change; Trusted-only with an untrusted peer shows the composer gate.
  - Step 9 additionally:
    - `adb shell run-as com.example.nexausingnearby ls -R cache shared_prefs` shows no frames and no QR PNG
    - `adb exec-out screencap -p` comes back blank
    - Ghost → sign out → Standard: no Ghost contacts leak, and the advertised name is the Standard name

**P6: cutover** (one atomic commit)
- The alias `ui.LoginScreen` → `.MainActivity`. Remove the debug alias.
- Notification → `NotificationRoute`.
- targetSdk 36, `enableOnBackInvokedCallback`, `adjustResize`, splash theme.
- Delete everything in §7. Apply the backup rules, `file_paths`, permission removals and `CaptureActivity` removal.
- **Verify:**
  - `resolve-activity` still prints `ui.LoginScreen`.
  - Upgrade from BASELINE keeps the pinned shortcut and all data.
  - Notification tap works from cold and warm start.
  - Forged intent: `adb shell am start -n com.example.nexausingnearby/ui.LoginScreen --es com.asylo.nexa.extra.ROUTE chat --es com.asylo.nexa.extra.PEER_ID ../x` lands on Conversations.
  - `git grep -nE "R\.layout|AppCompatActivity|findViewById|RecyclerView|ViewBinding"` prints nothing.
  - `apkanalyzer manifest print` shows MainActivity, the alias, the service and the provider only.
  - `assembleRelease` succeeds.

**P7: remove View dependencies, docs, final tests**
- Remove `libs.legacy.*`, viewBinding, espresso and the lint baseline. Confirm zxing needs no appcompat (F verified the Holo parent).
- **Docs:**
  - `docs/ARCHITECTURE.md`: tree, rules, repository table, contracts (alias string, Ghost handle format, new prefs files), principle 2 per decision 8.
  - `README.md`: toolchain, dependencies, screenshots; fix L153 and L252.
  - `CONTRIBUTING.md`: strip the AI-chat wrapper (L1, L3-368, L370-380); Compose conventions.
  - `docs/design-patterns-used.md`.
  - New `docs/DESIGN_SYSTEM.md` (tokens, contrast, honesty copy).
- **Tests:** instrumented launch smoke and Ghost end-to-end; Roborazzi trial, time-boxed.
- **Verify:**
  - Lint clean.
  - Two-device matrix new↔new and new↔BASELINE.
  - `adb shell settings put global animator_duration_scale 0` → static UI.

**Test inventory**

| Kind | Tests |
|---|---|
| JVM | KeyFingerprint (SHA-256 vector of 32 zero bytes, computed in the test), GhostHandle, UsernamePolicy, QrPayload, HandshakeVisibilityRule, DeliveryMapper (D6), TtlPhase, EphemeralDecay, StatusBarMapper, NotificationRoute, RelativeTime, Contrast |
| JVM (seams) | MessagingEngine: bundleId persisted; each `SendFailure` precheck; payloadType 0 and 1; detach on null owner |
| JVM | SessionController: remember-me equality; sign-out order (never `shutdown` / `dtn.stop`, calls `onActiveOwnerChanged(null)`); Ghost create / resume / orphan |
| JVM | NexaMeshController: `ensureStarted` after sign-out restarts the mesh |
| JVM | Every ViewModel, using fakes in `src/test/.../testing/` |
| Robolectric (`@Config(sdk=[36])`) | newest-N and latest-per-peer queries, including ties; `updatePeerVisibility` field preservation; `resetLegacyTrust`; Compose components and screens. Never load libsodium in JVM tests. |
| Existing | Keep the 8 tests plus `QRCodeGeneratorTest` and `ExampleInstrumentedTest`. Delete `ExampleUnitTest`. |

---

## 9. Risk register and out of scope

| # | Risk | Phase | Mitigation |
|---|---|---|---|
| R1 | compileSdk 37.1 is above AGP 9.5's stated maximum of 37; module DSL UNVERIFIED | P1 | suppress property → `compileSdkMinor` → F1 |
| R2 | Unstaged wrapper / foojay / daemon-JVM files are not in the refactor commit | P0/P1 | Regenerate in P1 with a sha256 |
| R3 | Same-process relogin leaves networking dead (F1) | P2 | Split init; test every phase |
| R4 | Previous owner's contacts and trust leak to a new or Ghost account (F3) | P2 | `onActiveOwnerChanged` + single repository instance |
| R5 | Key-change impersonation; stale key caches (S1, F4, N1) | P2 | Rule + `removePeerKey` on the shared KeyManager; test |
| R6 | Trusted-only sends "succeed" with an undecryptable random key (S2, F5) | P2 | Pre-checks in `sendText` |
| R7 | Single-slot DTN / handler callbacks: duplicate handlers lose messages; a lazy handler drops early bundles | P2–P6 | One engine-owned handler created before `dtn.start()`; service delegates |
| R8 | Config change or rotation loses ViewModels and an in-flight send (F2) | P4 | Activity-scoped store map; `appScope` send |
| R9 | Theme name clash; AAPT failure on `?attr/colorControlNormal` after appcompat removal | P4/P7 | Delete `styles.xml` in P4; strip tints |
| R10 | targetSdk 36 forces edge-to-edge and predictive back on legacy screens | P1 | Keep 35 until P6 |
| R11 | Android 15 dataSync time limit; stale started-flag; sticky restart without UI | P2 | `onTimeout`, flag reset, `ensureStarted` from `onStartCommand`, "Mesh off" state |
| R12 | `peers` primary key is `device_id` only: Ghost and Standard overwrite each other's rows, including trust | all | Documented limitation; trust UI explains why trust can reset (no schema change allowed) |
| R13 | Ghost handle becomes a permanent cross-device convention | P2 | Frozen in GhostHandle + ARCHITECTURE contract |
| R14 | Ghost linkable via the shared deviceId / key / handle; `Build.MODEL` leaks | P2/P5.9 | "Can't hide" card; name value changes |
| R15 | Incoming messages unauthenticated | P5.3 | Banner disclaimer; no incoming lock glyphs |
| R16 | Delivery state in memory only; no ACK; forwarded can't be confirmed | P5.3 | Honest copy; UNKNOWN; rotation only inside the relay window |
| R17 | libsodium-jni 2016 natives and 16 KB alignment; unused lazysodium / JNA | P1 | zipalign check; drop the unused libraries later (decision) |
| R18 | security-crypto alpha06 deprecated; restore of encrypted prefs undecryptable | P6 | Dedicated Ghost alias, backup exclusions |
| R19 | zxing Camera1 in `AndroidView`: lifecycle and rotation | P5.5 | Lifecycle observer; rotation test |
| R20 | Exported MainActivity accepts forged extras | P4/P6 | Whitelist + UUID validation + forgery test |
| R21 | Accessibility: 10sp text, 40dp bar, infinite animations block test idling | P3+ | labelMedium for essentials; `heightIn`; Reduce motion; tests use `reducedMotion = true` |
| R22 | `Modifier.blur` needs API 31+ | P3 | Alpha + colour fallback, tested on API 24 |
| R23 | Old builds on the mesh | P2+ | BASELINE interop in every networking phase |
| R24 | Nav3 / M3 1.5 API details UNVERIFIED (results API, NavigationSuiteScaffold overload, `createSavedStateHandle` per entry) | P4 | Fallbacks noted per item |
| R25 | Legacy profile photo blobs → OOM | P5.5/7 | Downsampled decode |
| R26 | Legacy TRUSTED reset surprises users | P2 | One-time snackbar "Trust is now set by comparing codes; verify your contacts again" |

**Out of scope** (placeholder UI only):
- custom TTL honoured by relays
- disappearing messages and a self-destruct timer
- persisted delivery status (v9 schema)
- end-to-end delivery ACKs and read receipts
- unread counts
- Tor transport
- real panic wipe or DB deletion (E3); Ghost data erase
- group key distribution and group messaging
- attachments; voice
- app lock / duress / decoy
- relay power profiles
- opportunistic encryption to TRUSTED peers in Open mode
- incoming-message authentication badge
- probing unidentified devices from FindDevice
- `connectedDevice` FGS type
- backup / export
- account switcher
- read-marker store

**Open user decisions:**
1. Backup exclusion for `nexa_local.db`.
2. Removing the media / audio / storage permissions.
3. Radio / location state in `DeviceStatus` (beyond decision 6).
4. `nexa_ui_prefs` and the legacy-trust reset.
5. `Build.MODEL` → "NEXA" requester and fallback name.
6. Standard screen security default (recommended OFF).
7. "Save & message anyway".
8. Probing.
9. Dropping unused lazysodium / JNA.
10. Tracked-junk cleanup (`tmp-gradle-8.13/`, `local.properties`, `.idea/*`) as a separate commit.

---

## 10. Review dispositions

F = feasibility, S = spec, C = completeness. A = accepted, M = modified, R = rejected.

| ID | Defect | Disp. | Where |
|---|---|---|---|
| F1 | Relogin dead mesh (early return) | A, verified `NexaApp:146-149` | §6.4 NexaApp split; R3 |
| F2 | Session store cleared on config change; send lost | A | §1; `sendText` in `appScope` |
| F3 | Old owner's catalog / visibility after sign-out | A + N1 | `onActiveOwnerChanged`; repository injection |
| F4 | Null-key handshake bypasses revoke; stale shared key | A, verified | HandshakeVisibilityRule; `removePeerKey` |
| F5 | Trusted-only no-key "Sent" | A, verified | `sendText` precheck `NO_PEER_KEY` |
| F6 | `currentCenter` cold flow; callback never unhooked | A | `stateIn` + `detach()` |
| F7 | Interface field gaps | A | §6.1/§6.3 (endpointIds, events, relayQueue, MeshStatus, StatusBar) |
| F8 | Three incompatible IAs | A | §4 |
| F9 | Ghost contradictions | A | Hex handle, `nexa_ghost_identity`, dedicated alias, keep + resume |
| F10 | E3 / panic erase overclaim | A | No erase; Panic = sign-out; Soon rows |
| F11 | EXPIRED mapping conflict | A | IN_MESH stays FORWARDED |
| F12 | 32-bit short fingerprint | A | 16 / 32 / 64 hex |
| F13 | DB-only trust writes ineffective | A | `NetworkingRepository.setPeerVisibility` only |
| F14 | Top bars under the system bar | A (M) | `consumeWindowInsets` approach + default insets |
| F15 | `?attr/colorControlNormal` breaks AAPT | A, verified | §3.6 |
| F16 | `Theme.Nexa` clash | A, verified unused | `styles.xml` deleted in P4 |
| F17 | Auto-login equality check dropped | A, verified | `restore()` |
| F18 | Silent probing | A | Not built; decision |
| F19 | Ghost colour model | A (M) | Foundation model, accent `#A58CE0` |
| F20 | Groups removed / Tor hidden | A | Groups placeholder; Tor glyph shown |
| F21 | BackStack serializer | A | §1 |
| F22 | NavigationSuiteScaffold overload / hide | A | §4 (UNVERIFIED, fallback) |
| F23 | ButtonGroup misuse | A | Row + ToggleButton; plain Row for button pairs |
| F24 | Missing opt-ins | A | §1/§5 |
| F25 | `withFrameMillis` ticker | A | `core/ui/Ticker` (delay, lifecycle-aware) |
| F26 | `PEER_BLOCKED` | A | SendFailure |
| F27 | `onSubscription` typing | A | String-typed `conversationChanges` |
| F28 | SQL ties / restriction / groups | A | §6.4 AppDatabase |
| F29 | Plain maps across threads | A | ConcurrentHashMap |
| F30 | Main-thread stop / start | A | NexaMeshController |
| F31 | `Build.MODEL` fallback | A | "NEXA" (decision) |
| F32 | P0 omissions re-created in P1 | A | §8 P1 |
| F33 | Untestable engine | A | OutboundTransport / ConversationStore seams; ext-junit for tests |
| F34 | Fixed colour roles | A (UNVERIFIED API) | §3.1 |
| F35 | Outline / ErrorText unification | M | `#74747E` / `#D08A8A` (F's `#6A6A74` fails on Overlay 2.96) |
| F36 | Component naming | A | §3.5 catalog |
| F37 | Status-bar left slot / thresholds | A | PowerProfileIndicator + StatusBarMapper |
| F38 | Events pattern / ByteArray in state | A | Foundation §D convention |
| F39 | Deep-link extras / preload race | A | NotificationRoute + DB fallback |
| F40 | Notification settings API 26 | A | §5.15 |
| F41 | Primer graph | A | Main graph |
| F42 | ScanOptions flags irrelevant | A | `decodeSingle`; `CaptureActivity` removed |
| F43 | E5 device-wide fallback leak | A | Owner-scoped last contact |
| F44 | Ghost prefix case / names | A | UsernamePolicy |
| F45 | Optimistic key flicker | A | clientId → bundleId map |
| F46 | GhostSetup theme | A | §3.4 |
| F47 | Primer calls NexaApp | A | MeshController |
| F48 | AutoStart vs Visible toggle | A | Session-scoped pause flags respected by `ensureStarted` |
| F49 | core-ktx transitive check | A | P1 gate |
| F50 | Copy / timing drift | A | §3.5 single table |
| F51 | Deprecation wording | A | §3.5 (TextFieldState migration, 1.14 deprecates the M3 value overloads) |
| S1 | Verified key ≠ encryption key | A, verified + N1 | §6.4 handshake; ships before any "trusted / encrypted" copy |
| S2 | Random-key send | A | = F5 |
| S3 | Incoming unauthenticated | A (copy only; badge out of scope) | §5.6 banner |
| S4 | "Delivered" overclaims | A | "Sent directly" |
| S5 | EXPIRED conflict | A | = F11; own-bundle filter |
| S6 | Composer TTL chip | M | Non-cycling `[schedule] 1h` → sheet (spec 5.2 deviation recorded) |
| S7 | Ghost erase promises | A | Keep + resume; honest copy |
| S8 | "Only on this device" with backup on | A | Copy + backup decision |
| S9 | 32-bit fingerprint | A | = F12 |
| S10 | QR "✓" | A | Neutral text |
| S11 | "Verified" label; legacy TRUSTED rows | A | "Trusted by you"; one-time reset |
| S12 | Left slot = power, not name | A | §3.5 |
| S13 | Cross-design conflicts | M | Bar shown everywhere except Scanner / FindDevice; collapses with IME in Chat |
| S14 | Bar overflow at 200% font | A | `heightIn`, ellipsis, hidden labels |
| S15 | WCAG 2.2.2: no in-app stop | A | Reduce motion setting |
| S16 | Colour-only signals | A | Glyph / shape / text variants (§3.5) |
| S17 | Token conflicts | A | §3.1 |
| S18 | In-bubble error glyph contrast | A | `onContainer` → `#D08A8A`; no track |
| S19 | Pulse troughs | M | Queued keeps the spec pulse + mandatory text; critical = stroke pulse, alpha ≥ 0.7 |
| S20 | EphemeralText floor / scope | A | RelayQueue only; duplicated value; no scrim |
| S21 | TTL semantics stale | A | `derivedStateOf` stateDescription |
| S22 | Frame ticker | A | = F25 |
| S23 | Invisible sheets | A | NexaModalBottomSheet |
| S24 | Touch targets / gesture-only actions | A | Footer 48dp, copy buttons, tests |
| S25 | HoldToConfirm fallback | A | Semantics onClick → dialog |
| S26 | Greyed honesty text | A | NotAvailable rule |
| S27 | Relay "contents hidden" | A | §5.14 copy |
| S28 | Stub-contact warning | A | §5.12 |
| S29 | Ghost linkability | A | "Can't hide" card |
| S30 | Tor glyph | A | `layers_clear` full muted |
| S31 | "synced" | A | "last contact" |
| S32 | 10sp essentials | A | labelMedium; mono ≥ 13 for comparison |
| S33 | Identicon hues | A | Monochrome Primary |
| S34 | Focus visibility | A | 2dp Primary border |
| S35 | Ghost implementation conflicts | A | = F9 |
| S36 | Critical card deviation | A | Documented |
| S37 | Charging Success tint | A | OnSurface; hollow / half / filled dot |
| S38 | Timings / rotation cap / ring glyph | M | 1000ms; rotate only inside the relay window; 14dp glyph in a 20dp ring |
| S39 | Chat title size; "ephemeral status" | A | headlineMedium; security chip replaces it (deviation) |
| S40 | Forwarded copy | A | §3.5 |
| S41 | About content | A | §5.20 |
| S42 | Post-logout Open-mode snackbar | A | §5.15 |
| S43 | FLAG_SECURE disclosure | A | GhostSetup |
| S44 | Live region scope | A | Connected-count changes only |
| S45 | Labels on Success / links in bubbles | A | Black on Success; underlined OnSurface links |
| S46 | Button naming | A | `NexaButtonVariant.Text` |
| C-D1 | Tabs | A | 3 tabs |
| C-D2 | Bar scope / tap | M | ControlPanel route; bar also shown in Chat (spec "Global", F + S agree); C's "hide in Chat" rejected |
| C-D3 | Onboarding routes | A | Welcome → StandardAuth(mode) → GhostSetup |
| C-D4 | Ghost lifecycle | A (decided) | Keep / resume; no E3 |
| C-D5 | Extra adapters | A (flagged) | Radios, last contact, `nexa_ui_prefs`, key-change, owner reload, read-only queue snapshot |
| C-D6 | IN_MESH cleanup | A | = F11 |
| C-D7 | Tor | A | Unavailable glyph |
| C-D8 | Tokens | A | §3.1 (S values) |
| C-D9 | Fingerprint lengths | A | 16 / 32 / 64 |
| C-D10 | Peer detail route | A | §4 |
| C-D11 | Groups | A | Placeholder |
| C-D12 | Security toggle home | A | Safety |
| C-D13 | Delivered / Forwarded copy | A | §3.5 |
| C-D14 | Misc decisions | A | §9 open decisions |
| C-A2.1 | Relogin restart | A | = F1 |
| C-A2.2 | Owner change | A | = F3 |
| C-A2.3 | `activeOwner` source | A | `SessionController.activeUserId` |
| C-A2.4 | Sticky restart without UI | A | `onStartCommand` → `ensureStarted` |
| C-A2.5 | libsodium order / eager handler | A | NexaApp onCreate; core init |
| C-A2.6 | payloadType 0 / 1 | A, verified | UTF-8 decode for both |
| C-A2.7 | Cache files | A | Sign-out clear + one-time cleanup |
| C-A2.8 | Self-exclusion / sort | A | §5.5, §5.9 |
| C-A2.9 | About in both graphs | A | §4 |
| C-A2.10 | Scanner modes / results | A | `Scanner(purpose)` |
| C-A2.11 | Synthetic deep-link stack | A | §4 |
| C-A2.12 | Channel update | A | §6.4 service |
| C-A2.13 | Legacy logout during coexistence | A | P2d rewire |
| C-A2.14 | Service flag reset | A | `onMessagingServiceDestroyed` |
| C-A2.15 | Queued bundles survive sign-out | A | Copy in logout dialog / RelayQueue |
| C-A2.16 | Legacy photo decode | A | §5.10 |
| C-A2.17 | Primer persistence | A | `nexa_ui_prefs` |
| C-A2.18 | Location toggle ≤ 30 | A (UNVERIFIED) | Gates in §5.4, §5.9 |
| C-A2.19 | Chat mesh-off banner | A | §5.6 |
| C-A2.20 | SQL duplicates | A | = F28 |
| C-A3.1 | Notification retarget timing | A | P6 |
| C-A3.2 | Toast shim | A | Kept until P6 |
| C-A3.3 | No duplicate handlers | A | Service delegates |
| C-A3.4 | MeshController API | A | §6.3 |
| C-A3.5 | Ghost type by vault | A | `restore()` |
| C-A3.6 | Dedicated MasterKey alias | A | GhostCredentialStore |
| C-A3.7 | One UNKNOWN string | A | §3.5 |
| C-A3.8 | targetSdk at cutover | A | Foundation's P1 bump rejected |
| Existing design | Sheet-based PeerDetail, 8-hex fingerprint, `ErrorStrong #8A4444`, no Groups, hidden Tor, UI-owned TextFieldState, events-as-state | R | §3–§5 |
| New-screens design | `#AD66FF` / `#8E7CA8` primary swap, "Balanced", `vpn_lock`, E3 erase, "Same device ID ✓", silent probing | R | §3–§5 |
| Foundation design | 4 tabs, NetworkStatus route, `displayName` in power slot, sweep→EXPIRED for IN_MESH, "Handed to recipient's device", thin MeshController, API < 31 scrim, `#6A6A74` / `#8C7CA8` | R | §3–§6 |
| N1 (new) | NearbyService's separate KeyManager / DatabaseRepository caches | new, verified `NearbyService:72-73` | Constructor injection, P2c |

### Critical files for implementation
- C:\Users\tasim\Projects\NEXA-offline-messenger\app\src\main\java\com\asylo\nexa\data\network\nearby\NearbyService.kt
- C:\Users\tasim\Projects\NEXA-offline-messenger\app\src\main\java\com\asylo\nexa\NexaApp.kt
- C:\Users\tasim\Projects\NEXA-offline-messenger\app\src\main\java\com\asylo\nexa\data\network\dtn\DTNMessageManager.kt
- C:\Users\tasim\Projects\NEXA-offline-messenger\app\src\main\java\com\asylo\nexa\service\NexaMessagingService.kt
- C:\Users\tasim\Projects\NEXA-offline-messenger\app\src\main\java\com\asylo\nexa\di\AppModule.kt
- C:\Users\tasim\Projects\NEXA-offline-messenger\app\build.gradle.kts
- C:\Users\tasim\Projects\NEXA-offline-messenger\app\src\main\AndroidManifest.xml