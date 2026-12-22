import { useRef } from "react";
import { useFrame } from "@react-three/fiber";
import { Html } from "@react-three/drei";
import { Group, MeshBasicMaterial } from "three";
import { useStore } from "../state/store";
import { tokens } from "../data/loadBundle";
import { statusColor } from "../theme";
import { MapAnchor } from "./mapPrimitives";
import { useTable } from "./TableContext";
import type { Escale } from "../data/bundleSchema";
import type { Verdict } from "../domain/harborEvaluator";

const B = tokens.dimensions.beacon;
const C = tokens.chart_palette;
const LABELLED_WAYPOINTS = new Set(["La Rochelle", "Iles Canari", "Sainte Lucie", "Point intermédiaire Cap Verde"]);

const setCursor = (c: string) => {
  document.body.style.cursor = c;
};

function Beacon({ escale, verdict, showLabel }: { escale: Escale; verdict: Verdict; showLabel: boolean }) {
  const hovered = useStore((s) => s.hovered === escale.id);
  const setHovered = useStore((s) => s.setHovered);
  const select = useStore((s) => s.select);
  const { overview } = useTable();
  const scaleRef = useRef<Group>(null);
  const ringMat = useRef<MeshBasicMaterial>(null);
  const col = statusColor(verdict);
  const r = B.radius_m;
  const h = B.height_m;

  useFrame(({ clock }, dt) => {
    const g = scaleRef.current;
    if (g) {
      const k = hovered ? B.hover_scale : 1;
      const next = g.scale.x + (k - g.scale.x) * Math.min(1, dt * 12);
      g.scale.set(next, next, next);
    }
    if (ringMat.current) ringMat.current.opacity = hovered ? 0.95 : 0.35 + 0.25 * Math.sin(clock.elapsedTime * 2.4);
  });

  const over = () => {
    setHovered(escale.id);
    setCursor("pointer");
  };
  const out = () => {
    if (useStore.getState().hovered === escale.id) setHovered(null);
    setCursor("default");
  };

  return (
    <MapAnchor lon={escale.route_stop.lon} lat={escale.route_stop.lat} visibleFn={(v) => v.s < overview.s * 40}>
      <group ref={scaleRef}>
        <mesh position={[0, 0, h / 2]} rotation={[Math.PI / 2, 0, 0]}>
          <cylinderGeometry args={[r * 0.45, r * 0.7, h, 16]} />
          <meshStandardMaterial color={col.hex} emissive={col.hex} emissiveIntensity={hovered ? 1.6 : 0.7} />
        </mesh>
        <mesh position={[0, 0, h]}>
          <sphereGeometry args={[r * 1.25, 24, 16]} />
          <meshStandardMaterial color={col.hex} emissive={col.hex} emissiveIntensity={hovered ? 2.2 : 1.1} toneMapped={false} />
        </mesh>
        <mesh position={[0, 0, 0.001]}>
          <ringGeometry args={[r * 1.6, r * 2.8, 40]} />
          <meshBasicMaterial ref={ringMat} color={col.hex} transparent depthWrite={false} toneMapped={false} />
        </mesh>
        <mesh
          position={[0, 0, h / 2]}
          onPointerOver={over}
          onPointerOut={out}
          onClick={(e) => {
            e.stopPropagation();
            select(escale.id);
          }}
        >
          <sphereGeometry args={[B.hit_radius_m, 12, 8]} />
          <meshBasicMaterial transparent opacity={0} depthWrite={false} />
        </mesh>
      </group>
      <Html position={[0, 0, h + 0.02]} zIndexRange={[40, 30]} style={{ pointerEvents: "none" }}>
        {showLabel && (
          <button
            type="button"
            data-testid={`beacon-label-${escale.id}`}
            data-hovered={hovered ? "true" : "false"}
            onMouseEnter={over}
            onMouseLeave={out}
            onFocus={() => setHovered(escale.id)}
            onBlur={() => { if (useStore.getState().hovered === escale.id) setHovered(null); }}
            onClick={() => select(escale.id)}
            className="fade-in pointer-events-auto flex items-center gap-2 whitespace-nowrap rounded-full px-3 py-1.5 text-[14px] font-semibold tracking-wide"
            style={{
              transform: "translate(-50%, calc(-100% - 6px))",
              background: hovered ? "rgb(15 23 42 / 0.96)" : "rgb(15 23 42 / 0.82)",
              border: `1px solid ${col.hex}`,
              color: C.text.hex,
              boxShadow: hovered ? `0 0 0 3px ${col.hex}55, 0 0 22px ${col.hex}66` : `0 0 14px ${col.hex}33`,
            }}
          >
            <span className="inline-block size-2.5 rounded-full" style={{ background: col.hex }} aria-hidden="true" />
            <span>{escale.name}</span>
            <span style={{ color: C.muted.hex }}>·</span>
            <span style={{ color: col.fg }}>{verdict}</span>
          </button>
        )}
      </Html>
    </MapAnchor>
  );
}

function Waypoints({ showLabels }: { showLabels: boolean }) {
  const data = useStore((s) => s.data)!;
  const { overview } = useTable();
  const escaleStops = new Set(data.bundle.escales.map((e) => e.route_stop.name));
  return (
    <>
      {data.bundle.corridor.waypoints
        .filter((w) => !escaleStops.has(w.name))
        .map((w, i) => (
          <MapAnchor key={`${w.name}-${i}`} lon={w.lon} lat={w.lat} visibleFn={(v) => v.s < overview.s * 6}>
            <mesh position={[0, 0, 0.002]}>
              <circleGeometry args={[0.0045, 16]} />
              <meshBasicMaterial color={C.sky.hex} toneMapped={false} />
            </mesh>
            {LABELLED_WAYPOINTS.has(w.name) && (
              <Html position={[0, 0, 0.004]} zIndexRange={[29, 20]} style={{ pointerEvents: "none" }}>
                {showLabels && <span className="fade-in block whitespace-nowrap text-[12px] font-medium" style={{
                  color: C.muted.hex,
                  // La Rochelle sits immediately west of the Ajaccio button.
                  transform: w.name === "La Rochelle" ? "translate(calc(-100% - 8px), -50%)" : "translate(8px, -50%)",
                }}>
                  {w.name === "Point intermédiaire Cap Verde" ? "Cap Verde (waypoint)" : w.name}
                </span>}
              </Html>
            )}
          </MapAnchor>
        ))}
    </>
  );
}

export function Beacons() {
  const data = useStore((s) => s.data)!;
  const settled = useStore((s) => s.settled);
  const showLabels = settled?.kind === "overview";
  return (
    <>
      <Waypoints showLabels={showLabels} />
      {data.bundle.escales.map((e) => (
        <Beacon key={e.id} escale={e} verdict={data.evaluations[e.id].verdict} showLabel={showLabels} />
      ))}
    </>
  );
}
