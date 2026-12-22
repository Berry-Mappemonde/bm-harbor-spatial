import type { Offset } from "../domain/comparePorts";
import { formatDate } from "../domain/format";

export const guide = {
  start: "Select a beacon or press Next to begin",
  opening: (name?: string) => `Opening ${name ?? "port record"}…`,
  returning: "Returning to the route…",
  inspect: (name: string) => `Inspect the port record for ${name}`,
  corridor: "Corridor scale · NAVIGUIDE 2027 La Rochelle → Marigot",
  harbour: (name: string) => `Harbour scale · ${name}`,
  zooming: "Zooming…",
  gap: "Route stop to official record",
};

export const comparison = {
  title: "Compare ports",
  description: "Compare port records",
  date: (simulated: boolean, iso: string) =>
    `${simulated ? "Simulated" : "Reference"}: ${formatDate(iso) ?? "n/a"}`,
  prompt: "What if neither record is updated?",
  offsets: "Days after the reference date",
  offset: (days: Offset) => days ? `+${days} days` : "Reference",
  evidence: "Port evidence",
  port: "Port",
  record: "Record",
  gap: "Gap",
  zone: "Zone match",
  age: "Source age",
  distance: (km: string | null) => km === null ? "n/a" : `${km} km`,
  match: (value: boolean | null) => value === null ? "n/a" : value ? "Yes" : "No",
  ageDays: (days: number | null) => days === null || days < 0 ? "n/a" : `${days} days`,
  thresholds: (review: number, block: number) => `Review at ${review} days. Block after ${block} days.`,
  notice: (days: Offset) => days ? "Simulation only. The chart keeps its original date." : "Both records use the chart’s reference date.",
  diagnosis: "Diagnosis",
  view: (name: string) => `View ${name}`,
};
