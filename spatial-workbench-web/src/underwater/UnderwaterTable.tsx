import { DoubleSide } from "three";
import { Html } from "@react-three/drei";
import { tokens } from "../data/loadBundle";
import { diagram, shippedFrame, sideAnchor, underwaterCopy, type SensorState, type UnderwaterCopy } from "./underwaterView";

const T = tokens.dimensions.table;
const C = tokens.chart_palette;

/** The water column stands just outside the ring, away from the table. */
const COL_X = -0.15;

const frame = shippedFrame();
const copy = underwaterCopy(frame, "en");
const drawn = diagram(frame);

/** Diagram beside the holographic table (left of the bezel, off the chart): water column and AnchorSwing ring. */
export function UnderwaterTable() {
  const inset = sideAnchor(T.width_m, T.depth_m, T.bezel_m);
  const keel = drawn.keelDepthM;
  const foot = drawn.pilotFootEndDepthM - keel;
  // Amber only for a sensor that stops; no sensor at all is a neutral state, not a fault.
  const dropout = frame.depth.state === "dropout";
  const ringColor = drawn.ringDropout || dropout ? C.glow_amber.hex : frame.swing.state === "absent" ? C.muted.hex : C.sky_strong.hex;
  return (
    <group position={[inset.x, -inset.south, 0]} raycast={() => null}>
      <mesh position={[COL_X, 0, drawn.pilotFootEndDepthM / 2]}>
        <boxGeometry args={[0.07, 0.045, drawn.pilotFootEndDepthM]} />
        <meshStandardMaterial color={C.sky.hex} transparent opacity={0.45} roughness={0.2} metalness={0.1} />
      </mesh>
      <mesh position={[COL_X, 0, keel / 2]}>
        <boxGeometry args={[0.09, 0.02, keel]} />
        <meshStandardMaterial color={C.bezel.hex} roughness={0.45} metalness={0.35} />
      </mesh>
      <mesh position={[COL_X, 0, keel + foot / 2]}>
        <boxGeometry args={[0.11, 0.028, foot]} />
        {/* Target margin, not a measurement: neutral, never the READY green. */}
        <meshStandardMaterial color={C.muted.hex} roughness={0.5} metalness={0.1} />
      </mesh>
      <mesh position={[0, 0, 0.004]} rotation={[0, 0, 0]}>
        <ringGeometry args={[drawn.ringRadiusM * 0.86, drawn.ringRadiusM, 64]} />
        <meshBasicMaterial
          color={ringColor}
          transparent
          opacity={0.95}
          side={DoubleSide}
          toneMapped={false}
        />
      </mesh>
      {dropout &&
        [0.25, 0.5, 0.75].map((t) => (
          <mesh key={t} position={[COL_X, 0, keel + foot * t]} rotation={[0, 0.4, 0]}>
            <boxGeometry args={[0.13, 0.008, 0.004]} />
            <meshBasicMaterial color={C.glow_amber.hex} transparent opacity={0.9} toneMapped={false} />
          </mesh>
        ))}
      <Html position={[0, drawn.ringRadiusM + 0.03, 0.02]} zIndexRange={[34, 0]} style={{ pointerEvents: "none" }}>
        <Readout copy={copy} />
      </Html>
    </group>
  );
}

/** Amber for a dropout (a sensor that stopped), muted for no sensor, plain text for a live value. */
function toneFor(state: SensorState): string {
  return state === "dropout" ? C.glow_amber.hex : state === "absent" ? C.muted.hex : C.text.hex;
}

function Readout({ copy }: { copy: UnderwaterCopy }) {
  return (
    <div
      data-testid="underwater-view"
      data-pilot-foot-m={String(frame.pilotFootM)}
      data-swing-name="AnchorSwing"
      data-depth-state={frame.depth.state}
      data-swing-state={frame.swing.state}
      style={{
        // Above the ring, opening away from the table, so the box stays beside the chart, never on it
        // (it no longer covers the gap label at Ajaccio, nor sits on the route at corridor scale).
        transform: "translate(calc(-100% - 16px), -100%)",
        width: 196,
        padding: "8px 10px",
        borderRadius: 8,
        background: "rgb(15 23 42 / 0.92)",
        border: `1px solid ${C.sky.hex}`,
        color: C.text.hex,
        fontFamily: "Manrope, sans-serif",
        lineHeight: 1.35,
      }}
    >
      <div style={{ fontSize: 11, fontWeight: 700, letterSpacing: "0.08em", textTransform: "uppercase", color: C.sky.hex }}>{copy.title}</div>
      <div data-testid="diagram-note" style={{ fontSize: 11, color: C.muted.hex, marginBottom: 2 }}>{copy.diagramNote}</div>
      <div data-testid="pilot-foot" data-tone="neutral" style={{ fontSize: 13, fontWeight: 700, color: C.text.hex }}>{copy.pilotFoot}</div>
      <div data-testid="example-values" style={{ margin: "3px 0", padding: "3px 6px", border: `1px dashed ${C.muted.hex}`, borderRadius: 6, color: C.muted.hex }}>
        <div style={{ fontSize: 12, fontStyle: "italic" }}>
          {copy.draft} · {copy.loa}
        </div>
        <div style={{ fontSize: 10.5, lineHeight: 1.3 }}>{copy.exampleNote}</div>
      </div>
      <div data-testid="depth-line" data-state={frame.depth.state} style={{ fontSize: 12, fontWeight: 700, color: toneFor(frame.depth.state) }}>{copy.depth}</div>
      <div data-testid="anchor-swing" style={{ fontSize: 13, fontWeight: 700 }}>{copy.swingName}</div>
      <div data-testid="swing-line" data-state={frame.swing.state} style={{ fontSize: 12, fontWeight: 700, color: toneFor(frame.swing.state) }}>{copy.swing}</div>
    </div>
  );
}
