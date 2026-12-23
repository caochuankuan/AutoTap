# AutoTap

[中文](./README.md) | **English**

AutoTap is a lightweight Android UI automation app with three execution backends: **Accessibility**, **Shizuku**, and **Root**. All three share the same flow runner and node-matching engine, allowing you to launch apps or specific Activities, locate and tap text nodes, scroll with retry, and dismiss occasional popups or ads.

## Features

- **Three Execution Modes**:
  - `Accessibility`: Uses `AccessibilityService` to read the view hierarchy and perform `ACTION_CLICK` or gesture taps. Fast and requires no PC or Root; can launch `exported="true"` Activities that have no extra permission guards.
  - `Shizuku`: Uses `dev.rikka.shizuku` to execute `am start`, `uiautomator dump`, and `input` under Shizuku privileges.
  - `Root`: Runs shell commands via `su -c` (uid 0), capable of launching non-exported (`exported="false"`) internal Activities.
- **Flow Builder**:
  - Create, switch, and delete multiple flows with local persistence.
  - Four step types: `Open App`, `Find & Click`, `Wait`, and `Back`, with reorder, edit, and delete actions.
  - `Open App` uses a single input supporting `pkg`, `pkg/.SubActivity`, and `pkg/full.Activity$Inner`, paired with built-in App and Activity pickers (search, `exported` filter, and badges).
- **Smart Matching & Popup Handling**:
  - Match priority: exact `text` > exact `contentDesc` > partial `text` > partial `contentDesc` > `viewId`, favoring clickable nodes while penalizing oversized containers.
  - Scrolls downward when a target is not on the current screen, detects the bottom via a screen fingerprint (labels + top bounds), and stops on max scroll count or timeout.
  - Optional steps: toggle `Skip if not found (optional)` on any `Find & Click` step so a timeout logs a warning and continues instead of aborting the flow.
  - Popup/Ad watcher: global configurable dismiss keywords (defaults: `跳过`, `我知道了`, `暂不更新`, `以后再说`, `下次再说`, `不再提示`) using exact matching while automatically avoiding the current step's target text, capped per step to avoid loops.
- **Floating Node Picker**:
  - Draggable foreground overlay bubble. Switch to any target app, tap the bubble (it hides briefly so it stays out of the dump), filter captured nodes by keyword, and tap any item to append a click step to the current flow.
- **Live Updates Notifications**:
  - Posts ongoing progress updates using `NotificationCompat.ProgressStyle` and `setRequestPromotedOngoing(true)`, with dynamically rendered Bitmap progress icons (such as `1/5`).
- **Import & Export**:
  - Versioned JSON format (`version: 1`) supporting single-flow or full backup export, optional inclusion of popup watcher settings, clipboard copy, system share sheet, and SAF `.json` file import/export (no storage permissions needed).
  - Import auto-detects single or multiple flows, regenerates UUIDs to prevent collisions, appends by default (deduplicating names with `(2)` etc.), and offers optional full replacement or watcher overwrite.

## UI & Usage

1. **Header Status Pill**: Shows the active mode and readiness. Tap when unconfigured to jump straight to setup/authorization, or tap when ready to open the menu.
2. **Overflow Menu (`⋮`)**: Grouped into `Execution Mode`, `Flow Management`, and `Tools & Info`, covering mode switching, status refresh, creating/deleting flows, import/export, floating picker toggle, popup watcher config, and the in-app guide.
3. **Execution Console**: Dark monospace log panel showing step timings, matched coordinates, watcher triggers, and errors, with one-tap clear.
4. **Permissions & Setup**:
   - Accessibility: Enable `AutoTap 无障碍执行器` in system Accessibility settings.
   - Shizuku: Start the Shizuku service first, then grant permission from AutoTap.
   - Root: Allow `su` access for AutoTap in Magisk or KernelSU.
   - Floating Picker: Grant `Display over other apps` on first toggle.
   - Live Updates: Allow notifications and check your ROM's notification promotion/live activity toggle if present.

## Environment & Build

- `compileSdk` / `targetSdk`: `37` (Android 17)
- `minSdk`: `26`
- `AGP`: `9.3.1` (built-in Kotlin)
- `Gradle`: `9.6.1`
- `Compose Compiler Plugin`: `2.4.0`
- `JDK`: `17+` (built with Android Studio's bundled JBR 21)

This project does not include `gradlew`. Use a local Gradle 9.6.1 installation:

```bash
# Run unit tests and build both Debug and Release APKs
gradle --no-daemon testDebugUnitTest assembleDebug assembleRelease

# Build Release APK only (R8 minify, optimization, and resource shrinking enabled)
gradle --no-daemon assembleRelease
```

### Signing

Both `debug` and `release` variants share the signing config read from `keystore.properties` (pointing to `app/release.jks`):

```properties
storeFile=app/release.jks
storePassword=<your-store-password>
keyAlias=<your-key-alias>
keyPassword=<your-key-password>
```

`*.jks`, `*.keystore`, and `keystore.properties` are excluded in `.gitignore`. Generate your own keystore via `keytool` and create `keystore.properties` if setting up a fresh clone.

## Automated Releases (GitHub Actions)

The repository includes [.github/workflows/release.yml](./.github/workflows/release.yml), which runs unit tests, builds and signs the Release APK (with R8 minification, optimization, and resource shrinking), and publishes it to [GitHub Releases](https://github.com/caochuankuan/AutoTap/releases) whenever a `v*` tag is pushed (or when triggered manually via `workflow_dispatch`).

Configure the following 4 Secrets under `Settings -> Secrets and variables -> Actions`:

- `KEYSTORE_BASE64`: Base64-encoded `release.jks`
- `KEYSTORE_PASSWORD`: Keystore password (`storePassword`)
- `KEY_ALIAS`: Key alias (`keyAlias`)
- `KEY_PASSWORD`: Key password (`keyPassword`)

Example release command:

```bash
git tag v1.0.1
git push origin v1.0.1
```

## Project Structure

```text
app/src/main/java/com/autotap/app/
├── MainActivity.kt              # Main screen, header & overflow menu, SAF/share/permission callbacks
├── MainViewModel.kt             # UI state, persistence, floating picker bridge, import/export
├── model/
│   └── AutomationModels.kt      # Modes, steps, nodes, watcher config, LaunchTarget parser
├── data/
│   ├── FlowCodec.kt             # JSON import/export codec and validation
│   └── FlowRepository.kt        # SharedPreferences persistence and default presets
├── backend/
│   ├── AutomationBackend.kt     # Common backend interface
│   ├── FlowRunner.kt            # Flow execution, scrolling, optional steps, popup watcher
│   ├── NodeMatcher.kt           # Weighted node matching, exact watcher matching, fingerprints
│   ├── UiDumpParser.kt          # uiautomator XML parser
│   ├── AutoTapAccessibilityService.kt
│   ├── AccessibilityAutomationBackend.kt
│   ├── ShellAutomationBackend.kt
│   ├── ShizukuAutomationBackend.kt
│   ├── RootAutomationBackend.kt
│   ├── ProcessUtils.kt          # Process and ShizukuRemoteProcess timeout handling
│   ├── FloatingPickerService.kt # Foreground floating picker bubble and overlay panel
│   ├── PickerBridge.kt          # Service-to-ViewModel communication
│   └── LiveUpdateNotifier.kt    # Live Updates progress notification and Bitmap badge renderer
└── ui/
    ├── theme/Theme.kt           # Palette, typography, and shapes
    └── components/
        ├── AutoTapControls.kt   # Custom segmented track, modal dialog, inputs, toggles, buttons
        ├── StepEditorDialog.kt  # Step editor, app picker, and Activity picker dialogs
        ├── FlowDialogs.kt       # New flow, popup watcher, and about/guide dialogs
        └── TransferDialog.kt    # Import/export dialog
```

## Known Limitations

- `uiautomator dump` and Accessibility only inspect currently instantiated view hierarchies (`RecyclerView` / `LazyColumn` off-screen items rely on scrolling).
- Custom-drawn surfaces (games, Canvas, some WebView/Flutter views) may expose no text nodes; OCR fallback is not currently included.
- Under Shizuku/Root mode, pages with continuous animations can slow down or occasionally fail `uiautomator dump` (2 retries are built in).
- Accessibility mode cannot start non-exported (`exported="false"`) or privileged Activities; use Root mode (or Root-backed Shizuku) for those.
- Node matching does not yet clip to screen bounds, so eagerly laid-out off-screen nodes inside a `ScrollView` could be matched.

## Notes

- [proguard-rules.pro](./app/proguard-rules.pro) keeps the reflectively invoked `Shizuku.newProcess` method and related classes so Shizuku mode keeps working with R8 enabled.
- Unit tests live under `app/src/test/` covering node/watcher matching (`NodeMatcherTest`), launch component parsing (`LaunchTargetTest`), and JSON import/export validation (`FlowCodecTest`).

## License

This project is licensed under the [GNU General Public License v3.0 (GPL-3.0)](./LICENSE).
