import { describe, expect, it } from "vitest";
import { inputFromEscale } from "../data/bundleSchema";
import { loadEmbeddedBundle } from "../data/loadBundle";
import { hypotheticalVerdictText, reviewReport } from "../ui/reviewCopy";
import { reviewPlan, updateMarks } from "./reviewPlan";

const loaded = loadEmbeddedBundle();
if (!loaded.ok) throw new Error(loaded.error);
const { bundle } = loaded.data;
const port = (id: string) => bundle.escales.find((e) => e.id === id)!;
const ajaccio = inputFromEscale(bundle, port("ajaccio"));
const marigot = inputFromEscale(bundle, port("marigot"));
const reference = bundle.reference_date;

describe("source timeline", () => {
  it("compares the day before each boundary with the first affected day", () => {
    const { events } = reviewPlan(ajaccio, reference);
    expect(events).toMatchObject([
      {
        kind: "review", date: "2027-02-22",
        before: { age_days: 179, verdict: "READY" },
        after: { age_days: 180, verdict: "NEEDS_REVIEW" },
      },
      {
        kind: "expiry", date: "2027-08-27",
        before: { age_days: 365, verdict: "NEEDS_REVIEW" },
        after: { age_days: 366, verdict: "BLOCKED" },
      },
    ]);
    for (const event of events) {
      expect(reviewPlan(ajaccio, event.date).selected).toEqual(event.after);
    }
  });

  it("uses the UTC day and the configured limits across leap day", () => {
    const input = {
      ...ajaccio,
      reference_date: "2028-02-28",
      primary_record: { ...ajaccio.primary_record!, extracted_at: "2028-02-29T00:30:00+02:00" },
      thresholds: { ...ajaccio.thresholds, review_age_days: 1, block_age_days: 2 },
    };
    const plan = reviewPlan(input, input.reference_date);
    expect(plan.events.map((event) => event.date)).toEqual(["2028-02-29", "2028-03-02"]);
    expect(plan.selected.age_days).toBe(0);
  });

  it("retains both events when a spatial problem already blocks a port", () => {
    const plan = reviewPlan(marigot, "2027-03-06");
    expect(plan.added).toEqual(["SOURCE_AGING"]);
    expect(plan.events.map((e) => [e.before.verdict, e.after.verdict])).toEqual([
      ["BLOCKED", "BLOCKED"], ["BLOCKED", "BLOCKED"],
    ]);
  });
});

describe("source refresh preview", () => {
  it("isolates the hypothetical extraction date from both inputs and the stored chart", () => {
    const copy = structuredClone(ajaccio);
    const plan = reviewPlan(ajaccio, "2027-12-06");
    expect(plan.selected).toMatchObject({ verdict: "BLOCKED", age_days: 467 });
    expect(plan.refreshed).toMatchObject({ verdict: "READY", age_days: 0, gap_km_display: "0.8" });
    expect(plan.cleared).toEqual(["SOURCE_EXPIRED"]);
    expect(ajaccio).toEqual(copy);
    expect(plan.original).toEqual(loaded.data.evaluations.ajaccio);
    expect(hypotheticalVerdictText(plan.refreshed!)).toContain("(hypothetical)");
  });

  it("cannot repair zone, gap or validation problems", () => {
    const input = { ...marigot, primary_record: { ...marigot.primary_record!, validated: false } };
    const plan = reviewPlan(input, "2027-12-06");
    expect(plan.refreshed).toMatchObject({
      verdict: "BLOCKED", age_days: 0, gap_km_display: "12.9", zone_match: false,
      reasons: ["ZONE_MISMATCH", "GAP_OVER_LIMIT", "NOT_VALIDATED"],
    });
    expect(plan.checks).toEqual(["zone", "position", "validation", "source"]);
    expect(plan.cleared).toEqual(["SOURCE_EXPIRED"]);
  });

  it("offers only a record lookup when no official evidence exists", () => {
    const plan = reviewPlan({ ...ajaccio, primary_record: null }, reference);
    expect(plan).toMatchObject({ events: [], refreshed: null, checks: ["record"], cleared: [] });
  });

  it.each(["unknown", "2027-01-01T00:00:00Z"])("does not repair an invalid source date %s by advancing time", (stamp) => {
    const input = { ...ajaccio, primary_record: { ...ajaccio.primary_record!, extracted_at: stamp } };
    const plan = reviewPlan(input, "2027-12-06");
    expect(plan).toMatchObject({ events: [], refreshed: null, checks: ["date", "source"] });
  });
});

describe("review notes", () => {
  it("keeps marks separate by date and port, and clears only the selected checklist", () => {
    const first = updateMarks({}, "ajaccio/2026-12-06", "source");
    const second = updateMarks(first, "marigot/2026-12-06", "zone");
    const later = updateMarks(second, "marigot/2027-03-06", "position");
    expect(updateMarks(later, "marigot/2027-03-06", null)).toEqual(second);
    expect(updateMarks(second, "marigot/2026-12-06", "zone")).toEqual(first);
    expect(first).toEqual({ "ajaccio/2026-12-06": ["source"] });
  });

  it("includes the original record, distinct hypothetical results and offline evidence in the export", () => {
    const plan = reviewPlan(marigot, "2027-12-06");
    const report = reviewReport(bundle, port("marigot"), plan, ["zone"]);
    expect(report).toContain(bundle.safety_banner);
    expect(report).toContain("Official record: Road Bay");
    expect(report).toContain("Original chart — BLOCKED · 102 days");
    expect(report).toContain("Simulated date: 2027-12-06");
    expect(report).toContain("Simulated · age 0 — If a new official check confirms this record: BLOCKED (hypothetical)");
    expect(report).toContain("[x] Compare zone IDs");
    expect(report).toContain("[ ] Verify stop and record positions · 12.9 km");
    expect(report).toContain("https://www.gov.uk/");
    expect(report).toContain("No source was fetched or updated");
  });
});
