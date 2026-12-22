import { useState } from "react";
import { ArrowLeft, Columns2, ShieldCheck, ScanSearch } from "lucide-react";
import { PortComparison } from "./PortComparison";
import { comparison } from "./workbenchCopy";
import { useStore } from "../state/store";
import { formatDate, hostOf, titleOf } from "../domain/format";
import { REASON_LABELS, type Evaluation, type Verdict } from "../domain/harborEvaluator";
import { statusColor } from "../theme";
import type { Bundle, Escale, Zone } from "../data/bundleSchema";

function PanelHeader({ icon, title }: { icon: React.ReactNode; title: string }) {
  return (
    <div className="flex items-center gap-2 border-b border-m-line px-5 py-2.5">
      {icon}
      <h2 className="text-[13px] font-bold uppercase tracking-[0.14em] text-m-fg2">{title}</h2>
    </div>
  );
}

function ZoneLine({ label, zone, testId }: { label: string; zone: Zone | null; testId: string }) {
  return (
    <div className="flex gap-3" data-testid={testId}>
      <span className="w-[52px] shrink-0 text-[14px] leading-[22px] text-m-fg3">{label}</span>
      {zone ? (
        <span className="min-w-0 text-[15px] leading-[22px] text-m-fg">
          {zone.geoname} <span className="text-m-fg3">·</span> {zone.sovereign} <span className="text-m-fg3">·</span>{" "}
          <span className="tabular-nums">MRGID {zone.mrgid}</span>
          {zone.match_method === "nearest-boundary" && <span className="text-m-fg3"> *</span>}
        </span>
      ) : (
        <span className="text-[15px] text-m-fg2">Unknown zone</span>
      )}
    </div>
  );
}

export function OfficialSourcesPanel({ escale }: { escale: Escale }) {
  const rec = escale.primary_record;
  const hidden = escale.hidden_records;
  const place = rec ? [rec.name, rec.zone_name].filter(Boolean).join(", ") : "";
  const checked = rec ? formatDate(rec.extracted_at) : null;
  const sources = (rec?.source_urls ?? []).filter((u) => /^https?:\/\//i.test(u));
  const reasons = Array.from(new Set(hidden.map((h) => h.hidden_reason)));
  return (
    <div data-testid="panel-official-sources" className="spatial-panel w-full overflow-hidden rounded-[14px] border border-m-line bg-m-panel text-left">
      <PanelHeader icon={<ScanSearch className="size-4 text-m-accent-fg" aria-hidden="true" />} title="Official sources & EEZ" />
      <section className="space-y-3 px-5 py-3" data-testid="place-clearance" aria-labelledby="clearance-title">
        <div className="flex items-start gap-3">
          <ShieldCheck className="mt-0.5 size-5 shrink-0 text-m-accent-fg" aria-hidden="true" />
          <div className="min-w-0">
            <h3 id="clearance-title" data-testid="clearance-title" className="text-[18px] font-semibold leading-6 text-m-fg">
              Clearance
            </h3>
            {rec ? (
              <p data-testid="clearance-official-port" className="text-[15px] leading-[22px] text-m-fg2">
                Official port of entry{place ? ` · ${place}` : ""}
              </p>
            ) : (
              <p data-testid="clearance-none" className="text-[15px] text-m-fg2">
                No official record is available for this escale.
              </p>
            )}
            {checked && (
              <p data-testid="clearance-checked" className="mt-0.5 text-[14px] leading-[19px] tabular-nums text-m-fg3">
                Last checked {checked}
              </p>
            )}
          </div>
        </div>
        {sources.length > 0 && (
          <div className="space-y-1">
            <h4 className="text-[14px] font-medium leading-[19px] text-m-fg3">Official sources for this port</h4>
            <ul data-testid="clearance-port-sources" className="space-y-1">
              {sources.map((url, i) => (
                <li key={url} className="rounded-md bg-m-raised px-3 py-1.5">
                  <span className="block truncate text-[15px] leading-[22px] text-m-fg first-letter:uppercase">{titleOf(url)}</span>
                  <span data-testid={`clearance-source-host-${i}`} className="block truncate text-[14px] leading-[19px] text-m-fg3">
                    {hostOf(url)}
                  </span>
                </li>
              ))}
            </ul>
          </div>
        )}
        <div className="space-y-1.5">
          <h4 className="text-[14px] font-medium leading-[19px] text-m-fg3">Exclusive Economic Zones (Marine Regions v12)</h4>
          <ZoneLine label="Record" zone={rec?.zone ?? null} testId="eez-record-zone" />
          <ZoneLine label="Stop" zone={escale.stop_zone} testId="eez-stop-zone" />
          {escale.stop_zone?.match_method === "nearest-boundary" && (
            <p data-testid="eez-stop-zone-note" className="text-[14px] leading-[19px] text-m-fg3">* nearest EEZ boundary: the stop falls on land in the simplified outline.</p>
          )}
        </div>
        {hidden.length > 0 && (
          <p data-testid="clearance-hidden" className="text-[14px] leading-[19px] text-m-fg3">
            {hidden.length} other {hidden.length === 1 ? "record" : "records"} hidden: {reasons.join(", ")}.
          </p>
        )}
      </section>
    </div>
  );
}

function Chip({ verdict, large, testId }: { verdict: Verdict; large?: boolean; testId?: string }) {
  const c = statusColor(verdict);
  return (
    <span
      data-testid={testId}
      data-verdict={verdict}
      className={`inline-flex items-center gap-1.5 rounded-full font-bold tracking-wide ${large ? "px-3.5 py-1 text-[16px]" : "px-2 py-0.5 text-[13px]"}`}
      style={{ background: `${c.hex}24`, color: c.fg, border: `1px solid ${c.hex}` }}
    >
      <span className={`${large ? "size-2.5" : "size-1.5"} rounded-full`} style={{ background: c.hex }} aria-hidden="true" />
      {verdict}
    </span>
  );
}

function bandFor(value: number | null, review: number, block: number, unit: string): { verdict: Verdict; text: string } {
  if (value === null || value < 0) return { verdict: "NEEDS_REVIEW", text: "date invalid" };
  if (value > block) return { verdict: "BLOCKED", text: `over ${block} ${unit}` };
  if (value >= review) return { verdict: "NEEDS_REVIEW", text: `${review}–${block} ${unit}` };
  return { verdict: "READY", text: `under ${review} ${unit}` };
}

function Gauge({ value, review, block, max }: { value: number; review: number; block: number; max: number }) {
  const pct = (x: number) => `${Math.min(100, (x / max) * 100)}%`;
  return (
    <div className="relative mt-1.5 h-1.5 w-full overflow-visible rounded-full bg-m-raised">
      <div className="absolute inset-y-0 left-0 rounded-l-full" style={{ width: pct(review), background: statusColor("READY").hex, opacity: 0.55 }} />
      <div className="absolute inset-y-0" style={{ left: pct(review), width: `calc(${pct(block)} - ${pct(review)})`, background: statusColor("NEEDS_REVIEW").hex, opacity: 0.55 }} />
      <div className="absolute inset-y-0 rounded-r-full" style={{ left: pct(block), right: 0, background: statusColor("BLOCKED").hex, opacity: 0.55 }} />
      <div className="absolute -top-1 h-3.5 w-1 -translate-x-1/2 rounded bg-white" style={{ left: pct(value) }} />
    </div>
  );
}

function Metric({ label, value, band, testId, gauge }: { label: string; value: string; band: { verdict: Verdict; text: string }; testId: string; gauge?: React.ReactNode }) {
  return (
    <div className="py-1">
      <div className="flex items-baseline gap-3">
        <span className="w-[86px] shrink-0 text-[14px] text-m-fg3">{label}</span>
        <span data-testid={`${testId}-value`} className="text-[17px] font-bold tabular-nums text-m-fg">
          {value}
        </span>
        <span data-testid={`${testId}-band`} className="ml-auto flex items-center gap-1.5 text-[14px] text-m-fg2">
          <Chip verdict={band.verdict} /> {band.text}
        </span>
      </div>
      {gauge}
    </div>
  );
}

export function SpatialDiagnosisPanel({ escale, evaluation, bundle }: { escale: Escale; evaluation: Evaluation; bundle: Bundle }) {
  const backToOverview = useStore((s) => s.backToOverview);
  const [compare, setCompare] = useState(false);
  const th = bundle.thresholds;
  const prof = bundle.navimap_profiles.profiles[escale.uncertainty_profile.id];
  const gap = evaluation.gap_km;
  const age = evaluation.age_days;
  return (
    <div data-testid="panel-spatial-diagnosis" className="spatial-panel w-full overflow-hidden rounded-[14px] border border-m-line bg-m-panel text-left">
      {compare ? <PortComparison bundle={bundle} current={escale.id} close={() => setCompare(false)} /> : <>
      <PanelHeader icon={<span className="size-2 rounded-full" style={{ background: statusColor(evaluation.verdict).hex }} />} title="Spatial diagnosis" />
      <div className="space-y-2.5 px-5 py-3">
        <div className="flex items-center gap-3">
          <Chip verdict={evaluation.verdict} large testId="verdict-chip" />
          <span className="text-[14px] leading-[19px] text-m-fg3">
            {escale.name} · reference date <span className="tabular-nums">{formatDate(bundle.reference_date)}</span>
          </span>
        </div>
        <ul data-testid="diagnosis-reasons" className="flex flex-wrap gap-1.5">
          {evaluation.reasons.length === 0 && <li className="text-[15px] text-m-fg2">No blocking or review reason.</li>}
          {evaluation.reasons.map((code) => (
            <li key={code} data-testid={`reason-${code}`} data-code={code} className="rounded-md border border-m-line-strong bg-m-raised px-2.5 py-1 text-[15px] font-semibold text-m-fg">
              {REASON_LABELS[code]}
            </li>
          ))}
        </ul>
        <div className="divide-y divide-m-line border-y border-m-line">
          {gap !== null && (
            <Metric
              label="Gap"
              value={`${evaluation.gap_km_display} km`}
              band={bandFor(gap, th.review_gap_km, th.block_gap_km, "km")}
              testId="diag-gap"
              gauge={<Gauge value={gap} review={th.review_gap_km} block={th.block_gap_km} max={Math.max(6, gap * 1.15)} />}
            />
          )}
          {escale.primary_record && (
            <Metric
              label="Source age"
              value={age === null ? "invalid" : `${age} days`}
              band={bandFor(age, th.review_age_days, th.block_age_days, "days")}
              testId="diag-age"
              gauge={age !== null && age >= 0 ? <Gauge value={age} review={th.review_age_days} block={th.block_age_days} max={Math.max(400, age * 1.1)} /> : undefined}
            />
          )}
          <div className="flex items-baseline gap-3 py-1">
            <span className="w-[86px] shrink-0 text-[14px] text-m-fg3">Zone match</span>
            <span data-testid="diag-zone-match" className="text-[17px] font-bold" style={{ color: evaluation.zone_match === null ? undefined : statusColor(evaluation.zone_match ? "READY" : "BLOCKED").fg }}>
              {evaluation.zone_match === null ? "n/a" : evaluation.zone_match ? "Yes" : "No"}
            </span>
            {evaluation.zone_match !== null && <span className="ml-auto text-[14px] tabular-nums text-m-fg3">
              stop MRGID {escale.stop_zone?.mrgid ?? "?"} {evaluation.zone_match ? "=" : "≠"} record MRGID {escale.primary_record?.mrgid ?? "?"}
            </span>}
          </div>
        </div>
        {prof && (
          <div data-testid="navimap-profile" className="rounded-md bg-m-raised px-3 py-2">
            <div className="truncate text-[14px] font-medium text-m-fg3">NaviMap-Ground · {prof.label}</div>
            <div className="mt-0.5 flex flex-wrap gap-x-4 text-[15px] font-semibold tabular-nums text-m-fg">
              <span data-testid="navimap-sigma">σ {prof.sigma_xy_m.typical} m ({prof.sigma_xy_m.min}–{prof.sigma_xy_m.max} m)</span>
              <span data-testid="navimap-catzoc">CATZOC {prof.s57.catzoc}</span>
              <span data-testid="navimap-quapos">QUAPOS {prof.s57.quapos}</span>
            </div>
            <div className="text-[14px] leading-[19px] text-m-fg3">Demo assignment: drives the halo only, never the verdict.</div>
          </div>
        )}
        <div className="flex items-center justify-between gap-2">
        <button
          type="button"
          data-testid="back-to-overview-btn"
          onClick={backToOverview}
          className="inline-flex items-center gap-2 rounded-full border border-m-line-strong bg-m-raised px-4 py-1.5 text-[15px] font-semibold text-m-fg hover:border-m-accent hover:bg-m-canvas active:scale-[0.98]"
        >
          <ArrowLeft className="size-4" aria-hidden="true" /> Back to overview
        </button>
        <button type="button" onClick={() => setCompare(true)} className="inline-flex items-center gap-2 rounded-full border border-sky-300/40 bg-sky-300/10 px-4 py-1.5 text-[15px] font-semibold text-sky-200 hover:border-sky-300">
          <Columns2 className="size-4" aria-hidden="true" /> {comparison.title}
        </button>
        </div>
      </div>
      </>}
    </div>
  );
}
