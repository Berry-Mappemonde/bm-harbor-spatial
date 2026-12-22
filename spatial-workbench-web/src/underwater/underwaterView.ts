/** Underwater hologram beside the chart table (brief P1).
 * Pilot foot is the target simulation margin under the keel (2.1 m, the value Clément set for the simulation).
 * It is a target, not a measured clearance, so it is drawn in a neutral colour, never in the READY green.
 * Draft 1.65 m and LOA 13.9 m are EXAMPLE VALUES for a generic 46 ft cruising catamaran (the same figures as
 * godot/scripts/boat_spec.gd in Berry-Mappemonde/bm-sail-immersive). They are not the expedition boat, no
 * source is cited for them in this repository (see DATA_SOURCES.md), and the readout labels them as examples.
 * The offline chart bundle has no depth sounder and no rode channel, so those channels ship as "absent"
 * ("No depth data (offline bundle)"), not as a fault. "Sensor dropout" is kept for a sensor that exists and
 * stops giving a usable value. Neither state invents a depth or a swinging radius.
 */

export const PILOT_FOOT_M = 2.1;
export const EXAMPLE_DRAFT_M = 1.65;
export const EXAMPLE_LOA_M = 13.9;

/** Hologram thickness of the water column (draft + pilot foot), in table metres. Not 1:1 with the water. */
export const COLUMN_M = 0.22;
/** Diagram ring beside the table. Not a room-scale swinging radius. Metres, when known, stay in the label. */
export const RING_SYMBOL_M = 0.09;
/**
 * The diagram sits beside the chart, off the map: left of the table, past the bezel, so it never reads as a
 * place on the chart and never covers a chart label. Gap between the bezel and the ring, in metres.
 */
export const SIDE_GAP_M = 0.06;
/** North of the table centre (south is positive), clear of the near-edge harbour labels. */
export const SIDE_SOUTH_M = -0.18;

/** live: a usable value; dropout: a sensor exists but its value is missing or unusable; absent: no sensor. */
export type SensorState = "live" | "dropout" | "absent";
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
  /** The diagram is a symbol beside the chart, not a place or a scale on it. */
  diagramNote: string;
  pilotFoot: string;
  draft: string;
  loa: string;
  /** Says that draft and LOA are generic example values, not the expedition boat. */
  exampleNote: string;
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

/** Swinging circle: LOA plus the rode. No rode channel is absent; a bad rode value is dropout. No radius either way. */
export function anchorSwing(loaM: number, rodeM: number | null, sensorPresent = true): AnchorSwing {
  if (!sensorPresent) return { loaM, rodeM: null, radiusM: null, state: "absent" };
  if (!(loaM > 0) || !Number.isFinite(loaM) || !finiteLength(rodeM)) {
    return { loaM, rodeM: null, radiusM: null, state: "dropout" };
  }
  return { loaM, rodeM, radiusM: loaM + rodeM, state: "live" };
}

export function depthReading(soundingM: number | null, sensorPresent = true): DepthReading {
  if (!sensorPresent) return { soundingM: null, state: "absent" };
  if (!finiteLength(soundingM)) return { soundingM: null, state: "dropout" };
  return { soundingM, state: "live" };
}

export interface Sensors {
  depth: boolean;
  rode: boolean;
}

export function frameFor(soundingM: number | null, rodeM: number | null, sensors: Sensors = { depth: true, rode: true }): UnderwaterFrame {
  return {
    pilotFootM: PILOT_FOOT_M,
    draftM: EXAMPLE_DRAFT_M,
    loaM: EXAMPLE_LOA_M,
    depth: depthReading(soundingM, sensors.depth),
    swing: anchorSwing(EXAMPLE_LOA_M, rodeM, sensors.rode),
  };
}

/** Shipped chart: the offline bundle has no depth sounder and no rode channel. */
export function shippedFrame(): UnderwaterFrame {
  return frameFor(null, null, { depth: false, rode: false });
}

export function verticalScale(): number {
  return COLUMN_M / (EXAMPLE_DRAFT_M + PILOT_FOOT_M);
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

/**
 * Centre of the diagram ring, as an east offset and a south offset from the table centre (south is positive).
 * Always outside the chart: west of the left bezel by SIDE_GAP_M plus the ring radius.
 */
export function sideAnchor(widthM: number, depthM: number, bezelM: number): { x: number; south: number } {
  const x = -(widthM / 2 + Math.max(0, bezelM) + SIDE_GAP_M + RING_SYMBOL_M);
  const south = Math.min(depthM / 2 - RING_SYMBOL_M, Math.max(-depthM / 2 + RING_SYMBOL_M, SIDE_SOUTH_M));
  return { x, south };
}

/** True when a ring of RING_SYMBOL_M at the anchor stays clear of the chart and its bezel. */
export function offChart(anchor: { x: number; south: number }, widthM: number, bezelM: number): boolean {
  return Math.abs(anchor.x) - RING_SYMBOL_M >= widthM / 2 + Math.max(0, bezelM);
}

/**
 * At least one decimal, two when the figure needs it (1.65 stays 1.65, not 1.6).
 * Rounding is half-up to the nearest centimetre, the same rule as the Kotlin helper.
 * 1.125 m is exactly halfway and becomes 1.13 m, not 1.12 m.
 */
export function formatMetres(value: number, lang: Lang): string {
  const cents = Math.floor(value * 100 + 0.5);
  const whole = Math.trunc(cents / 100);
  const frac = Math.abs(cents % 100);
  const text = frac === 0 ? `${whole}.0` : frac % 10 === 0 ? `${whole}.${frac / 10}` : `${whole}.${String(frac).padStart(2, "0")}`;
  return `${lang === "fr" ? text.replace(".", ",") : text} m`;
}

export function underwaterCopy(frame: UnderwaterFrame, lang: Lang): UnderwaterCopy {
  const dropout = lang === "fr" ? "Perte de capteur" : "Sensor dropout";
  const noDepth = lang === "fr" ? "Sonde absente (données hors ligne)" : "No depth data (offline bundle)";
  const noRode = lang === "fr" ? "Longueur de mouillage absente (données hors ligne)" : "No rode data (offline bundle)";
  const depth = frame.depth.state === "live" && frame.depth.soundingM != null
    ? (lang === "fr" ? `Sonde ${formatMetres(frame.depth.soundingM, lang)}` : `Depth ${formatMetres(frame.depth.soundingM, lang)}`)
    : frame.depth.state === "absent" ? noDepth : dropout;
  const swing = frame.swing.state === "live" && frame.swing.radiusM != null
    ? (lang === "fr" ? `Cercle d'évitage ${formatMetres(frame.swing.radiusM, lang)}` : `Swing circle ${formatMetres(frame.swing.radiusM, lang)}`)
    : frame.swing.state === "absent" ? noRode : dropout;
  return {
    title: lang === "fr" ? "Vue sous-marine" : "Underwater",
    diagramNote: lang === "fr" ? "Schéma, pas à l'échelle" : "Diagram, not to scale",
    pilotFoot: lang === "fr"
      ? `Pied de pilote ${formatMetres(frame.pilotFootM, lang)} (marge cible de simulation)`
      : `Pilot foot ${formatMetres(frame.pilotFootM, lang)} (target simulation margin)`,
    draft: lang === "fr" ? `Tirant d'eau ${formatMetres(frame.draftM, lang)}` : `Draft ${formatMetres(frame.draftM, lang)}`,
    loa: lang === "fr" ? `Longueur ${formatMetres(frame.loaM, lang)}` : `LOA ${formatMetres(frame.loaM, lang)}`,
    exampleNote: lang === "fr"
      ? "Valeurs d'exemple : catamaran générique de 46 pieds, pas le bateau de l'expédition"
      : "Example values: generic 46 ft catamaran, not the expedition boat",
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
