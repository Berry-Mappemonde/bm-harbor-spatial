import { ChevronLeft, ChevronRight } from "lucide-react";
import { useStore, STEP_COUNT } from "../state/store";
import { statusColor } from "../theme";

export function StepBar() {
  const data = useStore((s) => s.data)!;
  const step = useStore((s) => s.step);
  const entered = useStore((s) => s.entered);
  const { goStep, next, back } = useStore.getState();
  const name = (id: string) => data.bundle.escales.find((e) => e.id === id)?.name ?? id;
  const v = (id: string) => data.evaluations[id]?.verdict;
  const steps = [
    { n: 1, label: `${name("ajaccio")} · ${v("ajaccio")}`, color: statusColor(v("ajaccio")).hex },
    { n: 2, label: `${name("marigot")} · ${v("marigot")}`, color: statusColor(v("marigot")).hex },
    { n: 3, label: "Overview" },
    { n: 4, label: "Offline Mode" },
    { n: 5, label: "Tokens" },
  ];
  return (
    <nav aria-label="Jury tour" data-testid="step-bar" className="hud-glass absolute inset-x-0 bottom-0 z-[55] flex items-center gap-3 px-4 py-2.5">
      <button
        type="button"
        data-testid="step-back-btn"
        onClick={back}
        disabled={step === 1}
        className="inline-flex items-center gap-1 rounded-full border border-slate-600/60 px-3 py-1.5 text-[14px] font-semibold text-slate-200 hover:bg-slate-700/50 disabled:cursor-not-allowed disabled:opacity-35"
      >
        <ChevronLeft className="size-4" aria-hidden="true" /> Back
      </button>
      <ol className="hidden min-w-0 flex-1 items-center justify-center-safe gap-1.5 overflow-x-auto min-[801px]:flex">
        {steps.map((s) => {
          const active = s.n === step;
          return (
            <li key={s.n}>
              <button
                type="button"
                data-testid={`step-btn-${s.n}`}
                aria-current={active ? "step" : undefined}
                data-active={active ? "true" : "false"}
                onClick={() => goStep(s.n)}
                className="flex items-center gap-2 whitespace-nowrap rounded-full px-3 py-1.5 text-[14px] font-semibold"
                style={{
                  background: active ? "rgb(125 211 252 / 0.16)" : "transparent",
                  color: active ? "#e2e8f0" : "#94a3b8",
                  border: `1px solid ${active ? "rgb(125 211 252 / 0.55)" : "transparent"}`,
                }}
              >
                <span
                  className="inline-flex size-5 items-center justify-center rounded-full text-[12px] tabular-nums"
                  style={{ background: s.color ?? (active ? "#7dd3fc" : "#334155"), color: "#0f172a" }}
                >
                  {s.n}
                </span>
                {s.label}
              </button>
            </li>
          );
        })}
      </ol>
      <span data-testid="step-indicator" className="flex-1 text-center text-[13px] tabular-nums text-slate-300 min-[801px]:flex-none">
        Step {step} of {STEP_COUNT}
        {!entered && <span className="block text-sky-300 min-[801px]:ml-2 min-[801px]:inline">Press Next to start</span>}
      </span>
      <button
        type="button"
        data-testid="step-next-btn"
        onClick={next}
        disabled={entered && step === STEP_COUNT}
        className="inline-flex items-center gap-1 rounded-full px-4 py-1.5 text-[14px] font-bold text-slate-900 hover:brightness-110 disabled:cursor-not-allowed disabled:opacity-35"
        style={{ background: "#7dd3fc" }}
      >
        Next <ChevronRight className="size-4" aria-hidden="true" />
      </button>
    </nav>
  );
}
