import { it, expect, describe, vi } from "vitest";
import { loadEmbeddedBundle } from "../data/loadBundle";
import { cases, defaults, experiment, fields, options, text } from "./experiment";
import { addPin, loadPins, writePins } from "./SavedExperiments";
import { makeDeck } from "./Assessment";
import { relativePosition } from "./SpatialEvidence";
import { submit, inspect, type Notebook } from "./progress";

const loaded=loadEmbeddedBundle();
if (!loaded.ok) throw Error(loaded.error);
const {bundle,evaluations}=loaded.data;
const ajaccio=bundle.escales.find(e=>e.id==="ajaccio")!;
const marigot=bundle.escales.find(e=>e.id==="marigot")!;
const blank:Notebook={inspected:[],attempts:{}};

describe("shared experiments",()=>{
  it("runs every translated case at both ports without altering a chart record",()=>{
    const raw=JSON.stringify(bundle);
    expect(new Set(cases.map(c=>c.id)).size).toBe(cases.length);
    for (const c of cases) {
      expect(c.brief.fr.length).toBeGreaterThan(12);
      for (const field of fields) {
        const value=c.changes[field]??defaults[field];
        expect(options[field]).toContain(value);
        expect(text("fr",value)).not.toBe(value);
      }
      for (const port of bundle.escales) {
        const result=experiment(bundle,port,{...defaults,...c.changes});
        expect(result.chart).toEqual(evaluations[port.id]);
        expect([...result.added,...result.retained].sort()).toEqual([...result.result.reasons].sort());
      }
    }
    expect(JSON.stringify(bundle)).toBe(raw);
  });
  it("examines the alternate on its own terms",()=>{
    const alternative=experiment(bundle,ajaccio,{...defaults,record:"alternate"});
    expect(alternative.record?.id).toBe(ajaccio.hidden_records[0].id);
    expect(alternative.result.reasons).toContain("NOT_VALIDATED");
    expect(experiment(bundle,marigot,{...defaults,record:"alternate"}).result.reasons).toEqual(["NO_OFFICIAL_RECORD"]);
  });
  it("evaluates the exact gap and both sides of the expiry boundary",()=>{
    const above=experiment(bundle,ajaccio,{...defaults,distance:"block_above"});
    expect(above.result.gap_km_display).toBe("5.0");
    expect(above.result.verdict).toBe("BLOCKED");
    expect(experiment(bundle,ajaccio,{...defaults,distance:"block"}).result.verdict).toBe("NEEDS_REVIEW");
    expect(experiment(bundle,ajaccio,{...defaults,age:"block"}).result.age_days).toBe(365);
    expect(experiment(bundle,ajaccio,{...defaults,age:"expired"}).result.age_days).toBe(366);
  });
  it("shows independent repairs at a spatially blocked stop",()=>{
    const first=experiment(bundle,marigot,{...defaults,distance:"zero"});
    expect(first.cleared).toEqual(["GAP_OVER_LIMIT"]);
    expect(first.retained).toEqual(["ZONE_MISMATCH"]);
    const both=experiment(bundle,marigot,{...defaults,distance:"zero",zone:"match"});
    expect(both.result.verdict).toBe("READY");
    expect(both.chart.verdict).toBe("BLOCKED");
  });
  it("keeps the distance and bearing map anchored to the route stop",()=>{
    const record=marigot.primary_record!;
    const p=relativePosition(marigot,record);
    expect(p.distance).toBeCloseTo(12.9,1);
    expect(Math.hypot(p.east,p.north)).toBeCloseTo(p.distance);
    expect(p.bearing).toBeGreaterThanOrEqual(0);
    expect(relativePosition(marigot,{...record,...marigot.route_stop}).bearing).toBe(null);
  });
});

describe("saved investigations",()=>{
  it("deduplicates complete input sets and keeps the first eight",()=>{
    let pins=addPin([],defaults);
    expect(addPin(pins,{...defaults})).toBe(pins);
    for (const age of options.age) pins=addPin(pins,{...defaults,age});
    expect(pins.length).toBe(8);
    expect(addPin(pins,{...defaults,zone:"different"})).toBe(pins);
  });
  it("tracks first and subsequent predictions independently of record inspection",()=>{
    const key=cases[0].id;
    const first=submit(blank,key,"BLOCKED","READY");
    const second=submit(first,key,"READY","READY");
    expect(second.attempts[key]).toEqual({tries:2,wins:1,last:"READY",correct:true});
    expect(inspect(inspect(second,"id"),"id")).toEqual(second);
    expect(blank.attempts).toEqual({});
  });
  it("selects a diverse assessment including a previously missed case",()=>{
    const key=cases.find(c=>c.group==="age")!.id;
    const book=submit(blank,key,"BLOCKED","READY");
    const deck=makeDeck(marigot,book,()=>0.4);
    expect(deck).toHaveLength(5);
    expect(new Set(deck.map(x=>x.id)).size).toBe(5);
    expect(new Set(deck.map(x=>x.group)).size).toBe(4);
    expect(deck.map(x=>x.id)).toContain(key);
    expect(deck.some(x=>x.changes.record==="alternate")).toBe(false);
  });
});

describe("saved experiments", () => {
  it("allows retry after quota errors, including when removing a pin", () => {
    const stored = new Map<string,string>();
    let reject = true;
    vi.stubGlobal("localStorage", {
      getItem: (key: string) => stored.get(key) ?? null,
      setItem(key: string, value: string) {
        if (reject) throw new Error("quota");
        stored.set(key, value);
      },
    });
    try {
      const pins = addPin([], defaults);
      expect(writePins("port-a", pins)).toBe(false);
      expect(loadPins("port-a")).toEqual([]);
      reject = false;
      expect(writePins("port-a", pins)).toBe(true);
      expect(loadPins("port-a")).toEqual(pins);
      expect(loadPins("port-b")).toEqual([]);
      reject = true;
      expect(writePins("port-a", [])).toBe(false);
      expect(loadPins("port-a")).toEqual(pins);
      reject = false;
      expect(writePins("port-a", [])).toBe(true);
      expect(loadPins("port-a")).toEqual([]);
    } finally {
      vi.unstubAllGlobals();
    }
  });
});
