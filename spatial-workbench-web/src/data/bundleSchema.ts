import type { EvaluatorInput, Thresholds } from "../domain/harborEvaluator";

export const BUNDLE_SCHEMA = "bm-harbor-spatial/bundle@1";

export interface Zone {
  mrgid: number;
  name: string;
  geoname: string;
  iso2: string;
  sovereign: string;
  match_method?: string;
  boundary_distance_deg?: number;
}

export interface OfficialRecord {
  id: string;
  name: string;
  city: string | null;
  zone_name: string | null;
  lon: number;
  lat: number;
  validated: boolean;
  mrgid: number;
  source_urls: string[];
  extracted_at: string;
  zone: Zone | null;
  hidden_reason?: string;
}

export interface SigmaRange {
  min: number;
  max: number;
  typical: number;
}

export interface NavimapProfile {
  label: string;
  sigma_xy_m: SigmaRange;
  s57: { catzoc: string; quapos: number; m_qual: boolean };
  s101: { dataAssessment: number; horizontalPositionUncertainty_m: number; qobd_class: number };
}

export interface Escale {
  id: string;
  name: string;
  route_stop: { name: string; lon: number; lat: number; source: string };
  stop_zone: Zone | null;
  primary_record: OfficialRecord | null;
  hidden_records: OfficialRecord[];
  uncertainty_profile: { id: string; assigned_by: string; halo_rule: string; sigma_xy_m: SigmaRange };
  harbour_view: { bbox: [number, number, number, number]; aspect: number };
}

export interface CorridorLeg {
  from: string;
  to: string;
  coordinates: [number, number][];
}

export interface ZoneOutline extends Zone {
  pol_type: string;
  polygons: [number, number][][][];
}

export interface Bundle {
  schema: string;
  bundle_version: string;
  reference_date: string;
  thresholds: Thresholds;
  rules: { text: string[]; provenance: string; reason_labels: Record<string, string> };
  sources: { id: string; title: string; licence: string; attribution: string; repo: string }[];
  corridor: {
    legs: CorridorLeg[];
    waypoints: { name: string; lon: number; lat: number }[];
    overview_view: { bbox: [number, number, number, number]; aspect: number };
  };
  zones: ZoneOutline[];
  zone_borders: { id: string; escale_id: string; label: string; between: number[]; lines: { mrgid: number; coordinates: [number, number][] }[] }[];
  navimap_profiles: { disclaimer: string; non_navigation: string[]; profiles: Record<string, NavimapProfile> };
  safety_banner: string;
  escales: Escale[];
}

export class BundleError extends Error {}

function need(cond: unknown, msg: string): asserts cond {
  if (!cond) throw new BundleError(msg);
}

const isNum = (v: unknown) => typeof v === "number" && Number.isFinite(v);

/** Parses and validates the exact bundle text; throws BundleError on any problem. */
export function parseBundle(raw: string | undefined | null): Bundle {
  need(typeof raw === "string" && raw.length > 0, "Bundle file is missing.");
  let data: Bundle;
  try {
    data = JSON.parse(raw);
  } catch {
    throw new BundleError("Bundle is not valid JSON.");
  }
  need(data && typeof data === "object", "Bundle is not an object.");
  need(data.schema === BUNDLE_SCHEMA, `Unsupported bundle schema "${String(data.schema)}" (expected "${BUNDLE_SCHEMA}").`);
  need(/^\d{4}-\d{2}-\d{2}$/.test(String(data.reference_date)), "Bundle reference_date is missing or malformed.");
  const reference = new Date(data.reference_date + "T00:00:00Z");
  need(Number.isFinite(reference.getTime()) && reference.toISOString().slice(0, 10) === data.reference_date, "Bundle reference_date is not a calendar date.");
  const th = data.thresholds;
  need(th && isNum(th.review_gap_km) && isNum(th.block_gap_km) && isNum(th.review_age_days) && isNum(th.block_age_days), "Bundle thresholds are incomplete.");
  need(Array.isArray(data.escales), "Bundle has no escales.");
  const ids = data.escales.map((e) => e?.id).sort();
  need(ids.length === 2 && ids[0] === "ajaccio" && ids[1] === "marigot", "Bundle must contain exactly the escales ajaccio and marigot.");
  for (const e of data.escales) {
    need(e.route_stop && isNum(e.route_stop.lon) && isNum(e.route_stop.lat), `Escale ${e.id}: route stop coordinates missing.`);
    need(e.harbour_view && Array.isArray(e.harbour_view.bbox) && e.harbour_view.bbox.length === 4, `Escale ${e.id}: harbour view missing.`);
    need(Array.isArray(e.hidden_records), `Escale ${e.id}: hidden_records missing.`);
    if (e.primary_record) {
      need(isNum(e.primary_record.lon) && isNum(e.primary_record.lat) && isNum(e.primary_record.mrgid), `Escale ${e.id}: record coordinates missing.`);
    }
  }
  need(data.corridor && Array.isArray(data.corridor.legs) && data.corridor.legs.length > 0, "Bundle corridor is missing.");
  need(Array.isArray(data.zones), "Bundle zones are missing.");
  return data;
}

export function inputFromEscale(bundle: Bundle, e: Escale): EvaluatorInput {
  const r = e.primary_record;
  return {
    reference_date: bundle.reference_date,
    thresholds: bundle.thresholds,
    route_stop: { lon: e.route_stop.lon, lat: e.route_stop.lat },
    stop_zone_mrgid: e.stop_zone ? e.stop_zone.mrgid : null,
    primary_record: r ? { lon: r.lon, lat: r.lat, validated: r.validated, mrgid: r.mrgid, extracted_at: r.extracted_at } : null,
  };
}
