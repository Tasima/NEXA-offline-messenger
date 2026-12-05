# NEXA design system

NEXA's UI is dark-only Material 3 Expressive, built from the tokens and components in `app/src/main/java/com/asylo/nexa/core/designsystem/`. This page lists the tokens with their roles and measured contrast, the components and their rules, the icon and accessibility policies, how the Ghost identity changes the theme, and where the shipped app deviates from the NEXA UI design specification.

Paths below are relative to `app/src/main/java/com/asylo/nexa/core/designsystem/` unless they start with `app/`.

| Package | Contents |
|---|---|
| `theme/` | `Color.kt` (`NexaPalette`), `ColorScheme.kt` (`NexaDarkColorScheme`), `NexaColors.kt`, `Type.kt`, `Shape.kt`, `Dimens.kt`, `Motion.kt`, `Theme.kt` (`NexaTheme`) |
| `component/` | Shared composables; `ephemeral/` for time and delivery, `statusbar/` for the global status bar |
| `icon/` | `NexaIcons` and `NexaIcon` |
| `preview/` | `NexaPreviews` and `NexaPreviewMatrix` |

Feature code reads tokens through `NexaTheme.colors`, `NexaTheme.textStyles`, `NexaTheme.dimens`, `NexaTheme.motion` and `MaterialTheme` (typography, shapes, colour scheme). It never declares its own colours or font sizes. Spacing is not there yet: new feature code reads it from `NexaTheme.dimens`, but most existing screens still use `dp` literals for padding and gaps, to be moved to the spacing tokens as those screens change.

## Colour

### Palette

Contrast ratios are WCAG ratios measured by `ContrastTest` (`app/src/test/java/com/asylo/nexa/core/designsystem/theme/ContrastTest.kt`). Text needs at least 4.5:1; icons, borders and other non-text UI need at least 3:1. "In a bubble" means on PrimaryContainer, the outgoing bubble.

| Token (`NexaPalette`) | Hex | Role | Contrast |
|---|---|---|---|
| `Black` | `#0A0A0C` | App background; M3 `background` and `surface` | OnSurface 16.19 |
| `Surface` | `#121215` | Status bar, navigation bar, sticky composer; M3 `surfaceContainer` | OnSurface 15.30 |
| `SurfaceElevated` | `#1A1A1E` | Cards, incoming bubble, bottom sheets; M3 `surfaceContainerHigh` and `surfaceVariant` | OnSurface 14.20, Muted 6.06 |
| `SurfaceOverlay` | `#222226` | Dialogs, menus, snackbars, critical cards, avatar background; M3 `surfaceContainerHighest` and `surfaceBright` | OnSurface 12.97, Muted 5.54 |
| `SurfaceContainerLow` | `#0F0F12` | M3 `surfaceContainerLow` only | not for text |
| `Primary` | `#7C8CA8` | Interactive elements, focus ring, fresh TTL arc | on Black 5.82 |
| `OnPrimary` | `#0A0A0C` | Label on Primary | 5.82 (white would be 3.40, failing) |
| `PrimaryContainer` | `#2A3140` | Outgoing bubble | OnSurface 10.66, Muted 4.55 |
| `InversePrimary` | `#4A5874` | M3 `inversePrimary` | — |
| `Secondary` / `SecondaryContainer` | `#8A93A6` / `#24282F` | M3 `secondary`; the container is the navigation indicator | — |
| `NeonBlue` | `#00D4FF` | Standard accent: Standard onboarding button, own-identity marker | on Black 11.17; Black label 11.17 |
| `NeonBlueContainer` | `#08303A` | Standard identity chip | — |
| `GhostViolet` | `#A58CE0` | Ghost accent: Ghost button, Ghost marker and avatar ring; M3 `tertiary` | on Black 7.00; Black label 7.00; on SurfaceElevated 6.14 |
| `GhostVioletContainer` | `#2E2840` | Ghost chip; M3 `tertiaryContainer` | GhostViolet on it 4.97 (UI); OnSurface 11.50 |
| `Success` | `#5C9A6C` | Sent directly, connected, trusted, granted | on Black 5.93; Black label 5.93; glyph in a bubble 3.90 (UI) |
| `Warning` | `#B89C5C` | Queued, forwarded, low battery, battery saver, aging TTL | on Black 7.49; in a bubble 4.93 |
| `Error` | `#A85C5C` | Danger fill and error glyphs on dark surfaces; **never text** | on Black 4.10 (UI); in a bubble 2.70 (fails) |
| `OnError` | `#FFFFFF` | Label on Danger | 4.83 |
| `ErrorText` | `#D08A8A` | Error text; error and critical glyphs and arcs in bubbles and on the ring track | on Black 7.24, SurfaceElevated 6.35, SurfaceOverlay 5.80, in a bubble 4.77 |
| `ErrorContainer` / `OnErrorContainer` | `#3A2222` / `#E8B4B4` | Error banners | 8.11 |
| `OnSurface` | `#E8E8EC` | Primary text | see the surfaces above |
| `OnSurfaceMuted` | `#9898A0` | Secondary text | on Black 6.91 |
| `Outline` | `#74747E` | Secondary button border, chip border, switch track | on Black 4.28, SurfaceElevated 3.75, SurfaceOverlay 3.43 (UI) |
| `OutlineVariant` | `#2E2E34` | Decorative dividers and the TTL ring track only | — |
| `TtlFresh` / `TtlAging` / `TtlCritical` | Primary / Warning / Error | TTL arcs | on the track 3.97 / 5.11 / 2.79 (fails) |
| `TtlCriticalOnContainer` | = ErrorText | Every critical and expired arc | on the track 4.94 |
| `Scrim` | `#000000` at 60% | Behind dialogs and sheets | — |

On the status bar (Surface): Muted 6.53, Warning 7.08, Success 5.60, ErrorText 6.84 for labels; the Ghost marker 6.61 and the Error glyph 3.87 as UI.

### Colour rules

- Primary and every state colour are the same in Standard and Ghost. Only the accent and its container change (see [Ghost theming](#ghost-theming)).
- State colours appear only for connectivity, power, delivery, TTL and trust. Charging uses OnSurface, not Success. Neutral placeholders ("Soon", "Not available") never use Warning or Error.
- `Error` (`#A85C5C`) is for fills and glyphs only. Error **text** always uses `ErrorText` (`#D08A8A`).
- Naming trap: the design's "Surface" (`#121215`) is M3 `surfaceContainer`; M3 `surface` is Black. The KDoc in `Color.kt` says so.
- Bottom sheets use `NexaModalBottomSheet`, whose container is SurfaceElevated. The M3 default (`surfaceContainerLow`) is 1.03:1 against Black and invisible.

### Colour scheme

`NexaDarkColorScheme` (`theme/ColorScheme.kt`) is one fixed `darkColorScheme`; NEXA never uses dynamic colour or a light theme. Surfaces map as in the palette table, `surfaceTint` is Black (no tonal tint), `tertiary` is GhostViolet, and the fixed roles are set to the same values. `NexaColors` (`theme/NexaColors.kt`) adds the NEXA roles M3 lacks: `accent`, `accentContainer`, the state colours, the TTL colours, `bubbleOutgoing` (PrimaryContainer), `bubbleIncoming` (SurfaceElevated), `focus` (Primary), `scrim` and `isGhost`.

## Typography

`NexaTypography` (`theme/Type.kt`) uses the system font (`FontFamily.Default`). Sizes are sp, line heights in brackets.

| Style | Size (line) | Weight | Use |
|---|---|---|---|
| `displayLarge` / `displayMedium` / `displaySmall` | 32 (40) / 28 (36) / 24 (32) | Normal | Onboarding hero text |
| `headlineLarge` | 24 (32) | Medium | Large titles |
| `headlineMedium` | 20 (28) | Medium | Screen titles, including Chat |
| `headlineSmall` | 18 (24) | Medium | Section titles in sheets |
| `titleLarge` / `titleMedium` / `titleSmall` | 18 (24) / 14 (20) / 13 (18) | SemiBold | Card and row titles |
| `bodyLarge` | 15 (22) | Normal | Message text |
| `bodyMedium` / `bodySmall` | 14 (20) / 12 (16) | Normal | Body copy, supporting text |
| `labelLarge` | 14 (20) | Medium | Buttons |
| `labelMedium` | 12 (16) | Medium | Essential captions: "Not sent", time left, navigation labels, fingerprint subtitles |
| `labelSmall` | 10 (14), +0.4 tracking | Medium | Non-essential metadata only |

Monospace styles for fingerprints (`NexaTheme.textStyles`, `NexaTextStyles`), all with +0.5 tracking:

| Style | Size (line) | Use |
|---|---|---|
| `mono` | 13 (18), Medium | Inline fingerprints; the smallest size for comparing keys |
| `monoSubtitle` | 12 (16), Normal | Fingerprint subtitles |
| `monoVerify` | 20 (28), Medium | The Verify screen |

## Shapes

`NexaShapes` (`theme/Shape.kt`): extraSmall 4 dp, small 8 dp (Text button), medium 12 dp (buttons, cards), large 16 dp, extraLarge 20 dp (dialogs).

`NexaBubbleShapes`: outgoing 16/16/4/16 dp with the small corner at the bottom end; incoming 16/16/16/4 dp with the small corner at the bottom start. Both follow layout direction, so they mirror in RTL.

## Dimensions

`NexaDimens` (`theme/Dimens.kt`, read through `NexaTheme.dimens`):

| Group | Values |
|---|---|
| Spacing | `spaceXxs` 2, `spaceXs` 4, `spaceS` 8, `spaceM` 12, `spaceL` 16, `spaceXl` 24, `spaceXxl` 32 |
| Status bar | `statusBarMinHeight` 40 (48 at font scale 1.3 and above) |
| Buttons and touch | `buttonHeight` 52, `textButtonHeight` 44 (inside a 48 touch target), `minTouch` 48 |
| Icons | `iconSmall` 16, `iconMedium` 20, `iconLarge` 24 |
| Avatars | `avatarSmall` 40, `avatarLarge` 64 |
| Other | `ttlRing` 20, `focusRing` 2 |

`ThemeRulesTest` pins the status bar, button, touch-target, TTL-ring and focus-ring sizes; the spacing, icon and avatar sizes are not tested.

## Motion and Reduce motion

`NexaMotion` (`theme/Motion.kt`) carries `reduced` and three timings: `pulseMs` 1000 (Queued pulse), `rotationMs` 2000 (Forwarded rotation), `criticalPulseMs` 800 (critical TTL pulse).

- Reduce motion is a setting with three values, `ReducedMotionPreference` System, On and Off, stored in `nexa_ui_prefs`. `rememberReducedMotion` resolves it: On, or System while Android's animator duration scale is 0 (followed live with a `ContentObserver`). Previews and inspection mode are always reduced.
- When reduced, `NexaTheme` installs `ReducedMotionScheme`, which snaps all six M3 motion specs, so navigation transitions and component animations stop too.
- Every infinite animation (spinner, pulse, rotation, critical pulse) checks `NexaTheme.motion.reduced` and shows a static state instead.
- Navigation transitions are a quarter-width slide plus fade, mirrored in RTL, taking their specs from `MaterialTheme.motionScheme`.

## Theme

```kotlin
NexaTheme(identityMode = NexaIdentityMode.Standard /* or Ghost */, reducedMotion = rememberReducedMotion(pref)) { ... }
```

`NexaTheme` (`theme/Theme.kt`) provides `LocalNexaColors`, `LocalNexaTextStyles`, `LocalNexaMotion` and `LocalNexaDimens`, then `MaterialExpressiveTheme` with the fixed colour scheme, `NexaShapes`, `NexaTypography` and either `MotionScheme.standard()` or `ReducedMotionScheme`. The shell picks the identity mode from the signed-in account; onboarding always runs in Standard, except Ghost setup, which runs in Ghost.

## Components

All components live in `component/`, take a `modifier`, and have `@NexaPreviews` previews.

| Component | Purpose | Key rules |
|---|---|---|
| `NexaButton` | The app's button | Variants `Primary` (fill), `Secondary` (1 dp Outline border), `Danger` (Error fill, white label) and `Text` (8 dp corners, 44 dp visual in a 48 dp target). `loading` keeps the width, shows a spinner, ignores clicks and says "Loading". `containerColorOverride` exists only for the NeonBlue and GhostViolet onboarding buttons. 52 dp high. |
| `NexaCard` | Grouped content | SurfaceElevated, no elevation, 12 dp corners. `critical = true` uses SurfaceOverlay, 4 dp elevation and a 1 dp OutlineVariant border. |
| `NexaTopBar` | Screen top bar | `headlineMedium` title, optional (mono) subtitle, `NexaTopBarNavigation` Back, Close or None. Not used by Chat, which has its own header. |
| `NexaTextField`, `NexaSecureTextField` | Text input | Built on `TextFieldState` with persistent labels and error semantics. The secure field has a 48 dp "Show password" toggle; while hidden, accessibility services get only the mask. |
| `NexaModalBottomSheet` | Every bottom sheet | SurfaceElevated container; Back dismisses. |
| `NexaConfirmDialog` | Confirmations | SurfaceOverlay, 20 dp corners; a destructive confirm uses the Danger button. |
| `NexaSnackbarHost` | Snackbars | SurfaceOverlay, OnSurface text, Primary action. |
| `FingerprintText` | Key fingerprints | Forms `Short` (16 hex), `Verify` (32 hex) and `Full` (64 hex), inline or in a grid, in monospace. Read aloud group by group; copying marks the clip as sensitive. |
| `PeerAvatar` | People and devices | A mirrored 5×5 identicon in Primary on SurfaceOverlay (no state colours), initials without a key, a photo only for the signed-in Standard user. Ghost adds a GhostViolet ring. A recognition aid, not a security check. |
| `TrustChip` | Trust level | `verified_user` "Trusted by you" (Success), `gpp_maybe` "Unverified" (muted), `block` "Blocked" (ErrorText). Icon plus text, never colour alone. |
| `PresenceLabel` | Connected, in range, away, connecting | An 8 dp dot plus text. |
| `NotAvailableBadge`, `NotAvailableBanner`, `NotAvailableScreen` | Features that aren't built | Neutral colours; copy says what is missing and what not to assume. Disables the control only. |
| `EmptyState` | Empty lists | Icon, title, optional body and action. |
| `SectionHeader` | List sections | `labelSmall` upper case, muted, marked as a heading. |
| `SettingsRow`, `SettingsRadioGroup` | Settings rows | Switch rows are `toggleable` and radio rows `selectable` on the whole row, inside a `selectableGroup`. Trailing chevron, value, switch or radio. |
| `HoldToConfirmButton` | Panic sign-out | Danger, 52 dp, a ring fills over a 2 s hold with haptic ticks. Its accessibility click always opens a confirm dialog, so TalkBack, Switch Access and Voice Access can use it. |
| `nexaNavigationSuiteItemColors` | Tabs | SecondaryContainer indicator; the selected tab shows its filled icon in OnSurface, others the outline icon in muted. |
| `Modifier.nexaFocusRing` | Keyboard focus | A 2 dp Primary border on clickable cards, rows, bubbles and the status bar. |

### Time and delivery (`component/ephemeral/`)

| Component | Purpose | Key rules |
|---|---|---|
| `DeliveryStateIcon` | Delivery state of a sent message | Sending: spinner (reduced: `schedule`). Queued: `schedule` inside a `TtlIndicator`, Warning, pulsing. Forwarded: `sync`, Warning, rotating while the relay window is open. Sent directly: `done`, Success. Expired: `timer_off`. Not sent: `error`. Expired and failed glyphs are `#D08A8A` in a bubble and Error elsewhere; their captions are ErrorText. Unknown: no glyph, "Status unavailable". Always paired with a text caption. |
| `TtlIndicator` | Time left in a real relay window | A 20 dp depletion ring. `ttlPhaseOf`: Fresh below 50% consumed, Aging 50 to 80%, Critical above 80%, Expired at 100%. Critical and expired arcs always use `#D08A8A`. The critical pulse is stroke 2 to 3 dp and alpha 1 to 0.7 over 800 ms. Exposes progress and "42 minutes left" to accessibility. Used only where an expiry is real: queued messages in chat, Message info and the relay queue. |
| `EphemeralText` | Fading caption | After 50% of the window, alpha 1 to 0.3 and blur 0 to 4 dp (API 31+); in the last 20% the colour moves to `#D08A8A`. Semantics always carry the full text. Used only for relay-queue captions whose value is shown elsewhere too; never on message text. |

### Status bar (`component/statusbar/`)

`GlobalStatusBar` sits above every main screen except Scanner and FindDevice.

- Layout: on Surface, at least 40 dp high (48 dp at font scale 1.3 and above). Left `PowerProfileIndicator`, centre `ConnectivityIndicators`, right `BatteryImpactIndicator` and `LastContactLabel`.
- `PowerProfileIndicator`: Charging (OnSurface), Saver and Low (Warning), Critical (Error glyph, ErrorText label), Normal (muted). Ghost puts a `visibility_off` marker in the accent first.
- `ConnectivityIndicators`: Bluetooth and Wi-Fi as off, idle or active glyphs; Tor always `layers_clear`, muted, "Tor not available in this build"; the connected count in Success, hidden at 0. An override replaces the radios when the mesh can't run: "No access", "Mesh off" or "Relay paused" (Warning), or "Mesh starting" (neutral).
- `BatteryImpactIndicator`: shape-coded hollow, half or filled, described as estimated.
- `LastContactLabel`: "now", "3m", "2h" or a dash; the wording is "last contact", never "sync".
- At font scale 1.5 and above the labels are hidden visually but stay in the description.
- Accessibility: the whole bar is one Button node with a one-sentence description and the action "Open connectivity and power"; a polite live region announces only changes in the connected count.

## Icons

- Icons are Material Symbols Rounded (weight 400, fill 0, 24 px, Apache 2.0) converted to vector drawables in `app/src/main/res/drawable/`, named `ic_sym_<symbol>.xml`.
- Each drawable uses `android:fillColor="@android:color/white"` and no `android:tint`; `NexaIcon` tints it at runtime with the content colour.
- `arrow_back`, `chevron_right`, `send` and `logout` set `android:autoMirrored="true"`.
- Selected tabs use filled variants: `ic_sym_forum_fill`, `ic_sym_radar_fill`, `ic_sym_fingerprint_fill`.
- Every icon is registered in `NexaIcons` (`icon/NexaIcons.kt`) and drawn with `NexaIcon(icon, contentDescription)`. Decorative icons pass a null description; meaningful ones say what they mean, not what they look like.
- Never add `androidx.compose.material:material-icons-extended`; it is frozen and huge. `gradle/libs.versions.toml` carries the same warning.
- Besides the symbols, `res/drawable/` holds `ic_nexa_mark` and `ic_splash_mark` (brand marks), `ic_chat` (notification icon) and the adaptive launcher icon's layers: `ic_launcher_background` (`nexa_black`), `ic_launcher_foreground` (the coloured mark of `ic_splash_mark`) and `ic_launcher_monochrome` (the same mark in one colour, for Android 13+ themed icons). The legacy `mipmap-*/ic_launcher*.png` icons for Android 7.x are the same mark on `nexa_black`; `LauncherIconTest` checks that all of them match.

To add an icon: download the Rounded symbol as an Android vector, rename it `ic_sym_<name>.xml`, set the fill to white and remove `android:tint`, add `autoMirrored` if it points in a direction, add it to `NexaIcons`, and check it in the RTL preview.

## Accessibility rules

- **Contrast**: text at least 4.5:1, icons and borders at least 3:1. A new colour pairing gets a line in `ContrastTest`.
- **Never colour alone**: presence has a dot and text, trust has an icon and text, delivery has a glyph and a caption, battery impact is shape-coded.
- **Touch targets** are at least 48 dp. The only exception is the full-width status bar at normal font sizes (40 dp), which has a second route to the same screen (You, then Connectivity and power) and grows to 48 dp at font scale 1.3.
- **Font scale**: every screen works at 2.0. Essential text is never `labelSmall`; text wraps instead of clipping; the status bar hides its labels at 1.5.
- **RTL**: layouts use start and end, directional icons mirror, bubble shapes and transitions mirror.
- **Semantics**: rows with a switch or radio are one toggleable or selectable node; section headers are headings; fingerprints are read group by group; the status bar is one merged button; hold-to-confirm has a click alternative; password fields expose only the mask while hidden.
- **Motion**: everything respects Reduce motion; nothing flashes.
- **Focus**: clickable cards, rows, bubbles and the status bar show `nexaFocusRing`.
- **Previews**: `@NexaPreviews` renders every screen at font scale 1.5 and 2.0 and in Arabic; `NexaPreviewMatrix` adds both identity modes with reduced motion.

## Ghost theming

A Ghost account is the same app with a different accent and stricter privacy defaults:

- `GhostNexaColors` copies `StandardNexaColors` with `accent` GhostViolet (`#A58CE0`), `accentContainer` GhostVioletContainer (`#2E2840`) and `isGhost = true`. Nothing else changes colour.
- The Ghost marker (`visibility_off` in the accent) leads the status bar's power indicator, and the Ghost avatar has a violet ring.
- Screen security is always on: `FLAG_SECURE`, and no Recents screenshot on Android 13+. The "Block screenshots" switch shows on and locked.
- The relay notification shows only "NEXA is running" with secret lock-screen visibility.
- No photo, no profile editing and no QR share button; the You title is "Ghost" and the account is identified by its fingerprint.
- Ghost setup always runs inside `NexaTheme(Ghost)`, with screen security on for the whole flow.

## Spec deviations

Where the shipped app differs from the NEXA UI design specification, and why:

1. **Relay window instead of a TTL picker.** The composer has a non-cycling "1h" chip that opens a Relay window sheet. It explains that NEXA retries for one hour and lists 5 minutes, 15 minutes and 24 hours as not supported yet. Relays keep bundles for one hour regardless, and messages never self-destruct.
2. **EphemeralText only in the relay queue.** It fades relay-queue captions whose value also appears elsewhere, never message text, because messages don't expire. Its colour moves to `#D08A8A`, not to the failing `#A85C5C`.
3. **TtlIndicator only for real expiries.** It appears only around a queued message's glyph in chat, in Message info and in the relay queue, always bound to the message's real relay window.
4. **"Delivered" reads "Sent directly".** There is no end-to-end acknowledgement; the state only means the bytes reached a connected recipient.
5. **Chat header.** The specification's "ephemeral status" became an Open or Encrypted security chip plus presence, in a custom `ChatTopBar` (`feature/chat/component/ChatTopBar.kt`) rather than `NexaTopBar`.
6. **Error colour.** `#A85C5C` is used only for fills and glyphs; error text uses `#D08A8A`, because `#A85C5C` fails as text on every surface.
7. **labelSmall.** 10 sp is used only for non-essential metadata; essential captions use `labelMedium` (12 sp).
8. **Status bar height.** It grows from 40 dp to 48 dp at font scale 1.3 and hides its labels at 1.5.
9. **Critical card.** It gets a 1 dp OutlineVariant border, because shadows don't show on black.
10. **Critical TTL pulse.** It animates stroke width (2 to 3 dp) and keeps alpha at 0.7 or more, and the critical arc always uses `#D08A8A`, because `#A85C5C` is 2.79:1 on the track.
11. **Reduce motion.** Every infinite animation stops, and the M3 motion scheme snaps.
12. **Button naming.** The specification's "Ghost button" is the `Text` variant of `NexaButton`, so it isn't confused with the Ghost identity.
13. **"Last sync" reads "last contact".** NEXA has nothing to sync with; the label shows the last time a peer was connected.

Also changed while building:

- The status bar's override has four states, adding "Relay paused" (Android stopped the relay service) and "Mesh starting" to the specification's "No access" and "Mesh off".
- Bottom sheets use SurfaceElevated rather than the M3 default container, which is invisible on black.
