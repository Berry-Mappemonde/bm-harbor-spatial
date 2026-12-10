# BM Harbor Spatial · web workbench

Interactive 3D twin of the PICO spatial app (React 19 + Three.js via React Three Fiber + drei, Tailwind 4, Vite).
It runs 100 % client-side and offline: no backend, no API, no map tiles, no CDN fonts or remote scripts.
The Manrope font (SIL OFL 1.1) is committed in `src/assets/fonts/`.

All data comes from the shared contract in `../shared/`:

| file | role |
|---|---|
| `harbor_spatial_bundle.json` | route corridor, 2 escales, official records, zones, NaviMap profiles, thresholds, reference date (schema `bm-harbor-spatial/bundle@1`) |
| `design_tokens.json` | chart / panel / status palettes, type scale, spatial dimensions (m, dp). Drives the CSS variables and every 3D dimension |
| `evaluator_test_vectors.json` | golden vectors shared with the Phase 2 Kotlin evaluator |

## Run standalone

```bash
cd spatial-workbench-web
yarn install
yarn dev        # or: yarn start  (Vite dev server, http://localhost:5173)
yarn build      # type-check + production build in dist/
yarn preview    # serve dist/
```

## Review a bundle update offline

Before replacing the bundled data, compare the shipped file with a candidate from the
workbench directory. Use Node 22.6+ with TypeScript stripping. Both files stay local.

```bash
yarn review:bundle ../shared/harbor_spatial_bundle.json candidate.json
node --experimental-strip-types src/tools/reviewBundle.ts ../shared/harbor_spatial_bundle.json candidate.json --json --fail-on-new-flags
```

The report matches ports by ID and replays the existing evaluator in a fixed order.
It advances the old record to the candidate date, applies the candidate thresholds,
then substitutes the candidate evidence. Each step lists added and cleared reasons.
For example, moving the shipped date to 6 March 2027 adds `SOURCE_AGING` to Marigot
even though its verdict stays `BLOCKED`. Changes to source URLs appear separately.

Use `--json` for structured output. The optional `--fail-on-new-flags` returns exit
code 2 if the final candidate has any reason absent from the corresponding original
port. Temporary flags cleared during replay do not count. Invalid input returns 1.
Otherwise the command returns 0. This reviews record quality only, never navigability.

## Evaluator test

```bash
cd spatial-workbench-web
yarn test       # vitest run: every vector of ../shared/evaluator_test_vectors.json + the real bundle escales
```

Expected: all tests pass. Ajaccio READY (gap 0.8 km, 102 days); Marigot BLOCKED [ZONE_MISMATCH, GAP_OVER_LIMIT] (gap 12.9 km).

The evaluator is the pure function `evaluateHarbor()` in `src/domain/harborEvaluator.ts`:

- gap = haversine, Earth radius 6371.0 km, compared unrounded, displayed rounded half-up to 0.1 km;
- if a vector carries `input.gap_km`, that value is the gap (used by the exact 1.0 km / 5.0 km boundary vectors so they are exact on every
  platform; the Kotlin port must do the same);
- age = whole UTC calendar days from the UTC date of `extracted_at` to `reference_date` (never the device clock);
- reasons are listed in the fixed order `ZONE_MISMATCH, GAP_OVER_LIMIT, SOURCE_EXPIRED, NOT_VALIDATED, GAP_REVIEW, SOURCE_AGING, NO_OFFICIAL_RECORD, SOURCE_DATE_INVALID`.

## How the Emergent preview shows the workbench (bridge)

The Emergent preview serves `/app/frontend` on port 3000 through supervisor (`yarn start`). Instead of copying or aliasing app code into the
CRA template, `/app/frontend` is a thin host:

- `frontend/package.json` `start` runs `node workbench-bridge.cjs start`;
- `frontend/workbench-bridge.cjs` (about 30 lines) installs this folder's dependencies if needed and starts **this** Vite dev server on the
  supervisor `HOST`/`PORT`, with `WORKBENCH_ALLOWED_HOSTS=all` (preview host name) and the HMR client port from `WDS_SOCKET_PORT`;
- `yarn build` in `frontend/` builds this app into `frontend/build`.

So there is exactly one copy of the app code (`spatial-workbench-web/src`) and one bundler config (`vite.config.ts`). The CRA template files
in `frontend/src` are left untouched and unused (`yarn start:cra-template` still runs them). Supervisor config is not modified.

Environment variables read by `vite.config.ts` (all optional, only set by the bridge): `WORKBENCH_HOST`, `WORKBENCH_PORT`,
`WORKBENCH_ALLOWED_HOSTS`, `WORKBENCH_HMR_CLIENT_PORT`.

## Jury tour

1. **Ajaccio · READY**: harbour-scale zoom, route stop, official record, 0.8 km gap vector, uncertainty halo, both panels.
2. **Marigot · BLOCKED**: 12.9 km gap vector crossing the highlighted FR (Saint-Martin) / UK (Anguilla) border.
3. **Overview**: back to corridor scale.
4. **Offline Mode**: blocks `fetch`, `XMLHttpRequest`, `WebSocket`, `EventSource`, `sendBeacon`, reloads the embedded bundle, re-runs the
   evaluator, shows "Offline OK", the request count and the SHA-256 of the exact bundle bytes (SubtleCrypto).
5. **Tokens**: every group of `design_tokens.json` and the Kotlin target file.

Before the first Next press the scene shows the overview with "Step 1 of 5"; the first Next (or a beacon click) enters step 1.
"Back to overview" moves the tour to step 3. Beacon clicks always work and move the tour to that escale's step.

## Test hooks (query string)

| query | effect |
|---|---|
| `?bundle=missing` / `?bundle=invalid-json` / `?bundle=wrong-schema` | simulates a broken embedded bundle: the page shows "Bundle could not be loaded" |
| `?offline=simulate-diff` | the offline test compares against a tampered baseline, to show "Offline check failed" + the escale |

DOM attributes for automated checks: `data-testid="scene-canvas"` carries `data-view-state` (`overview`, `harbour:<id>`, `animating`) and
`data-last-zoom-ms`; `data-testid="gap-label"` carries `data-screen-length-px` (projected length of the gap vector).

## Layout

```
src/
  domain/harborEvaluator.ts   pure evaluator + reason codes (+ .test.ts, vitest)
  domain/format.ts            hostOf / titleOf / en-GB UTC dates (ClearanceSection rules)
  data/bundleSchema.ts        bundle types + validation (schema, ids, thresholds)
  data/loadBundle.ts          embedded bundle (import.meta.glob ?raw), tokens
  geo/projection.ts           Web Mercator, view fit, zoom tween
  offline/offlineCheck.ts     network guard, SHA-256, offline re-run
  scene/                      Canvas, room, chart table, map layers, beacons, ray pointer, 3D-anchored panels
  ui/                         safety banner, step bar, panels, offline panel, tokens inspector, error state
```

Licence: MIT (code). Data licences are listed in the bundle `sources` (Apache-2.0 route, CC-BY 4.0 Marine Regions EEZ, MIT BI records,
MIT / Apache-2.0 NaviMap-Ground).
