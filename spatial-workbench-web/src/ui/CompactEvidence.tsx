import { useState, useSyncExternalStore } from "react";
import { useStore } from "../state/store";
import { OfficialSourcesPanel, SpatialDiagnosisPanel } from "./panels";

const query = "(max-width: 800px)";
function subscribe(notify: () => void) {
  const media = window.matchMedia(query);
  media.addEventListener("change", notify);
  return () => media.removeEventListener("change", notify);
}

export function useCompactEvidence() {
  return useSyncExternalStore(subscribe, () => window.matchMedia(query).matches);
}

// The 3D projection reduces controls to a few pixels on phones. Keep the same
// two panels mounted while checking the chart or switching between readings.
export function CompactEvidence({ id }: { id: string }) {
  const data = useStore(s => s.data)!;
  const port = data.bundle.escales.find(e => e.id === id);
  const [page, setPage] = useState("Sources");
  if (!port) return null;
  return (
    <section aria-label={port.name} className="compact-evidence">
      <div className="flex items-center justify-around gap-1 rounded-full bg-slate-900 p-1" role="group" aria-label="Port view">
        {["Sources", "Diagnosis", "Chart"].map(label => (
          <button key={label} type="button" aria-pressed={page === label} onClick={() => setPage(label)}
            className="min-h-11 flex-1 rounded-full text-sm font-semibold text-slate-200 aria-pressed:bg-sky-300 aria-pressed:text-slate-950">
            {label}
          </button>
        ))}
      </div>
      <div hidden={page !== "Sources"} className="overflow-auto rounded-xl">
        <OfficialSourcesPanel escale={port} />
      </div>
      <div hidden={page !== "Diagnosis"} className="overflow-auto rounded-xl">
        <SpatialDiagnosisPanel escale={port} evaluation={data.evaluations[id]} bundle={data.bundle} />
      </div>
    </section>
  );
}
