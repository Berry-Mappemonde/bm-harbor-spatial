import { useState } from "react";
import type { Bundle, Escale } from "../data/bundleSchema";
import { defaults, experiment, fields, options, text, type Changes, type Language } from "./experiment";

export interface Pin {
  serial:number;
  changes:Changes;
}
function valid(value:unknown):value is Pin {
  if (!value || typeof value!=="object") return false;
  const p=value as Pin;
  return Number.isSafeInteger(p.serial) && p.serial>0 && !!p.changes &&
    fields.every(f=>(options[f] as readonly string[]).includes(p.changes[f]));
}
export function loadPins(key:string):Pin[] {
  try {
    const value:unknown=JSON.parse(localStorage.getItem(key)??"[]");
    return Array.isArray(value)?value.filter(valid).slice(0,8):[];
  } catch { return []; }
}
export function writePins(key: string, pins: Pin[]): boolean {
  try {
    localStorage.setItem(key, JSON.stringify(pins));
    return true;
  } catch {
    return false;
  }
}

export function addPin(pins:Pin[], changes:Changes):Pin[] {
  if (pins.some(p=>fields.every(f=>p.changes[f]===changes[f]))) return pins;
  if (pins.length>=8) return pins;
  return [...pins,{serial:1+Math.max(0,...pins.map(p=>p.serial)),changes:{...defaults,...changes}}];
}

export function SavedExperiments({pins,setPins,bundle,port,language,open}:{
  pins:Pin[];setPins:(pins:Pin[])=>void;bundle:Bundle;port:Escale;
  language:Language;open:(c:Changes)=>void;
}) {
  const [first,setFirst]=useState(0);
  const [second,setSecond]=useState(1);
  const [compare,setCompare]=useState(false);
  const t=(key:string)=>text(language,key);
  if (!pins.length) return <p>{t("pinhelp")}</p>;
  const a=pins[Math.min(first,pins.length-1)], b=pins[Math.min(second,pins.length-1)];
  const resultA=experiment(bundle,port,a.changes).result;
  const resultB=experiment(bundle,port,b.changes).result;
  const style="rounded-md border border-m-line-strong bg-m-raised px-2 py-1.5 text-sm";
  const choose=(label:string,index:number,set:(value:number)=>void)=><label className="flex items-center justify-between">
    {label}<select className={style} value={Math.min(index,pins.length-1)} onChange={e=>set(+e.target.value)}>
      {pins.map((p,i)=><option key={p.serial} value={i}>#{p.serial}</option>)}
    </select>
  </label>;
  const changes=fields.filter(f=>a.changes[f]!==b.changes[f]);
  return <div className="grid gap-2">
    {choose(t("left"),first,setFirst)}
    {pins.length>1 && choose(t("right"),second,setSecond)}
    {pins.length>1 && <button className={style} onClick={()=>setCompare(!compare)}>
      {compare?t("details"):t("diff")}
    </button>}
    {compare && pins.length>1 ? <>
      <strong>#{a.serial} {t(resultA.verdict)} → #{b.serial} {t(resultB.verdict)}</strong>
      {changes.length===0 && <span>{t("identical")}</span>}
      {changes.map(f=><div key={f}>{t(f)} · {t(a.changes[f])} → {t(b.changes[f])}</div>)}
      <p>{t("added")} · {resultB.reasons.filter(r=>!resultA.reasons.includes(r)).map(t).join(", ")||t("empty")}</p>
      <p>{t("cleared")} · {resultA.reasons.filter(r=>!resultB.reasons.includes(r)).map(t).join(", ")||t("empty")}</p>
    </>:<>
      {fields.map(f=><div key={f}>{t(f)} · {t(a.changes[f])}</div>)}
      <button className={style} onClick={()=>open(a.changes)}>{t("load")}</button>
      <button className={style} onClick={()=>setPins(pins.filter(p=>p.serial!==a.serial))}>{t("remove")}</button>
    </>}
  </div>;
}
