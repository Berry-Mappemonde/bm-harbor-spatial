import { useState } from "react";
import { ArrowLeft, Check, Download, RefreshCw } from "lucide-react";
import { inputFromEscale, type Bundle, type Escale } from "../data/bundleSchema";
import { formatDate } from "../domain/format";
import type { Evaluation, ReasonCode } from "../domain/harborEvaluator";
import { reviewPlan, type ReviewPlan } from "../domain/reviewPlan";
import { useStore } from "../state/store";
import { statusColor } from "../theme";
import { checkText, hypotheticalVerdictText, reasonText, review, reviewReport, verdictText } from "./reviewCopy";
import { comparison } from "./workbenchCopy";

type Page = keyof typeof review.pages;
const pages: Page[] = ["timeline", "refresh", "checks"];
const button = "inline-flex items-center justify-center gap-1.5 rounded-full border border-m-line-strong px-3 py-1.5 font-semibold hover:border-sky-300 focus-visible:outline-sky-300";
const selectable = "rounded-lg border border-m-line-strong bg-m-raised hover:border-sky-300 focus-visible:outline-sky-300 aria-pressed:border-sky-300 aria-pressed:bg-sky-300/10";

function Verdict({ result }: { result: Evaluation }) {
  return (
    <span className="font-bold" style={{ color: statusColor(result.verdict).fg }}>
      {verdictText(result)}
    </span>
  );
}

function HypotheticalVerdict({ result }: { result: Evaluation }) {
  return <span className="font-semibold text-m-fg">{hypotheticalVerdictText(result)}</span>;
}

function Reasons({ title, reasons }: { title: string; reasons: ReasonCode[] }) {
  return (
    <div>
      <h3 className="text-[13px] font-semibold text-sky-200">{title}</h3>
      <p>{reasonText(reasons)}</p>
    </div>
  );
}

function Unavailable({ plan }: { plan: ReviewPlan }) {
  return (
    <div className="space-y-3">
      <p className="text-amber-200">{review.unavailable}</p>
      <Reasons title={review.remaining} reasons={plan.original.reasons} />
    </div>
  );
}

function Timeline({ plan, select }: { plan: ReviewPlan; select: (date: string) => void }) {
  if (!plan.events.length) return <Unavailable plan={plan} />;
  return (
    <div className="space-y-2">
      <div className="flex justify-between" aria-live="polite">
        <span>{review.sourceAge} · {comparison.ageDays(plan.selected.age_days)}</span>
        <Verdict result={plan.selected} />
      </div>
      {plan.events.map((event) => (
        <button key={event.kind} type="button" aria-pressed={plan.date === event.date}
          onClick={() => select(event.date)} data-testid={`event-${event.kind}`}
          className={selectable + " flex w-full items-center justify-between px-3 py-1.5 text-left"}>
          <span>
            <strong className="block">{review[event.kind]}</strong>
            {event.before.age_days !== null && event.after.age_days !== null && (
              <span className="text-[13px] text-m-fg2">{review.step(event.before.age_days, event.after.age_days)}</span>
            )}
          </span>
          <span className="text-right">
            <span className="block font-semibold text-sky-200">{formatDate(event.date)}</span>
            <span className="text-[12px]"><Verdict result={event.before} /> → <Verdict result={event.after} /></span>
          </span>
        </button>
      ))}
      {plan.added.length > 0 && <Reasons title={review.added} reasons={plan.added} />}
      <p className="text-[13px] text-m-fg2">{review.select}</p>
    </div>
  );
}

function RefreshPreview({ plan }: { plan: ReviewPlan }) {
  if (!plan.refreshed) return <Unavailable plan={plan} />;
  return (
    <div className="space-y-3" data-testid="refresh-preview">
      <p className="text-amber-200">{review.preview}</p>
      <div className="grid grid-cols-2 gap-2">
        <div className="rounded-lg bg-m-raised p-2">
          <p className="mb-1 text-m-fg2">{review.unchanged}</p>
          <Verdict result={plan.selected} />
        </div>
        <div className="rounded-lg border border-sky-300/40 bg-sky-300/10 p-2">
          <p className="mb-1 text-sky-200">{review.simulated}</p>
          <HypotheticalVerdict result={plan.refreshed} />
        </div>
      </div>
      <Reasons title={review.remaining} reasons={plan.refreshed.reasons} />
      <Reasons title={review.cleared} reasons={plan.cleared} />
    </div>
  );
}

interface Props {
  bundle: Bundle;
  port: Escale;
  initialDate: string;
  back: () => void;
}

export function ReviewPanel({ bundle, port, initialDate, back }: Props) {
  const [date, setDate] = useState(initialDate);
  const [page, setPage] = useState<Page>("timeline");
  const plan = reviewPlan(inputFromEscale(bundle, port), date);
  const key = port.id + "/" + date;
  const marks = useStore((s) => s.reviewMarks[key]) ?? [];
  const mark = useStore((s) => s.markReview);
  const reference = date === bundle.reference_date;
  const report = reviewReport(bundle, port, plan, marks);

  return (
    <section data-testid="review-plan" className="flex h-[410px] flex-col gap-2.5 px-5 py-3 text-sm tabular-nums text-m-fg" aria-label={review.open}>
      <div className="flex items-center justify-between">
        <h2 className="text-lg font-bold">{review.title(port.name)}</h2>
        <span className="text-sky-200" data-testid="review-date" aria-live="polite">
          {comparison.date(!reference, date)}
        </span>
      </div>
      <div className="flex gap-1 rounded-lg bg-black/30 p-1" role="group" aria-label={review.open}>
        {pages.map((item) => (
          <button type="button" key={item} aria-pressed={item === page} onClick={() => setPage(item)}
            className="flex-1 rounded-md py-1.5 font-bold text-m-fg2 hover:bg-white/10 aria-pressed:bg-sky-200 aria-pressed:text-slate-950">
            {review.pages[item]}
          </button>
        ))}
      </div>
      <div key={page} className="min-h-0 flex-1 overflow-y-auto overscroll-contain" data-testid="review-content">
        {page === "timeline" && <Timeline plan={plan} select={setDate} />}
        {page === "refresh" && <RefreshPreview plan={plan} />}
        {page === "checks" && (
          <div className="space-y-2">
            <p className="text-m-fg2" role="status">{review.progress(marks.length, plan.checks.length)}</p>
            {port.primary_record && <p className="font-semibold text-sky-200">{review.record(port.primary_record.name)}</p>}
            {plan.checks.map((check) => (
              <button type="button" key={check} aria-pressed={marks.includes(check)}
                onClick={() => mark(key, check)} className={selectable + " flex w-full items-center gap-2 px-3 py-2 text-left"}>
                <span className="grid size-4 shrink-0 place-items-center rounded border border-sky-300 text-sky-200" aria-hidden="true">
                  {marks.includes(check) && <Check size={14} />}
                </span>
                {checkText(check, port, plan.selected)}
              </button>
            ))}
          </div>
        )}
      </div>
      <div className="flex items-center justify-between gap-1 border-t border-m-line pt-2">
        <button type="button" className={button} onClick={back}><ArrowLeft size={15} />{review.back}</button>
        {page === "checks" ? (
          <button type="button" className={button + " disabled:opacity-50"} disabled={!marks.length} onClick={() => mark(key, null)}>{review.clear}</button>
        ) : (
          <button type="button" className={button} onClick={() => { setDate(bundle.reference_date); setPage("timeline"); }}>
            <RefreshCw size={14} />{review.reset}
          </button>
        )}
        <a className={button + " text-sky-200"} download={`review-${port.id}-${date}.txt`}
          href={"data:text/plain;charset=utf-8," + encodeURIComponent(report)}>
          <Download size={15} />{review.download}
        </a>
      </div>
    </section>
  );
}
