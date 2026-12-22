import { useState } from "react";
import type { Bundle, Escale } from "../data/bundleSchema";
import type { Verdict } from "../domain/harborEvaluator";
import { cases, defaults, experiment, text, type Exercise, type Language } from "./experiment";
import type { Notebook } from "./progress";

export function makeDeck(port: Escale, book: Notebook, random = Math.random): Exercise[] {
  const pool = cases.filter(c => port.hidden_records.length || c.changes.record !== "alternate");
  for (let i = pool.length - 1; i > 0; i--) {
    const j = Math.floor(random() * (i+1));
    [pool[i],pool[j]] = [pool[j],pool[i]];
  }
  pool.sort((a,b)=>Number(book.attempts[b.id]?.correct===false)-Number(book.attempts[a.id]?.correct===false));
  const selected: Exercise[] = [];
  const groups = new Set<string>();
  for (const item of pool) {
    if (!groups.has(item.group)) {
      selected.push(item);
      groups.add(item.group);
    }
  }
  return [...selected,...pool.filter(item=>!selected.includes(item))].slice(0,5);
}

interface Answer { exercise:Exercise; answer:Verdict; truth:Verdict }
export function Assessment({port,bundle,book,language,record}:{
  port:Escale;bundle:Bundle;book:Notebook;language:Language;
  record:(id:string,choice:Verdict,truth:Verdict)=>void;
}) {
  const [deck,setDeck]=useState<Exercise[]>([]);
  const [index,setIndex]=useState(0);
  const [answers,setAnswers]=useState<Answer[]>([]);
  const [inspect,setInspect]=useState<Answer|null>(null);
  const t=(key:string)=>text(language,key);
  const style="rounded-lg border border-m-line-strong bg-m-raised px-3 py-2 text-sm font-semibold hover:border-sky-300";
  function begin() {
    setDeck(makeDeck(port,book));
    setIndex(0);
    setAnswers([]);
    setInspect(null);
  }
  if (!deck.length) return <div className="grid gap-2">
    <p>{t("assessmenthelp")}</p><button className={style} onClick={begin}>{t("startassessment")}</button>
  </div>;
  if (index===deck.length) {
    return <div className="grid gap-2">
      <h3>{t("scorelabel")} · {answers.filter(a=>a.answer===a.truth).length}/{deck.length}</h3>
      {[...new Set(deck.map(c=>c.group))].map(group=>{
        const items=answers.filter(a=>a.exercise.group===group);
        return <p key={group}>{t(group)} · {items.filter(a=>a.truth===a.answer).length}/{items.length}</p>;
      })}
      {answers.filter(a=>a.truth!==a.answer).map(a=><button key={a.exercise.id} className={style} onClick={()=>setInspect(a)}>
        {t("missed")} · {a.exercise.title[language]}
      </button>)}
      {inspect && <section aria-live="polite">
        <p className="text-sm text-m-fg3">{t("exercisenotstatus")}</p>
        <p>{t("your")} · {t(inspect.answer)}</p>
        <p>{t("model")} · {t(inspect.truth)}</p>
        <p>{experiment(bundle,port,{...defaults,...inspect.exercise.changes}).result.reasons.map(t).join(" · ")||t("empty")}</p>
      </section>}
      <button className={style} onClick={begin}>{t("repeat")}</button>
    </div>;
  }
  const item=deck[index];
  const result=experiment(bundle,port,{...defaults,...item.changes}).result;
  const response=answers[index];
  return <div className="grid gap-2">
    <p>{t("question")} {index+1}/{deck.length} · {t(item.group)}</p>
    <h3>{item.title[language]}</h3>
    <p>{item.brief[language]}</p>
    {response ? <>
      <p className="text-sm text-m-fg3">{t("exercisenotstatus")}</p>
      <strong>{t(response.answer===response.truth?"correct":"miss")}</strong>
      <p>{t("model")} · {t(result.verdict)}</p>
      <p>{result.reasons.map(t).join(" · ")||t("empty")}</p>
      <button className={style} onClick={()=>setIndex(index+1)}>{t(index===deck.length-1?"finish":"continue")}</button>
    </>: (["READY","NEEDS_REVIEW","BLOCKED"] as const).map(answer=>
      <button key={answer} className={style} onClick={()=>{
        if (answers.length!==index) return;
        setAnswers([...answers,{exercise:item,answer,truth:result.verdict}]);
        record(item.id,answer,result.verdict);
      }}>{t(answer)}</button>)}
  </div>;
}
