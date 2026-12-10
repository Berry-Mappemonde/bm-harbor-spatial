import { spawnSync } from "node:child_process";
import { mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { fileURLToPath } from "node:url";
import { expect, it } from "vitest";
import { compareBundles, formatChanges, readSnapshot } from "./bundleChanges";

const path = fileURLToPath(new URL("../../../shared/harbor_spatial_bundle.json", import.meta.url));
const raw = readFileSync(path, "utf8");
const previous = readSnapshot(raw);
const snapshot = () => readSnapshot(raw);

it("matches ports by ID and ignores source ordering without changing either snapshot", () => {
  const candidate = snapshot();
  candidate.escales.reverse();
  for (const port of candidate.escales) {
    const urls = port.primary_record!.source_urls;
    urls.push(...urls);
  }
  const saved = structuredClone(candidate);
  const report = compareBundles(previous, candidate);
  expect(report.newFlags).toBe(0);
  expect(report.ports.every((p) => !p.steps.length && !p.evidence.length)).toBe(true);
  expect(candidate).toEqual(saved);
  expect(previous).toEqual(snapshot());
});

it("surfaces new reasons even if a port stays blocked", () => {
  const candidate = snapshot();
  candidate.reference_date = "2027-03-06";
  const report = compareBundles(previous, candidate);
  expect(report.newFlags).toBe(2);
  expect(report.ports.find((p) => p.id === "marigot")?.steps).toEqual([
    { change: "date", from: "BLOCKED", to: "BLOCKED", added: ["SOURCE_AGING"], cleared: [] },
  ]);
  expect(formatChanges(report)).toContain("date: BLOCKED → BLOCKED  +SOURCE_AGING");
});

it("separates time, rule and evidence changes, counting only flags left at the end", () => {
  const candidate = snapshot();
  candidate.reference_date = "2027-03-06";
  candidate.thresholds.block_age_days = 190;
  for (const port of candidate.escales) port.primary_record!.extracted_at = "2027-03-05T12:00:00Z";
  const report = compareBundles(previous, candidate);
  expect(report.newFlags).toBe(0);
  expect(report.thresholds).toEqual([{ field: "block_age_days", before: 365, after: 190 }]);
  expect(report.ports.find((p) => p.id === "ajaccio")?.steps).toMatchObject([
    { change: "date", added: ["SOURCE_AGING"] },
    { change: "thresholds", added: ["SOURCE_EXPIRED"], cleared: ["SOURCE_AGING"] },
    { change: "evidence", cleared: ["SOURCE_EXPIRED"], to: "READY" },
  ]);
});

it("reports a lost primary record without inventing a distance or age", () => {
  const candidate = snapshot();
  candidate.escales.find((p) => p.id === "marigot")!.primary_record = null;
  const report = compareBundles(previous, candidate);
  expect(report.newFlags).toBe(1);
  expect(formatChanges(report)).toContain("NEEDS_REVIEW (gap n/a, age n/a)");
  expect(formatChanges(report)).toContain("+NO_OFFICIAL_RECORD");
});

it("lists changed sources even when readiness stays the same", () => {
  const candidate = snapshot();
  const record = candidate.escales[0].primary_record!;
  const urls = record.source_urls;
  record.source_urls = [];
  const report = compareBundles(previous, candidate);
  expect(report.ports[0].evidence).toEqual([{ field: "sources", before: urls, after: [] }]);
  expect(report.newFlags).toBe(0);
});

it("rejects rolled-over reference dates and mistyped validation flags", () => {
  expect(() => readSnapshot(raw.replace("2026-12-06", "2026-02-30"))).toThrow(/date/);
  expect(() => readSnapshot(raw.replace(/"validated":\s*true/, '"validated":"false"'))).toThrow(/record/);
});

it("provides distinct CLI exits for a clean comparison, new flags and bad input", () => {
  const script = fileURLToPath(new URL("./reviewBundle.ts", import.meta.url));
  const dir = mkdtempSync(join(tmpdir(), "harbor-review-"));
  const file = join(dir, "candidate.json");
  const run = (...args: string[]) => spawnSync(process.execPath,
    ["--experimental-strip-types", script, path, file, "--json", ...args], { encoding: "utf8" });
  try {
    writeFileSync(file, raw);
    expect(run("--fail-on-new-flags").status).toBe(0);
    writeFileSync(file, raw.replace("2026-12-06", "2027-03-06"));
    const normal = run();
    expect(normal.status).toBe(0);
    expect(JSON.parse(normal.stdout).newFlags).toBe(2);
    expect(run("--fail-on-new-flags").status).toBe(2);
    writeFileSync(file, "{");
    const invalid = run();
    expect(invalid.status).toBe(1);
    expect(invalid.stdout).toBe("");
    expect(invalid.stderr).toContain(file);
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
}, 15000);
