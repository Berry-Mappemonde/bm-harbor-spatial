import { inputFromEscale, type Bundle } from "../data/bundleSchema";
import { evaluateHarbor } from "./harborEvaluator";

export const offsets = [0, 90, 365] as const;
export type Offset = typeof offsets[number];

/** Re-evaluate a copy of each input. The chart always uses the original bundle date. */
export function comparePorts(bundle: Bundle, days: Offset) {
  const date = new Date(bundle.reference_date + "T00:00:00Z");
  date.setUTCDate(date.getUTCDate() + days);
  const reference = date.toISOString().slice(0, 10);
  const ports = bundle.escales.map((port) => ({
    id: port.id,
    name: port.name,
    result: evaluateHarbor({ ...inputFromEscale(bundle, port), reference_date: reference }),
  }));
  return { reference, ports };
}
