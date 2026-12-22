import { cases } from "./experiment";
import type { Verdict } from "../domain/harborEvaluator";

export interface Attempt {
  tries: number;
  wins: number;
  last: Verdict;
  correct: boolean;
}
export interface Notebook {
  attempts: Record<string, Attempt>;
  inspected: string[];
}
const verdicts: Verdict[] = ["READY", "BLOCKED", "NEEDS_REVIEW"];
const empty = (): Notebook => ({ attempts: {}, inspected: [] });

export function readNotebook(key: string): Notebook {
  try {
    const raw = localStorage.getItem(key);
    if (!raw) return empty();
    const data = JSON.parse(raw);
    const notebook = empty();
    if (Array.isArray(data.inspected)) {
      notebook.inspected = data.inspected.filter((x: unknown) => typeof x === "string");
    }
    for (const item of cases) {
      const a = data.attempts?.[item.id];
      if (!a || !Number.isSafeInteger(a.tries) || a.tries < 1 ||
        !Number.isSafeInteger(a.wins) || a.wins < 0 || a.wins > a.tries ||
        typeof a.correct !== "boolean" || !verdicts.includes(a.last)) continue;
      notebook.attempts[item.id] = { tries:a.tries, wins:a.wins, last:a.last, correct:a.correct };
    }
    return notebook;
  } catch { return empty(); }
}

export function writeNotebook(key: string, notebook: Notebook) {
  try {
    localStorage.setItem(key, JSON.stringify(notebook));
    return true;
  } catch { return false; }
}

export function submit(book: Notebook, id: string, answer: Verdict, truth: Verdict): Notebook {
  const previous = book.attempts[id];
  return {
    ...book,
    attempts: {
      ...book.attempts,
      [id]: {
        tries: (previous?.tries ?? 0) + 1,
        wins: (previous?.wins ?? 0) + Number(answer === truth),
        last: answer,
        correct: answer === truth,
      },
    },
  };
}

export function inspect(book: Notebook, id: string): Notebook {
  return {
    ...book,
    inspected: book.inspected.includes(id)
      ? book.inspected.filter(item => item !== id)
      : [...book.inspected, id],
  };
}
