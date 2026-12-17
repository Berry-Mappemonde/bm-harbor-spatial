# Data sources

All data is bundled offline in `shared/harbor_spatial_bundle.json` (schema `bm-harbor-spatial/bundle@1`), generated deterministically by
`python3 scripts/build_bundle.py` from public Berry-Mappemonde repositories (sorted keys, 7-decimal coordinates, input SHA-256 recorded
in `generated_from.input_sha256`). The same file is copied byte-for-byte into the APK by `scripts/sync_shared.py`.

**Reference date is fixed at 2026-12-06.** Source ages are computed against it, never against the device clock, so the demo is reproducible.

**Not for navigation.** Harbour-call preparation and science outreach tool — not for navigation. Does not replace official ENC charts.

| Source | Repository / file | Licence | Transformation |
|---|---|---|---|
| NAVIGUIDE expedition route 2027 | `Berry-Mappemonde/naviguide-partner-api` · `data/route_2027.geojson` | Apache-2.0 | Waypoints kept in order, coordinates rounded to 7 decimals; Ajaccio and Marigot stops extracted as route stops. |
| Maritime Boundaries v12 (EEZ) | `Berry-Mappemonde/naviguide-partner-api` · `data/eez_v12.geojson` — Flanders Marine Institute (2023), Marine Regions, https://www.marineregions.org/ | **CC-BY 4.0** | Only zones 5677 (France), 8495, 8412 kept. Zone 5677 clipped to Corsica bbox [7.5, 40.8, 10.2, 43.3] (Sutherland-Hodgman), simplified (Douglas-Peucker 0.002°). FR / UK outer rings clipped around Marigot for the border highlight. Stop EEZ uses the nearest boundary (`match_method: "nearest-boundary"`) because the stops fall on land in the simplified outline. |
| Blue Intelligence port-of-entry records | `Berry-Mappemonde/blue-intelligence-936da9fb` · `public/data/places-v1/world/port.json` (snapshot 2026-12-04) | MIT | Records near each stop kept with `validated`, `mrgid`, `extracted_at`; primary = nearest validated record; non-validated records counted as hidden. |
| NaviMap-Ground source quality | `Berry-Mappemonde/NaviMap-Ground` · `src/navimap_ground/data/source_quality.json` | MIT OR Apache-2.0 | Profiles translated to English; demo assignment sizes the uncertainty halo only, never the verdict. |
| NAVIGUIDE simulator chart look | `Berry-Mappemonde/NAVIGUIDE` · `naviguide-simulator/src/index.css` | MIT | Palette values copied into `shared/design_tokens.json`. |
| Manrope font | Manrope (Mikhail Sharanda) | SIL OFL 1.1 | TTF files bundled in the workbench and in `pico-android/app/src/main/res/font`; licence in `pico-android/LICENSE-Manrope-OFL.txt`. |

## Rules provenance

The verdict rules were rebuilt **only from the public Blue Intelligence logic** (`blue-intelligence-936da9fb`: port record fields
`validated` / `mrgid` / `extracted_at`, and the official-source and hidden-count rules of `ClearanceSection.jsx`) and confirmed by the BM
maintainer. **The private Blue-Intelligence-V3 repository was not accessed.**

## Attribution required in any redistribution

"Flanders Marine Institute (2023). Maritime Boundaries Geodatabase: Maritime Boundaries and Exclusive Economic Zones (200NM), version 12.
Marine Regions, https://www.marineregions.org/. CC-BY 4.0." — shown in the app's **Official sources & EEZ** panel.

## Example values (underwater view)

The underwater view (`spatial-workbench-web/src/underwater/`, `pico-android/.../underwater/`) uses three fixed figures. None comes from the bundle or from a measurement, and no source is claimed for them here.

| Figure | Value | Status | Shown as |
|---|---|---|---|
| Pilot foot | 2.1 m | Target simulation margin under the keel, set by Clément Filisetti for the simulation | « Pilot foot 2.1 m (target simulation margin) » / « Pied de pilote 2,1 m (marge cible de simulation) », neutral colour |
| Draft | 1.65 m | Generic example value for a 46 ft cruising catamaran, not the expedition boat. Same figure as `godot/scripts/boat_spec.gd` in Berry-Mappemonde/bm-sail-immersive | « Example values: generic 46 ft catamaran, not the expedition boat » / « Valeurs d'exemple : catamaran générique de 46 pieds, pas le bateau de l'expédition » |
| LOA | 13.9 m | Same as the draft row | Same label |

The offline bundle has no depth sounder and no rode channel, so the view shows « No depth data (offline bundle) » / « Sonde absente (données hors ligne) » and « No rode data (offline bundle) » / « Longueur de mouillage absente (données hors ligne) » in a neutral colour, and computes no swinging radius. « Sensor dropout » / « Perte de capteur » (amber) is kept for a sensor that exists and stops giving a usable value. Depth and rode are never invented.
