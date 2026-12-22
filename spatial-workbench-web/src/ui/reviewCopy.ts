import type { Bundle, Escale } from "../data/bundleSchema";
import { hostOf } from "../domain/format";
import { REASON_LABELS, type Evaluation, type ReasonCode } from "../domain/harborEvaluator";
import type { ReviewCheck, ReviewPlan } from "../domain/reviewPlan";
import { comparison } from "./workbenchCopy";

export const review = {
  open: "Review plan",
  title: (name: string) => `Review · ${name}`,
  pages: { timeline: "Timeline", refresh: "Refresh test", checks: "Checklist" },
  back: "Comparison",
  reset: "Reset date",
  clear: "Clear marks",
  download: "Save report",
  sourceAge: "Source age",
  review: "Review begins",
  expiry: "Source expires",
  unchanged: "Unchanged record",
  simulated: "Simulated · age 0",
  preview: "What if the same record were checked on this date? Only its age changes.",
  added: "New since reference",
  cleared: "Cleared by age reset",
  remaining: "Still flagged",
  none: "None",
  step: (before: number, after: number) => `Day ${before} → ${after}`,
  select: "Select a date, then open Refresh test. The chart stays unchanged.",
  unavailable: "Check the original record and timestamp before modelling source age.",
  progress: (count: number, total: number) => `${count}/${total} reviewed this session. Marks never change the verdict.`,
  record: (name: string) => `Official record · ${name}`,
  noSource: "No source listed",
};

export function sourceUrls(port: Escale) {
  return (port.primary_record?.source_urls ?? []).filter((url) => /^https?:\/\//i.test(url));
}

export function checkText(check: ReviewCheck, port: Escale, result: Evaluation): string {
  const record = port.primary_record;
  switch (check) {
    case "record": return "Find the missing official record";
    case "date": return "Verify the extraction date";
    case "zone": return `Compare zone IDs · ${port.stop_zone?.mrgid ?? "?"} / ${record?.mrgid ?? "?"}`;
    case "position": return `Verify stop and record positions · ${comparison.distance(result.gap_km_display)}`;
    case "validation": return "Confirm record validation";
    case "source": {
      const urls = sourceUrls(port);
      return urls.length ? `Check the source · ${hostOf(urls[0])}` : review.noSource;
    }
  }
}

export function reasonText(reasons: ReasonCode[]) {
  return reasons.map((reason) => REASON_LABELS[reason]).join(" · ") || review.none;
}

export function verdictText(result: Evaluation) {
  return result.verdict.replace("_", " ");
}

/** Hypothetical refresh preview — never use verdict status colours (no source was checked). */
export function hypotheticalVerdictText(result: Evaluation) {
  return `If a new official check confirms this record: ${verdictText(result)} (hypothetical)`;
}

/** Plain text keeps the review portable without loading sources or sending data off device. */
export function reviewReport(bundle: Bundle, port: Escale, plan: ReviewPlan, marks: readonly ReviewCheck[]) {
  const line = (label: string, result: Evaluation) =>
    `${label} — ${verdictText(result)} · ${comparison.ageDays(result.age_days)}\nFlags: ${reasonText(result.reasons)}`;
  const record = port.primary_record;
  const urls = sourceUrls(port);
  const lines = [
    `BM Harbor Spatial · ${port.name} · evidence review`,
    bundle.safety_banner,
    "",
    `Bundle ${bundle.bundle_version} · reference ${bundle.reference_date}`,
    `Official record: ${record?.name ?? "n/a"} · extracted: ${record?.extracted_at ?? "n/a"}`,
    `Gap: ${comparison.distance(plan.original.gap_km_display)} · zone match: ${comparison.match(plan.original.zone_match)}`,
    line("Original chart", plan.original),
    "",
    `${plan.date === bundle.reference_date ? "Reference" : "Simulated"} date: ${plan.date}`,
    line(review.unchanged, plan.selected),
    ...plan.events.map((e) => `${review[e.kind]}: ${e.date} · ${verdictText(e.before)} → ${verdictText(e.after)}`),
    "",
    "Hypothetical source check only. No source was fetched or updated.",
    plan.refreshed
      ? `${review.simulated} — ${hypotheticalVerdictText(plan.refreshed)} · ${comparison.ageDays(plan.refreshed.age_days)}\nFlags: ${reasonText(plan.refreshed.reasons)}`
      : review.unavailable,
    "",
    review.progress(marks.length, plan.checks.length),
    ...plan.checks.map((check) => `[${marks.includes(check) ? "x" : " "}] ${checkText(check, port, plan.selected)}`),
    "",
    "Bundled source references",
    ...(urls.length ? urls : [review.noSource]),
  ];
  return lines.join("\n") + "\n";
}
