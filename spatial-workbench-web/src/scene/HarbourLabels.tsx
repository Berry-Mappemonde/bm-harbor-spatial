import { useMemo, useRef } from "react";
import { useFrame, useThree } from "@react-three/fiber";
import { Html } from "@react-three/drei";
import { Vector3 } from "three";
import { useStore } from "../state/store";
import { tokens } from "../data/loadBundle";
import { statusColor } from "../theme";
import { merc, segmentIntersection, toLocal } from "../geo/projection";
import { zoneShort } from "../domain/format";
import { MapAnchor } from "./mapPrimitives";
import { guide } from "../ui/workbenchCopy";
import { harbourness, useTable } from "./TableContext";
import type { Escale, Zone } from "../data/bundleSchema";

const C = tokens.chart_palette;

function Markers({ escale }: { escale: Escale }) {
  const { views, overview } = useTable();
  const vis = (v: Parameters<typeof harbourness>[0]) => harbourness(v, views[escale.id], overview) > 0.3;
  const rec = escale.primary_record;
  return (
    <>
      <MapAnchor lon={escale.route_stop.lon} lat={escale.route_stop.lat} visibleFn={vis}>
        <mesh position={[0, 0, 0.003]}>
          <ringGeometry args={[0.011, 0.016, 40]} />
          <meshBasicMaterial color={C.sky_strong.hex} toneMapped={false} />
        </mesh>
        <mesh position={[0, 0, 0.003]}>
          <circleGeometry args={[0.005, 24]} />
          <meshBasicMaterial color={C.sky.hex} toneMapped={false} />
        </mesh>
      </MapAnchor>
      {rec && (
        <MapAnchor lon={rec.lon} lat={rec.lat} visibleFn={vis}>
          <mesh position={[0, 0, 0.006]} scale={[1, 1, 0.45]}>
            <octahedronGeometry args={[0.013, 0]} />
            <meshStandardMaterial color="#ffffff" emissive={tokens.panel_palette.accent_fg.hex} emissiveIntensity={0.9} />
          </mesh>
        </MapAnchor>
      )}
    </>
  );
}

function ZoneChip({ zone }: { zone: Zone | null }) {
  if (!zone) return null;
  const uk = zone.sovereign === "United Kingdom";
  const col = uk ? C.zone_uk.hex : C.zone_fr.hex;
  return (
    <span className="mt-1 inline-flex items-center gap-1.5 rounded px-1.5 py-0.5 text-[12px] font-semibold" style={{ background: `${col}26`, color: col, border: `1px solid ${col}66` }}>
      {zoneShort(zone.iso2, zone.sovereign)} · {zone.name} · MRGID {zone.mrgid}
    </span>
  );
}

const labelBox = "fade-in whitespace-nowrap rounded-md px-2.5 py-1.5 leading-tight";
const labelStyle = { background: "rgb(15 23 42 / 0.88)", border: "1px solid rgb(148 163 184 / 0.25)", color: C.text.hex };

function Labels({ escale, active }: { escale: Escale; active: boolean }) {
  const data = useStore((s) => s.data)!;
  const { views, matrix } = useTable();
  const { camera, size } = useThree();
  const gapRef = useRef<HTMLDivElement>(null);
  const ev = data.evaluations[escale.id];
  const rec = escale.primary_record!;
  const view = views[escale.id];
  const geo = useMemo(() => {
    const s = merc(escale.route_stop.lon, escale.route_stop.lat);
    const r = merc(rec.lon, rec.lat);
    const stop = toLocal(view, s);
    const record = toLocal(view, r);
    const mid: [number, number] = [(stop[0] + record[0]) / 2, (stop[1] + record[1]) / 2];
    const border = data.bundle.zone_borders.find((b) => b.escale_id === escale.id);
    let crossing: [number, number] | null = null;
    for (const line of border?.lines.filter((l) => l.mrgid === 8412) ?? []) {
      const pts = line.coordinates.map(([lon, lat]) => merc(lon, lat));
      for (let i = 0; i < pts.length - 1 && !crossing; i++) {
        const hit = segmentIntersection(s, r, pts[i], pts[i + 1]);
        if (hit) crossing = toLocal(view, hit);
      }
    }
    return { stop, record, mid, crossing, borderLabel: border?.label };
  }, [escale, rec, view, data]);

  const tmp = useMemo(() => [new Vector3(), new Vector3()], []);
  useFrame(() => {
    const el = gapRef.current;
    if (!el || !active) return;
    const [a, b] = tmp;
    a.set(geo.stop[0], geo.stop[1], 0.002).applyMatrix4(matrix).project(camera);
    b.set(geo.record[0], geo.record[1], 0.002).applyMatrix4(matrix).project(camera);
    const px = Math.hypot(((a.x - b.x) * size.width) / 2, ((a.y - b.y) * size.height) / 2);
    el.dataset.screenLengthPx = px.toFixed(0);
  });

  const col = statusColor(ev.verdict);
  const sig = escale.uncertainty_profile.sigma_xy_m;
  return (
    <>
      <Html position={[geo.stop[0], geo.stop[1], 0.01]} zIndexRange={[29, 20]} style={{ pointerEvents: "none" }}>
        {active && <div data-testid="harbour-stop-label" className={labelBox} style={{ ...labelStyle, transform: "translate(18px, -85%)" }}>
          <div className="text-[12px] font-semibold uppercase tracking-[0.12em]" style={{ color: C.sky.hex }}>NAVIGUIDE route stop</div>
          <div className="text-[14px] font-semibold">{escale.route_stop.name}</div>
          <ZoneChip zone={escale.stop_zone} />
        </div>}
      </Html>
      <Html position={[geo.record[0], geo.record[1], 0.01]} zIndexRange={[29, 20]} style={{ pointerEvents: "none" }}>
        {active && <div data-testid="harbour-record-label" className={labelBox} style={{ ...labelStyle, transform: "translate(18px, 6px)" }}>
          <div className="text-[12px] font-semibold uppercase tracking-[0.12em]" style={{ color: tokens.panel_palette.accent_fg.hex }}>Official record (BI)</div>
          <div className="text-[14px] font-semibold">{rec.name}</div>
          <ZoneChip zone={rec.zone} />
          <div data-testid="halo-label" className="mt-1 text-[12px]" style={{ color: C.glow_amber.hex }}>
            Uncertainty halo σ {sig.typical} m · max {sig.max} m
          </div>
        </div>}
      </Html>
      <Html position={[geo.mid[0], geo.mid[1], 0.01]} zIndexRange={[29, 20]} style={{ pointerEvents: "none" }}>
        {active && <div
          ref={gapRef}
          data-testid="gap-label"
          className="fade-in whitespace-nowrap rounded-xl px-3 py-1.5 text-center text-[16px] font-bold tabular-nums"
          style={{ transform: "translate(calc(-100% - 16px), -50%)", background: "rgb(15 23 42 / 0.92)", border: `1.5px solid ${col.hex}`, color: col.fg }}
        >
          <span className="block text-xs font-medium text-slate-200">{guide.gap}</span>
          {ev.gap_km_display} km
        </div>}
      </Html>
      {geo.crossing && (
        <Html position={[geo.crossing[0], geo.crossing[1], 0.01]} zIndexRange={[29, 20]} style={{ pointerEvents: "none" }}>
          {active && <div
            data-testid="border-label"
            className="fade-in whitespace-nowrap rounded px-2 py-1 text-[12px] font-bold uppercase tracking-[0.08em]"
            style={{ transform: "translate(16px, -50%)", background: "rgb(15 23 42 / 0.92)", border: `1.5px solid ${C.border_highlight.hex}`, color: C.border_highlight.hex }}
          >
            {geo.borderLabel}
          </div>}
        </Html>
      )}
    </>
  );
}

export function HarbourLabels() {
  const data = useStore((s) => s.data)!;
  const settled = useStore((s) => s.settled);
  return (
    <>
      {data.bundle.escales.map((e) => (
        <group key={e.id}>
          <Markers escale={e} />
          {e.primary_record && <Labels escale={e} active={settled?.kind === "harbour" && settled.id === e.id} />}
        </group>
      ))}
    </>
  );
}
