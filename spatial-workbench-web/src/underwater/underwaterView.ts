/** Underwater hologram on the chart table (brief P1).
 * Pilot foot is the required under-keel clearance shown on the table.
 * Draft and LOA are the published figures of the generic 46 ft cruising catamaran
 * (boat_spec: draft 1.65 m, LOA 13.9 m). They are scale only.
 * The offline chart bundle has no sounding and no rode, so those channels ship as sensor dropout.
 * A dropout never invents a depth or a swinging radius.
 */

export const PILOT_FOOT_M = 2.1;
export const PUBLISHED_DRAFT_M = 1.65;
export const PUBLISHED_LOA_M = 13.9;

/** Hologram thickness of the water column (draft + pilot foot), in table metres. Not 1:1 with the water. */
export const COLUMN_M = 0.22;
/** Diagram ring on the table. Not a room-scale swinging radius. Metres, when known, stay in the label. */
export const RING_SYMBOL_M = 0.09;
/** North-west of the chart centre, inside the table and clear of the near lip. South is positive. */
export const INSET_X_M = -0.42;
export const INSET_SOUTH_M = 0.12;

export type SensorState = "live" | "dropout";
export type Lang = "en" | "fr";

export interface AnchorSwing {
  loaM: number;
  rodeM: number | null;
  /** LOA + rode when the rode is a finite length >= 0. Null on sensor dropout. */
  radiusM: number | null;
  state: SensorState;
}

export interface DepthReading {
  soundingM: number | null;
  state: SensorState;
}

export interface UnderwaterFrame {
  pilotFootM: number;
  draftM: number;
  loaM: number;
  depth: DepthReading;
  swing: AnchorSwing;
}

export interface UnderwaterCopy {
  title: string;
  pilotFoot: string;
  draft: string;
  depth: string;
  swingName: string;
  swing: string;
}

export interface Diagram {
  keelDepthM: number;
  pilotFootEndDepthM: number;
  ringRadiusM: number;
  ringDropout: boolean;
}

function finiteLength(value: number | null): value is number {
  return value != null && Number.isFinite(value) && value >= 0;
}

/** Swinging circle: published LOA plus the rode. Missing rode is sensor dropout, and no radius is produced. */
export function anchorSwing(loaM: number, rodeM: number | null): AnchorSwing {
  if (!(loaM > 0) || !Number.isFinite(loaM) || !finiteLength(rodeM)) {
    return { loaM, rodeM: null, radiusM: null, state: "dropout" };
  }
  return { loaM, rodeM, radiusM: loaM + rodeM, state: "live" };
}

export function depthReading(soundingM: number | null): DepthReading {
  if (!finiteLength(soundingM)) return { soundingM: null, state: "dropout" };
  return { soundingM, state: "live" };
}

export function frameFor(soundingM: number | null, rodeM: number | null): UnderwaterFrame {
  return {
    pilotFootM: PILOT_FOOT_M,
    draftM: PUBLISHED_DRAFT_M,
    loaM: PUBLISHED_LOA_M,
    depth: depthReading(soundingM),
    swing: anchorSwing(PUBLISHED_LOA_M, rodeM),
  };
}

/** Shipped chart: no depth sensor and no rode in the bundle. */
export function shippedFrame(): UnderwaterFrame {
  return frameFor(null, null);
}

export function verticalScale(): number {
  return COLUMN_M / (PUBLISHED_DRAFT_M + PILOT_FOOT_M);
}

export function diagram(frame: UnderwaterFrame): Diagram {
  const scale = verticalScale();
  const keelDepthM = frame.draftM * scale;
  return {
    keelDepthM,
    pilotFootEndDepthM: keelDepthM + frame.pilotFootM * scale,
    ringRadiusM: RING_SYMBOL_M,
    ringDropout: frame.swing.state === "dropout",
  };
}

/** East offset and south offset from the table centre. South is positive. */
export function insetFromCenter(widthM: number, depthM: number): { x: number; south: number } {
  const x = Math.min(widthM / 2 - RING_SYMBOL_M, Math.max(-widthM / 2 + RING_SYMBOL_M, INSET_X_M));
  const south = Math.min(depthM / 2 - RING_SYMBOL_M, Math.max(-depthM / 2 + RING_SYMBOL_M, INSET_SOUTH_M));
  return { x, south };
}

/** At least one decimal, two when the published figure needs it (1.65 stays 1.65, not 1.6). */
export function formatMetres(value: number, lang: Lang): string {
  const cents = Math.round(value * 100);
  const whole = Math.trunc(cents / 100);
  const frac = Math.abs(cents % 100);
  const text = frac === 0 ? `${whole}.0` : frac % 10 === 0 ? `${whole}.${frac / 10}` : `${whole}.${String(frac).padStart(2, "0")}`;
  return `${lang === "fr" ? text.replace(".", ",") : text} m`;
}

export function underwaterCopy(frame: UnderwaterFrame, lang: Lang): UnderwaterCopy {
  const dropout = lang === "fr" ? "Perte de capteur" : "Sensor dropout";
  const depth = frame.depth.state === "live" && frame.depth.soundingM != null
    ? (lang === "fr" ? `Sonde ${formatMetres(frame.depth.soundingM, lang)}` : `Depth ${formatMetres(frame.depth.soundingM, lang)}`)
    : dropout;
  const swing = frame.swing.state === "live" && frame.swing.radiusM != null
    ? (lang === "fr" ? `Cercle d'évitage ${formatMetres(frame.swing.radiusM, lang)}` : `Swing circle ${formatMetres(frame.swing.radiusM, lang)}`)
    : dropout;
  return {
    title: lang === "fr" ? "Vue sous-marine" : "Underwater",
    pilotFoot: lang === "fr" ? `Pied de pilote ${formatMetres(frame.pilotFootM, lang)}` : `Pilot foot ${formatMetres(frame.pilotFootM, lang)}`,
    draft: lang === "fr" ? `Tirant d'eau ${formatMetres(frame.draftM, lang)}` : `Draft ${formatMetres(frame.draftM, lang)}`,
    depth,
    swingName: "AnchorSwing",
    swing,
  };
}

export function ringSamples(radiusM: number, segments = 48): Array<[number, number]> {
  const pts: Array<[number, number]> = [];
  for (let i = 0; i <= segments; i++) {
    const t = (i / segments) * Math.PI * 2;
    pts.push([radiusM * Math.cos(t), radiusM * Math.sin(t)]);
  }
  return pts;
}
