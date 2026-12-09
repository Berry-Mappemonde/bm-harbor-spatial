import { useState } from "react";
import { ArrowLeft, ArrowUpRight } from "lucide-react";
import type { Bundle } from "../data/bundleSchema";
import { comparePorts, offsets, type Offset } from "../domain/comparePorts";
import { comparison as copy } from "./workbenchCopy";
import { ReviewPanel } from "./ReviewPanel";
import { review } from "./reviewCopy";
import { useStore } from "../state/store";
import { statusColor } from "../theme";

export function PortComparison({ bundle, current, close }: { bundle: Bundle; current: string; close: () => void }) {
  const [days, setDays] = useState<Offset>(0);
  const [planning, setPlanning] = useState(false);
  const select = useStore((s) => s.select);
  const { reference, ports } = comparePorts(bundle, days);
  const other = ports.find((p) => p.id !== current);
  const port = bundle.escales.find((p) => p.id === current);
  if (planning && port) {
    return <ReviewPanel bundle={bundle} port={port} initialDate={reference} back={() => setPlanning(false)} />;
  }
  const button = "inline-flex items-center justify-center gap-1.5 rounded-full border border-m-line-strong px-3 py-1.5 text-sm font-semibold hover:border-sky-300 focus-visible:outline-sky-300";

  return (
    <section data-testid="comparison" className="px-5 py-3 text-m-fg" aria-label={copy.description}>
      <div className="flex items-center justify-between">
        <h2 className="text-lg font-bold">{copy.title}</h2>
        <span className="text-sm tabular-nums text-sky-200" data-testid="comparison-date" aria-live="polite" aria-atomic="true">{copy.date(days !== 0, reference)}</span>
      </div>
      <p className="mt-1 text-sm text-m-fg2">{copy.prompt}</p>
      <div className="my-2.5 flex gap-1 rounded-lg bg-black/30 p-1" role="group" aria-label={copy.offsets}>
        {offsets.map((n) => (
          <button key={n} type="button" aria-pressed={n === days} onClick={() => setDays(n)}
            className="flex-1 rounded-md py-1.5 text-sm font-bold text-m-fg2 hover:bg-white/10 aria-pressed:bg-sky-200 aria-pressed:text-slate-950">
            {copy.offset(n)}
          </button>
        ))}
      </div>
      <table className="w-full table-fixed text-left text-sm tabular-nums" aria-label={copy.evidence}>
        <thead><tr className="border-b border-m-line-strong">
          <th className="w-[24%] py-1.5 font-medium text-m-fg2">{copy.port}</th>
          {ports.map(p => <th key={p.id} className="text-base">{p.name}</th>)}
        </tr></thead>
        <tbody className="divide-y divide-m-line">
          <tr><th className="py-1.5 font-medium text-m-fg2">{copy.record}</th>
            {ports.map(({ id, result }) => <td key={id} className="text-[13px] font-bold" style={{ color: statusColor(result.verdict).fg }}>{result.verdict.replace("_", " ")}</td>)}
          </tr>
          <tr><th className="py-1 font-medium text-m-fg2">{copy.gap}</th>
            {ports.map(({ id, result }) => <td key={id}>{copy.distance(result.gap_km_display)}</td>)}
          </tr>
          <tr><th className="py-1 font-medium text-m-fg2">{copy.zone}</th>
            {ports.map(({ id, result }) => <td key={id}>{copy.match(result.zone_match)}</td>)}
          </tr>
          <tr><th className="py-1 font-medium text-m-fg2">{copy.age}</th>
            {ports.map(({ id, result }) => <td key={id}>{copy.ageDays(result.age_days)}</td>)}
          </tr>
        </tbody>
      </table>
      <p className="my-2 text-[13px] leading-[18px] text-m-fg2" data-testid="age-explanation">
        {copy.thresholds(bundle.thresholds.review_age_days, bundle.thresholds.block_age_days)}
        <span className="block text-sky-200">
          {copy.notice(days)}
        </span>
      </p>
      <div className="flex justify-between gap-2">
        <button type="button" onClick={close} className={button}><ArrowLeft size={16} /> {copy.diagnosis}</button>
        {port && <button type="button" className={button + " bg-sky-200 text-slate-950"} onClick={() => setPlanning(true)}>{review.open}</button>}
        {other && <button type="button" className={button + " text-sky-200"} onClick={() => select(other.id)}>{copy.view(other.name)}<ArrowUpRight size={16} /></button>}
      </div>
    </section>
  );
}
