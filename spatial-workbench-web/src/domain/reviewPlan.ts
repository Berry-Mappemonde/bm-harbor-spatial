import { evaluateHarbor, type Evaluation, type EvaluatorInput } from "./harborEvaluator";

export type ReviewCheck = "record" | "date" | "zone" | "position" | "validation" | "source";
export type ReviewMarks = Readonly<Partial<Record<string, readonly ReviewCheck[]>>>;

export interface AgeEvent {
  kind: "review" | "expiry";
  date: string;
  before: Evaluation;
  after: Evaluation;
}

function checksFor(result: Evaluation): ReviewCheck[] {
  const reasons = result.reasons;
  if (reasons.includes("NO_OFFICIAL_RECORD")) return ["record"];
  const checks: ReviewCheck[] = [];
  if (reasons.includes("SOURCE_DATE_INVALID")) checks.push("date");
  if (reasons.includes("ZONE_MISMATCH")) checks.push("zone");
  if (reasons.includes("GAP_OVER_LIMIT") || reasons.includes("GAP_REVIEW")) checks.push("position");
  if (reasons.includes("NOT_VALIDATED")) checks.push("validation");
  checks.push("source");
  return checks;
}

function plusDays(iso: string, days: number) {
  const date = new Date(iso + "T00:00:00Z");
  date.setUTCDate(date.getUTCDate() + days);
  return date.toISOString().slice(0, 10);
}

// Derive the source day from the evaluator's UTC age, including timestamps with a zone offset.
function ageEvents(input: EvaluatorInput, age: number): AgeEvent[] {
  const sourceDay = plusDays(input.reference_date, -age);
  const { review_age_days, block_age_days } = input.thresholds;
  const event = (kind: AgeEvent["kind"], days: number): AgeEvent => {
    const date = plusDays(sourceDay, days);
    return {
      kind, date,
      before: evaluateHarbor({ ...input, reference_date: plusDays(date, -1) }),
      after: evaluateHarbor({ ...input, reference_date: date }),
    };
  };
  return [
    event("review", Math.ceil(review_age_days)),
    event("expiry", Math.floor(block_age_days) + 1),
  ];
}

export function reviewPlan(input: EvaluatorInput, date: string) {
  const original = evaluateHarbor(input);
  const snapshot = { ...input, reference_date: date };
  const selected = evaluateHarbor(snapshot);
  const age = original.age_days;
  const record = input.primary_record;
  // Never infer an extraction day from a missing record or a future timestamp.
  const reliable = age !== null && age >= 0 && (selected.age_days ?? -1) >= 0;
  const events = reliable ? ageEvents(input, age) : [];
  const refreshed = reliable && record ? evaluateHarbor({
    ...snapshot,
    primary_record: { ...record, extracted_at: date + "T00:00:00Z" },
  }) : null;
  return {
    date, original, selected, events, refreshed,
    checks: checksFor(reliable ? selected : original),
    added: selected.reasons.filter((reason) => !original.reasons.includes(reason)),
    cleared: refreshed ? selected.reasons.filter((reason) => !refreshed.reasons.includes(reason)) : [],
  };
}

export type ReviewPlan = ReturnType<typeof reviewPlan>;

// Marks are ephemeral, never written to the record. A simulated date has its own checklist.
export function updateMarks(marks: ReviewMarks, key: string, check: ReviewCheck | null): ReviewMarks {
  const current = marks[key] ?? [];
  const next = { ...marks };
  if (check === null) {
    delete next[key];
  } else if (current.includes(check)) {
    next[key] = current.filter((item) => item !== check);
    if (!next[key]?.length) delete next[key];
  } else {
    next[key] = [...current, check];
  }
  return next;
}
