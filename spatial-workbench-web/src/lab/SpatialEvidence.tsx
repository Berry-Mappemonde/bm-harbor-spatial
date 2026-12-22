import { useState } from "react";
import type { Escale, OfficialRecord } from "../data/bundleSchema";
import { haversineKm } from "../domain/harborEvaluator";
import { text, type Language } from "./experiment";

export function relativePosition(port: Escale, record: OfficialRecord) {
  const distance = haversineKm(port.route_stop, record);
  if (distance < 1e-6) return { distance, bearing:null, east:0, north:0 };
  const rad = Math.PI/180;
  const a = port.route_stop.lat*rad, b = record.lat*rad;
  const delta = (record.lon-port.route_stop.lon)*rad;
  const angle = Math.atan2(Math.sin(delta)*Math.cos(b),
    Math.cos(a)*Math.sin(b)-Math.sin(a)*Math.cos(b)*Math.cos(delta));
  return { distance, bearing:(angle/rad+360)%360, east:distance*Math.sin(angle), north:distance*Math.cos(angle) };
}

export function SpatialEvidence({port, language}:{port:Escale;language:Language}) {
  const t=(key:string)=>text(language,key);
  const all=[port.primary_record,...port.hidden_records].filter((r):r is OfficialRecord=>r!==null);
  const [index,setIndex]=useState(0);
  const selected=all[index];
  if (!selected) return <p>{t("missingrec")}</p>;
  const positions=all.map(r=>relativePosition(port,r));
  const max=Math.max(0.05,...positions.map(p=>p.distance));
  const citations=new Map<string,number>();
  for (const record of all) for (const url of new Set(record.source_urls)) citations.set(url,(citations.get(url)??0)+1);
  const p=positions[index];
  const format=(v:number)=>v.toLocaleString(language,{maximumFractionDigits:3})+" km";
  return <div className="space-y-2">
    <svg viewBox="0 0 320 144" className="w-full rounded-md bg-slate-950" role="img" aria-label={t("plane")}>
      <title>{t("plane")} · {port.name}</title>
      <path d="M8 72h304M160 4v136" stroke="#334155"/>
      <text x="167" y="16" fill="#cbd5e1" fontSize="12">N</text>
      {positions.map((v,i)=>{
        const x=160+62*v.east/max, y=72-62*v.north/max;
        return <g key={all[i].id} stroke={i===index?"#fbbf24":"#94a3b8"} fill="none">
          <line x1="160" y1="72" x2={x} y2={y}/>
          <rect x={x-4} y={y-4} width="8" height="8" strokeWidth="2"/>
        </g>;
      })}
      <circle cx="160" cy="72" r="3" fill="#7dd3fc"/>
    </svg>
    <p className="text-xs">● {t("stop")}　□ {t("displayed")}</p>
    <label>{t("displayed")} <select value={index} className="bg-m-raised p-1" onChange={e=>setIndex(+e.target.value)}>
      {all.map((r,i)=><option key={r.id} value={i}>{t(r===port.primary_record?"primary":"hidden")} · {r.name}</option>)}
    </select></label>
    <dl className="grid grid-cols-2 gap-1 rounded bg-m-raised p-2 text-sm">
      <dt>{t("separation")}</dt><dd>{format(p.distance)}</dd>
      <dt>{t("bearing")}</dt><dd>{p.bearing===null?"—":Math.round(p.bearing)+"°"}</dd>
      <dt>{t("east")}</dt><dd>{format(p.east)}</dd>
      <dt>{t("north")}</dt><dd>{format(p.north)}</dd>
      <dt>{t("zones")}</dt><dd>{port.stop_zone?.mrgid??"—"} / {selected.mrgid}</dd>
      <dt>{t("unique")}</dt><dd>{citations.size}</dd>
    </dl>
    {[...citations].filter(([,count])=>count>1).map(([url,count])=><p className="break-all text-xs" key={url}>
      {t("sourcesoverlap")} · {count} · {url}
    </p>)}
  </div>;
}
