import { useLayoutEffect, useMemo, useRef, useState } from "react";
import { useThree } from "@react-three/fiber";
import { Html } from "@react-three/drei";
import { Group, Vector3 } from "three";
import { useStore } from "../state/store";
import { tokens } from "../data/loadBundle";
import { OfficialSourcesPanel, SpatialDiagnosisPanel } from "../ui/panels";
import { FatLine } from "./mapPrimitives";
import { useCompactEvidence } from "../ui/CompactEvidence";
import { useTable } from "./TableContext";

const P = tokens.dimensions.panel;
const T = tokens.dimensions.table;
const C = tokens.chart_palette;
const M = tokens.dimensions.motion;

/** Two DOM panels anchored in 3D, side by side above the selected place, facing the viewer. */
export function EvidencePanels() {
  const data = useStore((s) => s.data)!;
  const target = useStore((s) => s.target);
  const { camera } = useThree();
  const compact = useCompactEvidence();
  const { matrix, D, shiftNear } = useTable();
  const group = useRef<Group>(null);
  const [leader, setLeader] = useState<[number, number, number][] | null>(null);
  // Mounted as soon as a harbour is targeted (CSS-delayed fade-in), so the panels are ready when the zoom settles.
  const id = target.kind === "harbour" ? target.id : null;
  const escale = id ? data.bundle.escales.find((e) => e.id === id) : undefined;
  const prev = useRef<{ id: string | null; delay: number }>({ id: null, delay: 0 });
  if (prev.current.id !== id) prev.current = { id, delay: prev.current.id && id ? M.harbour_to_harbour_ms * 0.8 : M.zoom_duration_ms * 0.7 };
  const delay = `${prev.current.delay}ms`;

  const position = useMemo(() => new Vector3(0, T.height_m + P.offset_above_place_m, -T.distance_m - P.back_offset_m), []);
  const place = useMemo(() => new Vector3(0, -shiftNear * D, 0.01).applyMatrix4(matrix), [matrix, shiftNear, D]);

  useLayoutEffect(() => {
    const g = group.current;
    if (!g || !escale) return;
    g.lookAt(camera.position);
    g.updateMatrixWorld();
    const bottom = g.localToWorld(new Vector3(0, -P.height_m / 2 + 0.02, 0));
    setLeader([
      [place.x, place.y, place.z],
      [bottom.x, bottom.y, bottom.z],
    ]);
  }, [escale, camera, place, compact]);

  if (compact) return null;

  const pxW = Math.round(P.width_m * P.css_px_per_m);
  const factor = 400 / P.css_px_per_m;
  const dx = P.width_m / 2 + P.gap_m / 2;
  const tilt = (P.tilt_deg * Math.PI) / 180;
  const html = { transform: true, distanceFactor: factor, zIndexRange: [40, 30] as [number, number], pointerEvents: "auto" as const };
  return (
    <>
      {escale && leader && <FatLine points={leader} color={C.sky.hex} width={1.5} opacity={0.55} clip={false} />}
      <group ref={group} position={position}>
        <Html {...html} position={[-dx, 0, 0]} rotation={[0, tilt, 0]}>
          {escale && (
            <div style={{ width: pxW, ["--panel-delay" as string]: delay }} data-testid="spatial-panel-left">
              <OfficialSourcesPanel key={escale.id} escale={escale} />
            </div>
          )}
        </Html>
        <Html {...html} position={[dx, 0, 0]} rotation={[0, -tilt, 0]}>
          {escale && (
            <div style={{ width: pxW, ["--panel-delay" as string]: delay }} data-testid="spatial-panel-right">
              <SpatialDiagnosisPanel key={escale.id} escale={escale} evaluation={data.evaluations[escale.id]} bundle={data.bundle} />
            </div>
          )}
        </Html>
      </group>
    </>
  );
}
