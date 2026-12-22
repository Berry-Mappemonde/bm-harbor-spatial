import { useEffect, useMemo, useRef } from "react";
import { useFrame } from "@react-three/fiber";
import { Euler, Matrix4, Plane, Quaternion, Vector3 } from "three";
import { useStore, sameTarget, type Target } from "../state/store";
import { tokens } from "../data/loadBundle";
import { easeInOutCubic, tweenView, viewFromBbox, type View } from "../geo/projection";
import { TableCtx, inTable, type TableCtxValue } from "./TableContext";
import { MapLayers } from "./MapLayers";
import { Beacons } from "./Beacons";
import { HarbourLabels } from "./HarbourLabels";
import { EvidencePanels } from "./EvidencePanels";
import { FatLine } from "./mapPrimitives";
import { UnderwaterTable } from "../underwater/UnderwaterTable";

const T = tokens.dimensions.table;
const MOTION = tokens.dimensions.motion;
const C = tokens.chart_palette;
const SHIFT_NEAR = 0.06;
const SIDE_SCALE = 0.62;
const SIDE_SHIFT_M = 0.2;

interface Segment {
  from: View;
  to: View;
  dur: number;
}

function useViewAnimator(views: Record<string, View>, overview: View, overviewSide: View) {
  const viewRef = useRef<View>({ ...overview });
  const anim = useRef<{ segs: Segment[]; start: number; target: Target } | null>(null);
  const target = useStore((s) => s.target);
  const setSettled = useStore((s) => s.setSettled);

  useEffect(() => {
    const to = target.kind === "overview" ? (target.side ? overviewSide : overview) : views[target.id];
    const from = { ...viewRef.current };
    const [lx, ly] = [(to.cx - from.cx) * from.s, (to.cy - from.cy) * from.s];
    if (Math.abs(from.s - to.s) / to.s < 1e-6 && Math.abs(lx) < 1e-6 && Math.abs(ly) < 1e-6) {
      viewRef.current = { ...to };
      anim.current = null;
      if (!sameTarget(useStore.getState().settled, target)) setSettled(target, 0);
      return;
    }
    const farJump = from.s > overview.s * 3 && !inTable(lx, ly, T.width_m * 1.5, T.depth_m * 1.5);
    const segs: Segment[] = farJump
      ? [
          { from, to: overview, dur: MOTION.harbour_to_harbour_ms * 0.45 },
          { from: overview, to, dur: MOTION.harbour_to_harbour_ms * 0.55 },
        ]
      : [{ from, to, dur: MOTION.zoom_duration_ms }];
    anim.current = { segs, start: performance.now(), target };
    setSettled(null);
  }, [target, views, overview, overviewSide, setSettled]);

  useFrame(() => {
    const a = anim.current;
    if (!a) return;
    let t = performance.now() - a.start;
    const total = a.segs.reduce((n, s) => n + s.dur, 0);
    for (const seg of a.segs) {
      if (t <= seg.dur) {
        viewRef.current = tweenView(seg.from, seg.to, easeInOutCubic(t / seg.dur));
        return;
      }
      t -= seg.dur;
    }
    viewRef.current = { ...a.segs[a.segs.length - 1].to };
    anim.current = null;
    setSettled(a.target, total);
  });
  return viewRef;
}

function TableBody() {
  const W = T.width_m;
  const D = T.depth_m;
  const b = T.bezel_m;
  return (
    <>
      <mesh position={[0, 0, -T.thickness_m / 2]} receiveShadow>
        <boxGeometry args={[W + 2 * b, D + 2 * b, T.thickness_m]} />
        <meshStandardMaterial color={C.bezel.hex} roughness={0.55} metalness={0.35} />
      </mesh>
      <mesh position={[0, 0, 0.0004]}>
        <planeGeometry args={[W, D]} />
        <meshStandardMaterial color={C.abyss.hex} roughness={0.9} metalness={0.05} emissive={C.abyss.hex} emissiveIntensity={0.35} />
      </mesh>
    </>
  );
}

export function ChartTable() {
  const data = useStore((s) => s.data);
  const W = T.width_m;
  const D = T.depth_m;
  const tilt = (T.tilt_deg * Math.PI) / 180;
  const ctxBase = useMemo(() => {
    const position = new Vector3(0, T.height_m, -T.distance_m);
    const rotation = new Euler(-Math.PI / 2 + tilt, 0, 0);
    const matrix = new Matrix4().compose(position, new Quaternion().setFromEuler(rotation), new Vector3(1, 1, 1));
    const planes = [
      new Plane(new Vector3(1, 0, 0), W / 2),
      new Plane(new Vector3(-1, 0, 0), W / 2),
      new Plane(new Vector3(0, 1, 0), D / 2),
      new Plane(new Vector3(0, -1, 0), D / 2),
    ].map((p) => p.applyMatrix4(matrix));
    return { position, rotation, matrix, planes };
  }, [W, D, tilt]);

  const { overview, overviewSide, views } = useMemo(() => {
    const b = data!.bundle;
    const overview = viewFromBbox(b.corridor.overview_view.bbox, W, D);
    const s = overview.s * SIDE_SCALE;
    return {
      overview,
      overviewSide: { cx: overview.cx + (SIDE_SHIFT_M * W) / s, cy: overview.cy, s },
      views: Object.fromEntries(b.escales.map((e) => [e.id, viewFromBbox(e.harbour_view.bbox, W, D, SHIFT_NEAR)])),
    };
  }, [data, W, D]);
  const viewRef = useViewAnimator(views, overview, overviewSide);

  const ctx: TableCtxValue = useMemo(
    () => ({ viewRef, W, D, planes: ctxBase.planes, matrix: ctxBase.matrix, overview, views, shiftNear: SHIFT_NEAR }),
    [viewRef, W, D, ctxBase, overview, views],
  );

  return (
    <TableCtx.Provider value={ctx}>
      <mesh position={[0, T.height_m / 2 - 0.05, -T.distance_m]}>
        <cylinderGeometry args={[0.07, 0.16, T.height_m - 0.1, 32]} />
        <meshStandardMaterial color={C.bezel.hex} roughness={0.6} metalness={0.4} />
      </mesh>
      <group position={ctxBase.position} rotation={ctxBase.rotation}>
        <TableBody />
        <TableRim W={W} D={D} />
        <MapLayers />
        <Beacons />
        <HarbourLabels />
        <UnderwaterTable />
      </group>
      <EvidencePanels />
    </TableCtx.Provider>
  );
}

function TableRim({ W, D }: { W: number; D: number }) {
  const points = useMemo<[number, number][]>(
    () => [
      [-W / 2, -D / 2],
      [W / 2, -D / 2],
      [W / 2, D / 2],
      [-W / 2, D / 2],
      [-W / 2, -D / 2],
    ],
    [W, D],
  );
  return <FatLine points={points} color={C.sky.hex} width={1.5} opacity={0.4} z={0.003} clip={false} />;
}
