import { useState } from "react";
import { Assessment } from "./Assessment";
import { SpatialEvidence } from "./SpatialEvidence";
import { addPin, loadPins, writePins, SavedExperiments, type Pin } from "./SavedExperiments";
import type { Bundle, Escale } from "../data/bundleSchema";
import type { Verdict } from "../domain/harborEvaluator";
import { cases, defaults, experiment, fields, options, text, type Changes, type Exercise, type Language } from "./experiment";
import { inspect, readNotebook, submit, writeNotebook, type Notebook } from "./progress";

type Page = "home" | "records" | "cases" | "predict" | "result" | "edit" | "history" | "pins" | "map" | "assessment";
const button = "rounded-lg border border-m-line-strong bg-m-raised px-3 py-1.5 text-sm font-semibold focus-visible:outline-sky-300 hover:border-sky-300";
const list = "grid gap-2";
const groups = ["all", ...new Set(cases.map(c => c.group))];

function Fact({ label, value }: { label: string; value: string }) {
  return <div className="rounded-md bg-m-raised px-3 py-1.5">
    <dt className="text-xs font-semibold text-sky-200">{label}</dt>
    <dd className="break-words text-sm">{value}</dd>
  </div>;
}

interface Props {
  bundle: Bundle;
  port: Escale;
  close: () => void;
}

export function EvidenceLab({ bundle, port, close }: Props) {
  const key = ["harbor-lab-v1", bundle.bundle_version, bundle.reference_date, port.id].join("/");
  const [book, setBook] = useState(() => readNotebook(key));
  const [pins,setPins] = useState(()=>loadPins(key+"/pins"));
  const [pinMessage,setPinMessage]=useState("");
  const [pinsPending, setPinsPending] = useState(false);
  const [bookPending, setBookPending] = useState(false);
  function storePins(next: Pin[]) {
    setPins(next);
    const saved = writePins(key + "/pins", next);
    setPinsPending(!saved);
    setPinMessage("");
    return saved;
  }
  const [language, setLanguage] = useState<Language>("en");
  const [page, setPage] = useState<Page>("home");
  const [recordIndex, setRecordIndex] = useState(0);
  const [changes, setChanges] = useState<Changes>(defaults);
  const [exercise, setExercise] = useState<Exercise | null>(null);
  const [group, setGroup] = useState("all");
  const [missesOnly, setMissesOnly] = useState(false);
  const [answer, setAnswer] = useState<Verdict | null>(null);
  const [resetting, setResetting] = useState(false);
  const t = (key: string) => text(language, key);
  const lab = experiment(bundle, port, changes);
  const records = [port.primary_record, ...port.hidden_records];
  const record = records[recordIndex];
  const available = cases.filter(item => (group === "all" || item.group === group)
    && (!missesOnly || book.attempts[item.id]?.correct === false));
  const fmt = (value: number, precision = 0) => value.toLocaleString(language, {
    maximumFractionDigits: precision, minimumFractionDigits: precision,
  });
  const update = (next: Notebook) => {
    setBook(next);
    setBookPending(!writeNotebook(key, next));
  };
  const retrySave = () => {
    if (pinsPending && writePins(key + "/pins", pins)) {
      setPinsPending(false);
      if (page === "result" && pins.some(p => fields.every(f => p.changes[f] === changes[f]))) {
        setPinMessage("saved");
      }
    }
    if (bookPending) update(book);
  };
  const btn = (label: string, action: () => void) => <button type="button" className={button} onClick={action}>{label}</button>;
  const start = (item: Exercise) => {
    setPinMessage("");
    setExercise(item); setChanges({ ...defaults, ...item.changes }); setAnswer(null); setPage("predict");
  };
  const openEditor = () => { setPinMessage(""); setExercise(null); setAnswer(null); setPage("edit"); };
  const back = () => {
    setPinMessage("");
    setResetting(false);
    if (page === "home") close();
    else if (page === "result") setPage(exercise ? "cases" : "edit");
    else if (page === "predict") setPage("cases");
    else setPage("home");
  };
  return (
    <section data-testid="evidence-lab" className="spatial-panel flex h-[425px] flex-col gap-2 rounded-xl border border-m-line bg-m-panel px-4 py-3 text-left text-m-fg">
      <header className="flex items-center justify-between">
        <h2 className="text-lg font-bold">{port.name} · {t("launch")}</h2>
        <button type="button" className={button} aria-label="English / Français" onClick={() => setLanguage(language==="en"?"fr":"en")}>
          {language==="en"?"FR":"EN"}
        </button>
      </header>
      <div key={page} className="min-h-0 flex-1 overflow-y-auto pr-1" data-testid="lab-content">
        {page === "home" && <div className={list}>
          <dl><Fact label={t("chart")} value={t(lab.chart.verdict)}/></dl>
          {btn(t("inspect"),() => setPage("records"))}
          {btn(t("guided"),() => {setMissesOnly(false);setPage("cases");})}
          {btn(t("sandbox"),() => {setChanges(defaults);openEditor();})}
          {btn(t("history"),() => setPage("history"))}
          {btn(t("plane"),()=>setPage("map"))}
          {btn(t("pins")+" · "+pins.length,()=>setPage("pins"))}
          {btn(t("assessment"),()=>setPage("assessment"))}
        </div>}
        {page==="map" && <SpatialEvidence port={port} language={language}/>}
        {page==="assessment" && <Assessment port={port} bundle={bundle} book={book} language={language}
          record={(id,choice,truth)=>update(submit(book,id,choice,truth))}/>}
        {page==="pins" && <SavedExperiments pins={pins} setPins={storePins} bundle={bundle} port={port}
          language={language} open={c=>{setChanges(c);openEditor();}}/>}
        {page === "records" && <div className={list}>
          <div className="flex items-center justify-between">
            <strong>{recordIndex+1}/{records.length} · {t(recordIndex?"hidden":"primary")}</strong>
            {records.length>1 && btn(t("next"),()=>setRecordIndex((recordIndex+1)%records.length))}
          </div>
          {record ? <>
            <dl className={list}>
              <Fact label={record.name} value={record.id}/>
              <Fact label={t("validation")} value={t(record.validated?"yes":"no")}/>
              <Fact label={t("zone")} value={(record.zone?.geoname ?? "") + " · MRGID " + record.mrgid}/>
              <Fact label={t("coordinates")} value={fmt(record.lon,5)+" / "+fmt(record.lat,5)}/>
              <Fact label={t("extracted")} value={record.extracted_at}/>
              {record.hidden_reason && <Fact label={t("reason")} value={record.hidden_reason}/>}
              {record.source_urls.map(url=><Fact key={url} label={t("source")} value={url}/>)}
            </dl>
            {btn(t(book.inspected.includes(record.id)?"unmark":"mark"),()=>update(inspect(book,record.id)))}
          </>:<p>{t("missingrec")}</p>}
        </div>}
        {page === "cases" && <div className={list}>
          <label>{t("filter")} <select className={button} value={group} onChange={e=>setGroup(e.target.value)}>
            {groups.map(g=><option key={g} value={g}>{t(g)}</option>)}
          </select></label>
          {available.map(c=><button className={button+" text-left"} type="button" key={c.id} onClick={()=>start(c)}>
            {book.attempts[c.id]?.correct ? "✓ " : ""}{c.title[language]}
          </button>)}
          {!available.length && <p>{t("nomiss")}</p>}
        </div>}
        {page === "predict" && exercise && <div className={list}>
          <strong>{exercise.title[language]}</strong>
          <p>{exercise.brief[language]}</p>
          <p>{t("predict")}</p>
          {(["READY","NEEDS_REVIEW","BLOCKED"] as const).map(choice=><button key={choice} type="button" className={button}
            onClick={()=>{setAnswer(choice);update(submit(book,exercise.id,choice,lab.result.verdict));setPage("result");}}>
            {t(choice)}
          </button>)}
        </div>}
        {page === "edit" && <div className={list}>
          <p className="text-sm">{t("readonly")}</p>
          {fields.map(field=><label key={field} className="grid grid-cols-2 items-center gap-2 text-sm">
            <span>{t(field)}</span>
            <select className={button} value={changes[field]} onChange={e=>setChanges({...changes,[field]:e.target.value})}>
              {options[field].map(value=><option key={value} value={value}>{t(value)}</option>)}
            </select>
          </label>)}
          {btn(t("reveal"),()=>setPage("result"))}
          {btn(t("reset"),()=>setChanges(defaults))}
        </div>}
        {page === "result" && <div className={list} aria-live="polite">
          <p className="text-sm text-m-fg3">{t("exercisenotstatus")}</p>
          {answer && <strong>{t(answer===lab.result.verdict?"correct":"miss")}</strong>}
          <dl className={list}>
            {answer && <Fact label={t("your")} value={t(answer)}/>}
            <Fact label={t("chart")} value={t(lab.chart.verdict)}/>
            <Fact label={t("model")} value={t(lab.result.verdict)}/>
            {(["added","cleared","retained"] as const).map(k=><Fact key={k} label={t(k)} value={lab[k].map(t).join(" · ")||t("empty")}/>)}
            <Fact label={t("distance")} value={lab.result.gap_km===null?t("unavailable"):fmt(lab.result.gap_km,3)+" km"}/>
            <Fact label={t("age")} value={lab.result.age_days===null?t("unavailable"):fmt(lab.result.age_days)+" "+t("days")}/>
            <Fact label={t("limits")} value={bundle.thresholds.review_gap_km+" / "+bundle.thresholds.block_gap_km+" km · "+bundle.thresholds.review_age_days+" / "+bundle.thresholds.block_age_days+" "+t("days")}/>
          </dl>
          {btn(t("edit"),openEditor)}
          {btn(t("savecase"),()=>{
            const next=addPin(pins,changes);
            const exists=next.some(p=>fields.every(f=>p.changes[f]===changes[f]));
            if (!exists) setPinMessage("pinlimit");
            else if (storePins(next)) setPinMessage("saved");
          })}
          {pinMessage && <span role="status">{t(pinMessage)}</span>}
          {btn(t("pins"),()=>setPage("pins"))}
        </div>}
        {page === "history" && <div className={list}>
          <Fact label={t("attempts")} value={String(Object.values(book.attempts).reduce((n,a)=>n+a.tries,0))}/>
          <Fact label={t("solved")} value={Object.values(book.attempts).filter(a=>a.wins>0).length+" / "+cases.length}/>
          {btn(t("retrylist"),()=>{setMissesOnly(true);setGroup("all");setPage("cases");})}
          {btn(t(resetting?"confirm":"clear"),()=>{if(resetting)update({attempts:{},inspected:[]});setResetting(!resetting);})}
          {resetting && btn(t("cancel"),()=>setResetting(false))}
        </div>}
      </div>
      {(pinsPending || bookPending) && <div className="flex items-center gap-2 text-sm">
        <div role="status" className="flex-1 text-amber-200">
          {pinsPending && <p>{language === "fr" ? "Expériences non enregistrées." : "Experiments not saved."}</p>}
          {bookPending && <p>{language === "fr" ? "Progression non enregistrée." : "Progress not saved."}</p>}
          <p>{language === "fr" ? "Réessayez avant de quitter le labo." : "Retry before leaving the lab."}</p>
        </div>
        {btn(language === "fr" ? "Réessayer" : "Retry save", retrySave)}
      </div>}
      {btn(t("back"),back)}
    </section>
  );
}
