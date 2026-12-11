"""Trace a citation across primary and hidden Harbor records, entirely offline."""
import argparse
import json
from collections import defaultdict
from pathlib import Path
from urllib.parse import urlsplit, urlunsplit

from source_register import DEFAULT, register, source_info


def citation_key(raw):
    """Ignore URL fragments and host case. Keep scheme, path and query intact."""
    _, issue = source_info(raw)
    if issue:
        return None
    parts = urlsplit(raw)
    return urlunsplit((parts.scheme.lower(), parts.netloc.lower(), parts.path, parts.query, ""))


def record_key(row):
    return row["port"], row["role"], row["record_id"]


def inventory(rows):
    sources = defaultdict(list)
    records = defaultdict(list)
    for row in rows:
        records[record_key(row)].append(row)
        key = citation_key(row["source_url"])
        if key:
            sources[key].append(row)
    return sources, records


def audit(rows):
    sources, records = inventory(rows)
    findings = []
    for identity, citations in records.items():
        usable = {citation_key(r["source_url"]) for r in citations} - {None}
        if not usable:
            findings.append(dict(kind="uncited", port=identity[0], role=identity[1],
                                 record_id=identity[2], record=citations[0]["record"]))
    shared = []
    for url, citations in sorted(sources.items()):
        identities = sorted({record_key(row) for row in citations})
        if len(identities) < 2:
            continue
        shared.append(dict(url=url, records=[dict(port=p, role=role, record_id=i) for p, role, i in identities]))
    domains = defaultdict(set)
    for url, citations in sources.items():
        domains[citations[0]["domain"]].add(url)
    return dict(records=len(records), citations=len(sources), shared=shared, uncited=findings,
                domains={d: len(urls) for d, urls in sorted(domains.items())})


def trace(rows, url):
    key = citation_key(url)
    if not key:
        raise ValueError("Choose a complete HTTP or HTTPS citation URL")
    return [row for row in rows if citation_key(row["source_url"]) == key]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("bundle", nargs="?", type=Path, default=DEFAULT)
    parser.add_argument("--trace", help="Show each record that cites this URL")
    parser.add_argument("--json", action="store_true")
    args = parser.parse_args()
    try:
        bundle = json.loads(args.bundle.read_text(encoding="utf-8"))
        rows = register(bundle)
        if args.trace:
            result = trace(rows, args.trace)
            if args.json:
                print(json.dumps(result, indent=2))
            else:
                print(f"{len(result)} matching citations")
                for row in result:
                    print(f"{row['port']} · {row['role']} · {row['record']} · {row['record_id']}")
            return
        result = audit(rows)
        if args.json:
            print(json.dumps(result, indent=2))
            return
        print(f"{result['records']} records cite {result['citations']} distinct URLs")
        for item in result["shared"]:
            print(item["url"])
            for record in item["records"]:
                print(f"  {record['port']} · {record['role']} · {record['record_id']}")
        for item in result["uncited"]:
            print(f"Missing citation: {item['port']} · {item['role']} · {item['record']}")
    except (ValueError, KeyError, OSError, TypeError) as error:
        parser.exit(1, f"Citation audit: {error}\n")


if __name__ == "__main__":
    main()
