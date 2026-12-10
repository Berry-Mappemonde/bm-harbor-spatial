import { inputFromEscale, parseBundle, type Bundle, type Escale } from "../data/bundleSchema.ts";
import { evaluateHarbor, type Evaluation } from "../domain/harborEvaluator.ts";

// Keep this read-only review independent of the browser, device clock and network.
export function readSnapshot(raw: string): Bundle {
  const bundle = parseBundle(raw);
  const date = new Date(bundle.reference_date + "T00:00:00Z");
  if (!Number.isFinite(date.getTime()) || date.toISOString().slice(0, 10) !== bundle.reference_date) {
    throw new Error("Invalid reference date");
  }
  for (const port of bundle.escales) {
    const r = port.primary_record;
    if (r && (typeof r.validated !== "boolean" || typeof r.extracted_at !== "string" ||
        !Array.isArray(r.source_urls) || !r.source_urls.every((url) => typeof url === "string"))) {
      throw new Error(`Incomplete official record for ${port.id}`);
    }
  }
  return bundle;
}

function evidence(port: Escale) {
  const record = port.primary_record;
  return {
    stop: [port.route_stop.lon, port.route_stop.lat],
    stopZone: port.stop_zone?.mrgid ?? null,
    recordId: record?.id ?? null,
    recordName: record?.name ?? null,
    position: record ? [record.lon, record.lat] : null,
    recordZone: record?.mrgid ?? null,
    validated: record?.validated ?? null,
    extracted: record?.extracted_at ?? null,
    sources: [...new Set(record?.source_urls ?? [])].sort(),
  };
}

function changedFields<T extends object>(before: T, after: T) {
  return (Object.keys(before) as (keyof T)[])
    .filter((field) => JSON.stringify(before[field]) !== JSON.stringify(after[field]))
    .map((field) => ({ field, before: before[field], after: after[field] }));
}

function reasonChanges(before: Evaluation, after: Evaluation) {
  return {
    added: after.reasons.filter((r) => !before.reasons.includes(r)),
    cleared: before.reasons.filter((r) => !after.reasons.includes(r)),
  };
}

function comparePort(previous: Bundle, candidate: Bundle, port: Escale) {
  // parseBundle enforces the same pair of unique port IDs in both snapshots.
  const next = candidate.escales.find((e) => e.id === port.id)!;
  const input = inputFromEscale(previous, port);
  const dated = { ...input, reference_date: candidate.reference_date };
  const before = evaluateHarbor(input);
  const atDate = evaluateHarbor(dated);
  const withRules = evaluateHarbor({ ...dated, thresholds: candidate.thresholds });
  const after = evaluateHarbor(inputFromEscale(candidate, next));
  const steps = [
    { change: "date", from: before, to: atDate },
    { change: "thresholds", from: atDate, to: withRules },
    { change: "evidence", from: withRules, to: after },
  ].map(({ change, from, to }) => ({
    change, from: from.verdict, to: to.verdict, ...reasonChanges(from, to),
  })).filter((step) => step.added.length || step.cleared.length);

  return {
    id: port.id, name: next.name, before, after, steps,
    ...reasonChanges(before, after),
    evidence: changedFields(evidence(port), evidence(next)),
  };
}

export function compareBundles(previous: Bundle, candidate: Bundle) {
  const ports = previous.escales.map((port) => comparePort(previous, candidate, port));
  return {
    previous: { version: previous.bundle_version, date: previous.reference_date },
    candidate: { version: candidate.bundle_version, date: candidate.reference_date },
    thresholds: changedFields(previous.thresholds, candidate.thresholds),
    ports,
    // Evaluate the final result only. Intermediate flags can be cleared by a newer record.
    newFlags: ports.reduce((count, port) => count + port.added.length, 0),
  };
}

function metrics(result: Evaluation) {
  const gap = result.gap_km_display === null ? "n/a" : result.gap_km_display + " km";
  const age = result.age_days === null || result.age_days < 0 ? "n/a" : result.age_days + " days";
  return `${result.verdict} (gap ${gap}, age ${age})`;
}

export function formatChanges(report: ReturnType<typeof compareBundles>) {
  const { previous, candidate, newFlags } = report;
  const lines = [
    `Harbor evidence review · ${previous.version} (${previous.date}) → ${candidate.version} (${candidate.date})`,
    "Record quality only. Not for navigation.",
  ];
  for (const rule of report.thresholds) {
    lines.push(`  ${rule.field}: ${rule.before} → ${rule.after}`);
  }
  for (const port of report.ports) {
    lines.push("", `${port.name} · ${metrics(port.before)} → ${metrics(port.after)}`);
    for (const step of port.steps) {
      const flags = [...step.added.map((r) => "+" + r), ...step.cleared.map((r) => "-" + r)];
      lines.push(`  ${step.change}: ${step.from} → ${step.to}  ${flags.join(" ")}`);
    }
    for (const { field, before, after } of port.evidence) {
      lines.push(`  ${field}: ${JSON.stringify(before)} → ${JSON.stringify(after)}`);
    }
    lines.push(`  Current flags: ${port.after.reasons.join(", ") || "none"}`);
  }
  lines.push("", `New flags in candidate: ${newFlags}`);
  return lines.join("\n");
}
