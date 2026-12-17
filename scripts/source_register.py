"""Build an offline source register from a Harbor bundle. Uses the Python standard library."""
import argparse
import csv
import io
import json
import sys
from collections import Counter
from datetime import date, datetime, timezone
from html import escape
from pathlib import Path
from urllib.parse import urlsplit

DEFAULT = Path(__file__).resolve().parents[1] / "shared/harbor_spatial_bundle.json"
FIELDS = ("port", "role", "record", "record_id", "validated", "hidden_reason",
          "extracted_at", "age_days", "domain", "source_url", "issue")


def source_info(url):
    if not isinstance(url, str) or not url.strip():
        return "", "Missing source URL"
    try:
        parts = urlsplit(url)
        if parts.scheme not in ("http", "https") or not parts.hostname or parts.username:
            return "", "Unsupported source URL"
        return parts.hostname.lower(), ""
    except ValueError:
        return "", "Malformed source URL"


def age_in_days(timestamp, reference):
    try:
        dt = datetime.fromisoformat(timestamp.replace("Z", "+00:00"))
        if dt.tzinfo is None:
            return None
        return (reference - dt.astimezone(timezone.utc).date()).days
    except (AttributeError, TypeError, ValueError, OverflowError):
        return None


def records(port):
    yield "primary", port.get("primary_record")
    for record in port["hidden_records"]:
        yield "hidden", record


def register(bundle):
    if bundle.get("schema") != "bm-harbor-spatial/bundle@1":
        raise ValueError("Unsupported Harbor bundle schema")
    reference = date.fromisoformat(bundle["reference_date"])
    rows = []
    for port in bundle["escales"]:
        for role, record in records(port):
            missing = record is None
            record = record or {}
            urls = record.get("source_urls") or []
            if not isinstance(urls, list) or any(not isinstance(u, str) for u in urls):
                raise ValueError(f"Invalid source URLs for {port['id']}")
            stamp = record.get("extracted_at", "")
            age = age_in_days(stamp, reference)
            for url in dict.fromkeys(urls or [""]):
                domain, issue = source_info(url)
                problems = [issue] if issue else []
                if missing:
                    problems = ["Missing primary record"]
                elif age is None or age < 0:
                    problems.append("Check extraction timestamp")
                rows.append(dict(port=port["id"], role=role, record=record.get("name", ""),
                                 record_id=record.get("id", ""), validated=record.get("validated"),
                                 hidden_reason=record.get("hidden_reason", ""), extracted_at=stamp,
                                 age_days=age, domain=domain, source_url=url, issue=", ".join(problems)))
    return rows


def csv_report(rows):
    output = io.StringIO(newline="")
    writer = csv.DictWriter(output, fieldnames=FIELDS)
    writer.writeheader()
    for row in rows:
        # Spreadsheet programs interpret these prefixes as formulas even inside quoted cells.
        writer.writerow({key: "'" + v if isinstance(v, str) and v.startswith(("=", "+", "-", "@", "\t", "\r"))
                         else v for key, v in row.items()})
    return output.getvalue()


def html_report(rows, bundle):
    import hashlib
    packet = dict(reference=bundle["reference_date"], rows=rows)
    packet["hash"] = hashlib.sha256(json.dumps(packet, sort_keys=True).encode()).hexdigest()
    payload = json.dumps(packet).replace("<", "\\u003c")
    view = Path(__file__).with_name("register_view.html").read_text(encoding="utf-8")
    return ('<!doctype html><html lang="en"><meta charset="utf-8">'
            '<meta name="viewport" content="width=device-width, initial-scale=1">'
            '<title>Harbor source register</title><main><h1>Harbor source register</h1>'
            + '<p>Reference ' + escape(bundle["reference_date"]) + '</p>'
            + '<p>' + escape(bundle["safety_banner"]) + '</p>'
            + view.replace("__PACKET__", payload) + '</main></html>')


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("bundle", nargs="?", type=Path, default=DEFAULT)
    parser.add_argument("--port", help="Only include this route stop ID")
    parser.add_argument("--role", choices=["primary", "hidden"])
    parser.add_argument("--issues-only", action="store_true")
    parser.add_argument("--format", choices=["text", "json", "csv", "html"], default="text")
    parser.add_argument("--output", type=Path)
    args = parser.parse_args(argv)
    try:
        bundle = json.loads(args.bundle.read_text(encoding="utf-8"))
        rows = register(bundle)
        if args.port and args.port not in {r["port"] for r in rows}:
            raise ValueError("Unknown route stop")
        rows = [r for r in rows if (not args.port or r["port"] == args.port)
                and (not args.role or r["role"] == args.role) and (not args.issues_only or r["issue"])]
        if args.format == "json":
            report = json.dumps(dict(reference_date=bundle["reference_date"], rows=rows), indent=2)
        elif args.format == "csv":
            report = csv_report(rows)
        elif args.format == "html":
            report = html_report(rows, bundle)
        else:
            counts = Counter(r["role"] for r in rows)
            report = '\n'.join([f'{bundle["reference_date"]} · {counts["primary"]} primary citations · {counts["hidden"]} hidden citations',
                                *(f'{r["port"]} [{r["role"]}] {r["record"]} | {r["source_url"]} {r["issue"]}' for r in rows)])
        if args.output:
            if args.output.resolve() == args.bundle.resolve():
                raise ValueError("Choose an output file different from the input bundle")
            args.output.write_text(report, encoding="utf-8")
        else:
            print(report)
    except (OSError, ValueError, TypeError, KeyError) as error:
        parser.exit(1, f"Source register: {error}\n")


if __name__ == "__main__":
    main()
