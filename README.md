# BM Harbor Spatial

A native **PICO OS 6** spatial app (Kotlin, PICO Spatial SDK 6.3.4) built by **Association Berry-Mappemonde** for the PICO spatial hackathon.
A holographic chart canvas on an easel shows the NAVIGUIDE 2027 expedition corridor (La Rochelle → Marigot). Point and pinch a harbour beacon
and the table zooms from corridor scale to harbour scale and explains, in 3D, **why a port-of-entry record is or is not ready** for the
harbour call: route stop vs official record, the gap in km, the source age, and the EEZ (Marine Regions v12) each point falls in.

> Harbour-call preparation and science outreach tool — not for navigation. Does not replace official ENC charts.

Fully offline: zero Android permissions (no `INTERNET`), no network call, no audio, data bundled in the APK.

## Repository layout

| Path | What it is |
|---|---|
| `pico-android/` | **Deliverable.** Native PICO OS 6 Kotlin project (Gradle, Compose, Spatial SDK 6.3.4). |
| `shared/` | The data contract: `harbor_spatial_bundle.json`, `design_tokens.json`, `evaluator_test_vectors.json`. |
| `spatial-workbench-web/` | Phase 1 browser workbench (React + Three.js) used to design and test the scene before the headset. |
| `scripts/build_bundle.py` | Deterministic bundle builder from the public BM repositories. |
| `scripts/sync_shared.py` | Copies `shared/` into `pico-android/` and generates `HarborTokens.kt`; `--check` verifies SHA-256. |
| `docs/MAC_EMULATOR_STEP4.md` | Copy-paste run for the PICO OS 6 emulator step on the MacBook Air M2 (calibration + jury screenshots). |

## Verdict rules (same in Kotlin and TypeScript)

Computed by `HarborEvaluator.kt` / `harborEvaluator.ts`, checked against every vector in `shared/evaluator_test_vectors.json`
(thresholds: `review_gap_km` 1.0, `block_gap_km` 5.0, `review_age_days` 180, `block_age_days` 365).

- **BLOCKED** if any of: zone mismatch (route-stop EEZ ≠ record EEZ, or unknown route-stop EEZ), gap > 5 km,
  source older than 365 days (age > 365).
- **NEEDS_REVIEW** if not blocked and any of: no official record, 1.0 ≤ gap ≤ 5.0 km, 180 ≤ age ≤ 365 days,
  record not validated, invalid or future source date.
- **READY** otherwise (gap < 1.0 km and age < 180 days, same EEZ, validated record, valid source date).

Boundaries: exactly 1.0 km and exactly 5.0 km are NEEDS_REVIEW; exactly 180 and exactly 365 days are NEEDS_REVIEW.
A missing record gives `NO_OFFICIAL_RECORD` only (no gap, age or zone check). Distances use haversine on R = 6371 km and
are compared unrounded (display rounds half-up to 0.1 km); age is whole UTC calendar days to the fixed reference date **2026-12-06**.

Live data: **Ajaccio → READY** (0.8 km, 102 days, same EEZ 5677); **Marigot → BLOCKED** (`ZONE_MISMATCH`, `GAP_OVER_LIMIT`, 12.9 km).

## Jury flow on the PICO OS 6 emulator (≤ 3 minutes, ~2 minutes in practice)

1. Launch **BM Harbor Spatial**. The chart canvas appears ~1.1 m ahead on an easel (80° from horizontal, near-vertical, centre at 1.30 m, facing you), with the cyan corridor and two beacons (one detail panel appears in front of the canvas, at about eye height, once a harbour is selected):
   `Ajaccio · READY` (green) and `Marigot · BLOCKED` (red). The safety banner sits under the canvas.
2. Point at the Ajaccio beacon and pinch / click. The table zooms (1.4 s, ease-in-out) to harbour scale: route stop, official record,
   gap vector `0.8 km`, uncertainty halo, France EEZ outline.
3. ONE detail panel sits just above the canvas, centred, facing you, pitched down toward the eye (1.20 × 0.80 m, about 0.84 m away; its bottom edge is 5 cm above the canvas top, no overlap). It merges the former two: port name + status badge on top, then two collapsible sections, **Spatial diagnosis** (open by default: gap, source age, zone match, reasons, NaviMap-Ground) and **Official sources & clearance** (record, MRGID 5677, source date, `1 other record hidden: not validated.`), then a large **← Back to overview** button. Type is 3.25× the base scale (1.3× the previous merged panel). Texts are English or French according to the device language (`res/values`, `res/values-fr`).
4. Press **Back to overview**, then select Marigot: zone mismatch, `12.9 km` gap, the FR / UK (Saint-Martin / Anguilla) border highlighted,
   verdict BLOCKED with the two reasons.
5. Optional: show `adb logcat -s HarborSpatial` for the `1.0f.metersToDp` line and airplane mode to prove offline.

## Compare port records

Select either beacon, then **Compare ports**. The table shows both records against the same reference date. Choose **+90 days** or **+365 days** to see how the verdicts would change if neither source were refreshed. The app runs the same evaluator against a copy of each input. The chart, source data and original verdicts stay unchanged.

With the December 6 bundle, Ajaccio moves from READY to NEEDS REVIEW at +90 days (192 days old), then BLOCKED at +365 days (467 days old). Marigot remains BLOCKED because the gap and zone mismatch persist. An unavailable measurement appears as n/a. **Diagnosis** restores the selected port, and **View Marigot** or **View Ajaccio** opens the other port at the original reference date.

## Setup on a MacBook Air M2

```bash
brew install --cask zulu@17                       # JDK 17
export JAVA_HOME=$(/usr/libexec/java_home -v 17)
# Android Studio (Ladybug or newer) > SDK Manager: Android 15 (API 35), Platform-Tools
export PATH="$HOME/Library/Android/sdk/platform-tools:$PATH"
# PICO developer tools: install pico-cli and the PICO OS 6 emulator image (PICO developer portal)
pico-cli emulator start --watch
```

The Gradle 8.10.2 wrapper (`gradle-wrapper.jar`, SHA-256 `2db75c40…8448046`, identical to the official checksum) is committed,
so `./gradlew` works directly. Full emulator run (install pico-cli + platform-tools, calibration, screenshots):
[`docs/MAC_EMULATOR_STEP4.md`](docs/MAC_EMULATOR_STEP4.md).

## Commands

```bash
python3 scripts/sync_shared.py            # copy shared/ into pico-android + regenerate HarborTokens.kt (idempotent)
python3 scripts/sync_shared.py --check    # non-zero exit and the mismatching path if any copy drifted
cd pico-android
./gradlew testDebugUnitTest               # Kotlin evaluator vectors + live bundle + panel clearance tests
./scripts/build_and_install_emu.sh        # check, assembleDebug, adb install -r, am start
```

## dp ↔ metre verification

`shared/design_tokens.json` stores physical sizes in **metres**; `*_dp` values are design-time hints only. Kotlin converts at runtime with
`Float.metersToDp` / `Dp.toMeters` (`com.pico.spatial.ui.platform`) and never assumes 1 dp = 1 mm. On launch the app logs once:

```bash
adb logcat -s HarborSpatial    # expect: "1.0f.metersToDp = <N>.dp"
```

Note the value in the proof video; the table size (1.6 × 1.0 m) and panel size (0.95 × 0.80 m) follow from it automatically.

## Build status (2026-12-06)

Built and tested on Linux x86_64 (no emulator there):

| Item | Version |
|---|---|
| JDK | Eclipse Temurin 17.0.21.1+2 |
| Gradle (wrapper) | 8.10.2 |
| Android Gradle Plugin | 8.8.0 |
| Kotlin (+ Compose compiler, serialization plugins) | 2.0.0 |
| compileSdk / targetSdk / minSdk | 35 / 35 / 26 (platform android-35 rev 2, build-tools 35.0.0) |
| PICO Spatial SDK BOM | 6.3.4 (core, foundation, tracking, sense, ui:platform, ui:design, ui:foundation all resolve to 6.3.4) |
| androidx.lifecycle | 2.10.0 (unchanged — resolves fine with compileSdk 35 / Kotlin 2.0.0) |
| androidx.core (resolved transitively) | 1.16.0 |
| kotlinx-serialization-json | 1.7.3 |
| Web workbench tests | vitest 5.1.2 via yarn 1.22.22 |

- Compile fix: `ui/theme/Theme.kt` read nested token objects through a value (`s.PanelTitle.SIZE`), which Kotlin rejects;
  replaced by an import alias of `HarborTokens.TypeScale.SpatialPx`. No PICO Spatial SDK 6.3.4 API needed changing.
- Debug APK: `pico-android/app/build/outputs/apk/debug/app-debug.apk` (~12.5 MB, arm64-v8a, not committed).
- Permissions: source manifest has 0 `uses-permission`; the APK requests no Android system permission (no `INTERNET`).
  The only merged entry is androidx.core's app-private, signature-level
  `org.berrymappemonde.harborspatial.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (added automatically by androidx.core ≥ 1.9 for targetSdk ≥ 33).
- **Note for the jury — the one merged permission entry:** `org.berrymappemonde.harborspatial.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` is androidx.core's standard
  app-internal, signature-level permission (added automatically to every app with targetSdk ≥ 33). It grants zero network or system access.
  It is intentionally left as is: removing it would require adding a `uses-permission` line to the manifest. The manifest declares no `INTERNET` or any other permission.
- Emulator calibration (MacBook Air M2, macOS 26.6.2, PICO Emulator 6.3.0 / PICO OS 0.11.53, 2026-12-06): `1.0f.metersToDp = 1250.0.dp`
  (so 1 m = 1250 dp; table 1.6 × 1.0 m = 2000 × 1250 dp, panel 0.95 × 0.80 m = 1187.5 × 1000 dp). `ASSUMED_VOLUME_DISTANCE_M = 1.1` observed correct and kept
  (table centre z = ASSUMED_VOLUME_DISTANCE_M − Table.DISTANCE_M). No crash (0 FATAL EXCEPTION). Screenshots: `docs/screenshots/{overview,ajaccio,marigot}.png`.
  Note: the first cold launch hit an ANR (slow first start on the emulator); the relaunch ran normally. Rendering takes ~30 s to settle after each click on the emulator.

## Web workbench (Phase 1)

```bash
cd spatial-workbench-web
yarn install
yarn dev        # http://localhost:5173
yarn test       # 23 evaluator tests on the shared vectors
yarn build
```

## Install the APK

Judges: a debug-signed APK (`app-debug.apk`, no extra permission) is attached to the GitHub Release of this repository once published. Install it on the official PICO emulator with `adb install -r app-debug.apk` and launch it with `pico-cli app launch`, or build it yourself with `cd pico-android && ./gradlew assembleDebug`.

## Docs followed (PICO Space Program official documentation)

| Official source | How it is applied here |
|---|---|
| [Competition page and rules](https://pico-space-program.devpost.com/rules) | Android Track, PICO Spatial SDK in Kotlin; runs on the official PICO emulator; public repo with a licence in About; APK; testing instructions; demo video under 3 minutes (emulator only). |
| [Setup prompt, native Kotlin](https://picospaceprogram.com/setup/native-kotlin.md) | `pico-cli` 1.0.0 and the PICO Emulator 6.3.0; SpatialUI inside `PicoTheme`, no Material components. |
| [Spatial design guidelines](https://developer.picoxr.com/document/spatial-design/) and [Window](https://developer-cn.picoxr.com/en/document/spatial-design/window/) | One Volumetric `WindowContainer`, fixed world scale so the table keeps its physical size; rounded panels; hover cue without sound. |
| [HoverEffectComponent, Spatial SDK 6.3.4](https://developer.picoxr.com/spatial-api/6.3.4/spatialpack/core/com.pico.spatial.core.ecs/-hover-effect-component/index.html) | Each beacon has `InteractableComponent`, `CollisionComponent` and `HoverEffectComponent`. |
| [WindowContainer, Spatial SDK 6.3.4](https://developer.picoxr.com/spatial-api/6.3.4/spatialui/foundation/com.pico.spatial.ui.foundation.dsl/-window-container.html) | Manifest metadata plus `Modifier.windowConstraints` from token metres. |

Known gap kept on purpose: no sound (the app is silent and offline by design). The table (1.6 m wide at about 1.1 m) is calibrated for arm's-reach interaction and is wider than PICO's 65 degree clear-view recommendation.

## AI disclosure

This project was built with AI coding agents; see [AGENTIC_WORKFLOW.md](AGENTIC_WORKFLOW.md) section 7 for the tools, the phases and what a human decided. The cloud loop was built with Emergent (emergent.sh) AI agents on the Emergent Standard plan (the main agent plus its full-stack builder sub-agent); the underlying LLM is selected by Emergent and not shown in the job history. AI-generated content was checked by tests (6 Kotlin, 23 web), by the shared SHA-256 contract and on the PICO emulator.

## Licence & notices

Code: MIT, © 2026 Association Berry-Mappemonde (`LICENSE`, standard MIT text). Third-party data and fonts keep their own licences: see [NOTICE](NOTICE) and `DATA_SOURCES.md`.
