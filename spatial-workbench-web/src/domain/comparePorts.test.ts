import { describe, expect, it } from "vitest";
import { readFileSync } from "node:fs";
import { parseBundle } from "../data/bundleSchema";
import { comparePorts, type Offset } from "./comparePorts";

const raw = readFileSync(new URL("../../../shared/harbor_spatial_bundle.json", import.meta.url), "utf8");
const bundle = parseBundle(raw);
const evaluate = (days: Offset) => Object.fromEntries(
  comparePorts(bundle, days).ports.map(({ id, result }) => [id, result]),
);

describe("port comparison", () => {
  it("changes source age without changing spatial evidence or the chart", () => {
    const before = evaluate(0);
    const later = evaluate(90);
    expect(comparePorts(bundle, 90).reference).toBe("2027-03-06");
    expect(later.ajaccio).toMatchObject({ verdict: "NEEDS_REVIEW", age_days: 192, reasons: ["SOURCE_AGING"] });
    expect(later.marigot.verdict).toBe("BLOCKED");
    expect(later.marigot.reasons).toEqual(["ZONE_MISMATCH", "GAP_OVER_LIMIT", "SOURCE_AGING"]);
    for (const id of Object.keys(before)) {
      expect(later[id].gap_km).toBe(before[id].gap_km);
      expect(later[id].zone_match).toBe(before[id].zone_match);
    }
    expect(evaluate(365).ajaccio.reasons).toEqual(["SOURCE_EXPIRED"]);
    expect(evaluate(0)).toEqual(before);
    expect(bundle.reference_date).toBe("2026-12-06");
  });

  it("keeps a missing record unscored at every horizon", () => {
    const copy = parseBundle(raw);
    copy.escales[0].primary_record = null;
    for (const days of [0, 90, 365] as const) {
      expect(comparePorts(copy, days).ports[0].result).toMatchObject({
        reasons: ["NO_OFFICIAL_RECORD"], gap_km: null, age_days: null, zone_match: null,
      });
    }
  });

  it("rejects calendar dates that JavaScript would silently roll into March", () => {
    expect(() => parseBundle(raw.replace("2026-12-06", "2026-02-30"))).toThrow(/reference_date/);
  });
});
