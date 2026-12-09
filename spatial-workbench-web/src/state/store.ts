import { create } from "zustand";
import type { LoadedData } from "../data/loadBundle";
import { updateMarks, type ReviewCheck, type ReviewMarks } from "../domain/reviewPlan";

/** `side` = overview pushed to the left while a right-hand drawer (steps 4 and 5) is open. */
export type Target = { kind: "overview"; side?: boolean } | { kind: "harbour"; id: string };

export const STEP_COUNT = 5;
const STEP_ESCALE: Record<number, string> = { 1: "ajaccio", 2: "marigot" };
const ESCALE_STEP: Record<string, number> = { ajaccio: 1, marigot: 2 };

const targetFor = (step: number): Target =>
  STEP_ESCALE[step] ? { kind: "harbour", id: STEP_ESCALE[step] } : { kind: "overview", side: step >= 4 };

export const sameTarget = (a: Target | null, b: Target | null) =>
  !!a && !!b && a.kind === b.kind && (a.kind === "overview" || (b.kind === "harbour" && a.id === b.id));

interface State {
  reviewMarks: ReviewMarks;
  markReview: (key: string, check: ReviewCheck | null) => void;
  data: LoadedData | null;
  launchHash: string | null;
  step: number;
  entered: boolean;
  target: Target;
  settled: Target | null;
  lastZoomMs: number | null;
  hovered: string | null;
  setData: (d: LoadedData) => void;
  setLaunchHash: (h: string) => void;
  goStep: (n: number) => void;
  next: () => void;
  back: () => void;
  select: (id: string) => void;
  backToOverview: () => void;
  setHovered: (id: string | null) => void;
  setSettled: (t: Target | null, ms?: number) => void;
}

export const useStore = create<State>((set, get) => ({
  reviewMarks: {},
  markReview: (key, check) => set((s) => ({ reviewMarks: updateMarks(s.reviewMarks, key, check) })),
  data: null,
  launchHash: null,
  step: 1,
  entered: false,
  target: { kind: "overview" },
  settled: null,
  lastZoomMs: null,
  hovered: null,
  setData: (data) => set({ data, reviewMarks: {} }),
  setLaunchHash: (launchHash) => set({ launchHash }),
  goStep: (n) => {
    const step = Math.min(STEP_COUNT, Math.max(1, n));
    set({ step, entered: true, target: targetFor(step), hovered: null });
  },
  next: () => {
    const { entered, step, goStep } = get();
    goStep(entered ? step + 1 : step);
  },
  back: () => get().goStep(get().step - 1),
  select: (id) => set({ step: ESCALE_STEP[id] ?? get().step, entered: true, target: { kind: "harbour", id }, hovered: null }),
  backToOverview: () => set({ step: 3, entered: true, target: { kind: "overview" }, hovered: null }),
  setHovered: (hovered) => set({ hovered }),
  setSettled: (settled, ms) => set(ms === undefined ? { settled } : { settled, lastZoomMs: Math.round(ms) }),
}));
