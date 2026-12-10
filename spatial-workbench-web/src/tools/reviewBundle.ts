import { readFileSync } from "node:fs";
import { compareBundles, formatChanges, readSnapshot } from "./bundleChanges.ts";

const usage = "yarn review:bundle <previous.json> <candidate.json> [--json] [--fail-on-new-flags]";

function load(path: string) {
  try {
    return readSnapshot(readFileSync(path, "utf8"));
  } catch (error) {
    throw new Error(`${path}: ${error instanceof Error ? error.message : String(error)}`);
  }
}

function main(args: string[]) {
  if (args.includes("--help")) {
    console.log(usage);
    return 0;
  }
  const paths = args.filter((arg) => !arg.startsWith("--"));
  if (paths.length !== 2 || args.some((arg) =>
    arg.startsWith("--") && arg !== "--json" && arg !== "--fail-on-new-flags")) {
    throw new Error(usage);
  }
  const report = compareBundles(load(paths[0]), load(paths[1]));
  console.log(args.includes("--json") ? JSON.stringify(report, null, 2) : formatChanges(report));
  return args.includes("--fail-on-new-flags") && report.newFlags > 0 ? 2 : 0;
}

try {
  process.exitCode = main(process.argv.slice(2));
} catch (error) {
  console.error(error instanceof Error ? error.message : String(error));
  process.exitCode = 1;
}
