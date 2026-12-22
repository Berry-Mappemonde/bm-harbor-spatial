import { expect, it } from "vitest";
import { loadEmbeddedBundle } from "../data/loadBundle";
import { comparePorts } from "../domain/comparePorts";
import { comparison } from "./workbenchCopy";

it("labels both simulated dates and restores the reference label on reset", () => {
  const loaded = loadEmbeddedBundle();
  if (!loaded.ok) throw new Error(loaded.error);
  const labels = ([0, 90, 365, 0] as const).map((days) =>
    comparison.date(days !== 0, comparePorts(loaded.data.bundle, days).reference),
  );
  expect(labels).toEqual([
    "Reference: 6 Dec 2026",
    "Simulated: 6 Mar 2027",
    "Simulated: 6 Dec 2027",
    "Reference: 6 Dec 2026",
  ]);
});
