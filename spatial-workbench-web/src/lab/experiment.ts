import casesJson from "../../../shared/evidence_lab/cases.json";
import wordJson from "../../../shared/evidence_lab/words.json";
import { inputFromEscale, type Bundle, type Escale } from "../data/bundleSchema";
import { evaluateHarbor } from "../domain/harborEvaluator";

export const options = {
  record: ["primary", "alternate", "none"],
  distance: ["original", "zero", "review_below", "review", "block", "block_above"],
  zone: ["original", "match", "different", "unknown"],
  age: ["original", "today", "review_before", "review", "block", "expired", "future", "invalid"],
  validation: ["original", "yes", "no"],
} as const;
export type Field = keyof typeof options;
export type Language = "en" | "fr";
export type Changes = { [F in Field]: (typeof options)[F][number] };
export const defaults: Changes = {
  record: "primary", distance: "original", zone: "original", age: "original", validation: "original",
};
export interface Exercise {
  id: string;
  group: string;
  title: Record<Language, string>;
  brief: Record<Language, string>;
  changes: Partial<Changes>;
}

const words: Record<string, Record<Language,string>> = wordJson;
export const cases = casesJson as Exercise[];
export const text = (language: Language, key: string) => words[key.toLowerCase()]?.[language] ?? key;
export const fields = Object.keys(options) as Field[];

function extraction(reference: string, age: number) {
  const utc = new Date(reference + "T00:00:00Z");
  utc.setUTCDate(utc.getUTCDate() - age);
  return utc.toISOString().slice(0, 10) + "T00:00:00Z";
}

export function experiment(bundle: Bundle, port: Escale, changes: Changes) {
  const chart = evaluateHarbor(inputFromEscale(bundle, port));
  const record = changes.record === "none" ? null
    : changes.record === "alternate" ? port.hidden_records[0] ?? null
    : port.primary_record;
  const input = inputFromEscale(bundle, { ...port, primary_record: record });
  const rules = bundle.thresholds;
  const gap = {
    original: undefined,
    zero: 0,
    review_below: Math.max(0, rules.review_gap_km - 0.01),
    review: rules.review_gap_km,
    block: rules.block_gap_km,
    block_above: rules.block_gap_km + 0.01,
  }[changes.distance];
  if (gap !== undefined) input.gap_km = gap;
  const age = {
    original: undefined, invalid: undefined, today: 0, future: -1,
    review_before: Math.ceil(rules.review_age_days) - 1,
    review: Math.ceil(rules.review_age_days),
    block: Math.floor(rules.block_age_days),
    expired: Math.floor(rules.block_age_days) + 1,
  }[changes.age];
  if (input.primary_record) {
    if (age !== undefined) input.primary_record.extracted_at = extraction(bundle.reference_date, age);
    if (changes.age === "invalid") input.primary_record.extracted_at = "";
    if (changes.validation !== "original") input.primary_record.validated = changes.validation === "yes";
  }
  if (changes.zone === "match") input.stop_zone_mrgid = record?.mrgid ?? null;
  if (changes.zone === "different") input.stop_zone_mrgid = record?.mrgid === 1 ? 2 : 1;
  if (changes.zone === "unknown") input.stop_zone_mrgid = null;
  const result = evaluateHarbor(input);
  return {
    chart, result, input, record,
    added: result.reasons.filter(r => !chart.reasons.includes(r)),
    cleared: chart.reasons.filter(r => !result.reasons.includes(r)),
    retained: result.reasons.filter(r => chart.reasons.includes(r)),
  };
}

export type LabResult = ReturnType<typeof experiment>;
