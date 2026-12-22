import { describe, expect, it } from "vitest";
import {
  COLUMN_M,
  SIDE_GAP_M,
  SIDE_SOUTH_M,
  PILOT_FOOT_M,
  EXAMPLE_DRAFT_M,
  EXAMPLE_LOA_M,
  RING_SYMBOL_M,
  anchorSwing,
  diagram,
  formatMetres,
  frameFor,
  offChart,
  ringSamples,
  shippedFrame,
  sideAnchor,
  underwaterCopy,
  verticalScale,
} from "./underwaterView";

describe("underwater view", () => {
  it("shows a pilot foot of 2.1 m as the target simulation margin", () => {
    const frame = shippedFrame();
    expect(frame.pilotFootM).toBe(PILOT_FOOT_M);
    expect(frame.pilotFootM).toBe(2.1);
    expect(underwaterCopy(frame, "en").pilotFoot).toBe("Pilot foot 2.1 m (target simulation margin)");
    expect(underwaterCopy(frame, "fr").pilotFoot).toBe("Pied de pilote 2,1 m (marge cible de simulation)");
    expect(underwaterCopy(frame, "en").draft).toBe("Draft 1.65 m");
    expect(underwaterCopy(frame, "fr").draft).toBe("Tirant d'eau 1,65 m");
  });

  it("labels draft 1.65 m and LOA 13.9 m as generic example values, not the expedition boat", () => {
    const frame = shippedFrame();
    expect(frame.draftM).toBe(EXAMPLE_DRAFT_M);
    expect(frame.loaM).toBe(EXAMPLE_LOA_M);
    const en = underwaterCopy(frame, "en");
    const fr = underwaterCopy(frame, "fr");
    expect(en.loa).toBe("LOA 13.9 m");
    expect(fr.loa).toBe("Longueur 13,9 m");
    expect(en.exampleNote).toBe("Example values: generic 46 ft catamaran, not the expedition boat");
    expect(fr.exampleNote).toBe("Valeurs d'exemple : catamaran générique de 46 pieds, pas le bateau de l'expédition");
  });

  it("shows no depth data, not a sensor fault, on the offline bundle (no sounder, no rode)", () => {
    const frame = shippedFrame();
    expect(frame.depth.state).toBe("absent");
    expect(frame.swing.state).toBe("absent");
    expect(frame.depth.soundingM).toBeNull();
    expect(frame.swing.radiusM).toBeNull();
    expect(frame.swing.rodeM).toBeNull();
    const en = underwaterCopy(frame, "en");
    const fr = underwaterCopy(frame, "fr");
    expect(en.swingName).toBe("AnchorSwing");
    expect(fr.swingName).toBe("AnchorSwing");
    expect(en.depth).toBe("No depth data (offline bundle)");
    expect(fr.depth).toBe("Sonde absente (données hors ligne)");
    expect(en.swing).toBe("No rode data (offline bundle)");
    expect(fr.swing).toBe("Longueur de mouillage absente (données hors ligne)");
    for (const line of [en.depth, en.swing, fr.depth, fr.swing]) {
      expect(line).not.toMatch(/\d/);
      expect(line).not.toMatch(/dropout|Perte de capteur/);
    }
    expect(diagram(frame).ringDropout).toBe(false);
    expect(diagram(frame).ringRadiusM).toBe(RING_SYMBOL_M);
  });

  it("computes the swinging radius as LOA plus rode when the sensor is live", () => {
    const swing = anchorSwing(EXAMPLE_LOA_M, 20);
    expect(swing.state).toBe("live");
    expect(swing.radiusM).toBeCloseTo(EXAMPLE_LOA_M + 20, 9);
    const copy = underwaterCopy(frameFor(8, 20), "en");
    expect(copy.swing).toBe("Swing circle 33.9 m");
    expect(copy.depth).toBe("Depth 8.0 m");
  });

  it("keeps sensor dropout for a sensor that exists and returns a bad rode or sounding, with no invented number", () => {
    for (const rode of [null, -1, Number.NaN, Number.POSITIVE_INFINITY]) {
      const swing = anchorSwing(EXAMPLE_LOA_M, rode);
      expect(swing.state).toBe("dropout");
      expect(swing.radiusM).toBeNull();
    }
    const frame = frameFor(Number.NaN, -4);
    const copy = underwaterCopy(frame, "en");
    expect(frame.depth.state).toBe("dropout");
    expect(frame.depth.soundingM).toBeNull();
    expect(copy.depth).toBe("Sensor dropout");
    expect(copy.depth).not.toMatch(/\d/);
    expect(copy.swing).not.toMatch(/\d/);
    expect(copy.pilotFoot).toContain("2.1");
  });

  it("scales the 2.1 m pilot foot under the published draft inside the hologram column", () => {
    const frame = shippedFrame();
    const drawn = diagram(frame);
    const scale = verticalScale();
    expect(drawn.keelDepthM).toBeCloseTo(EXAMPLE_DRAFT_M * scale, 12);
    expect(drawn.pilotFootEndDepthM - drawn.keelDepthM).toBeCloseTo(PILOT_FOOT_M * scale, 12);
    expect(drawn.pilotFootEndDepthM).toBeCloseTo(COLUMN_M, 12);
    expect(frame.draftM).toBe(EXAMPLE_DRAFT_M);
  });

  it("puts the diagram beside the table, off the chart and its bezel", () => {
    const width = 1.6;
    const depth = 1.0;
    const bezel = 0.04;
    const inset = sideAnchor(width, depth, bezel);
    expect(inset.x).toBeCloseTo(-(width / 2 + bezel + SIDE_GAP_M + RING_SYMBOL_M), 12);
    expect(inset.south).toBeCloseTo(SIDE_SOUTH_M, 12);
    expect(offChart(inset, width, bezel)).toBe(true);
    expect(Math.abs(inset.x) - RING_SYMBOL_M).toBeGreaterThan(width / 2 + bezel);
    expect(Math.abs(inset.south) + RING_SYMBOL_M).toBeLessThan(depth / 2);
    expect(underwaterCopy(shippedFrame(), "en").diagramNote).toBe("Diagram, not to scale");
    expect(underwaterCopy(shippedFrame(), "fr").diagramNote).toBe("Schéma, pas à l'échelle");
    // The old on-chart inset (-0.42, 0.12) is not off the chart.
    expect(offChart({ x: -0.42, south: 0.12 }, width, bezel)).toBe(false);
    const ring = ringSamples(RING_SYMBOL_M, 48);
    expect(ring).toHaveLength(49);
    expect(ring[0][0]).toBeCloseTo(RING_SYMBOL_M, 9);
    expect(ring[48][0]).toBeCloseTo(ring[0][0], 9);
    expect(ring[48][1]).toBeCloseTo(ring[0][1], 9);
    for (const [x, z] of ring) expect(Math.hypot(x, z)).toBeCloseTo(RING_SYMBOL_M, 9);
  });

  it("rounds 1.125 m half-up to 1.13 m in English and French", () => {
    expect(formatMetres(1.125, "en")).toBe("1.13 m");
    expect(formatMetres(1.125, "fr")).toBe("1,13 m");
  });
});
