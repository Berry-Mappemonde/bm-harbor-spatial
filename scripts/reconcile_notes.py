"""Reconcile two source-register note files for the same exported register.

Review status is conservative: in a combined file a citation counts as reviewed
when both readers marked it. Differing comments retain their author labels.
"""
import argparse
import json
from pathlib import Path

SCHEMA = "harbor-citation-notes/1"


def load_notes(path):
    data = json.loads(path.read_text(encoding="utf-8"))
    if data.get("schema") != SCHEMA or not isinstance(data.get("bundle"), str):
        raise ValueError(f"{path.name}: unsupported notes format")
    notes = data.get("notes")
    if not isinstance(notes, dict):
        raise ValueError(f"{path.name}: missing annotations")
    for key, annotation in notes.items():
        identity = json.loads(key)
        if not isinstance(identity, list) or len(identity) != 4 or not all(isinstance(x, str) for x in identity):
            raise ValueError(f"{path.name}: invalid citation identity")
        if not isinstance(annotation, dict) or type(annotation.get("reviewed")) is not bool:
            raise ValueError(f"{path.name}: invalid review status")
        if not isinstance(annotation.get("text"), str):
            raise ValueError(f"{path.name}: invalid note")
    return data


def reconcile(left, right, labels):
    if left["bundle"] != right["bundle"]:
        raise ValueError("Review files belong to different source registers")
    combined = {}
    pending = []
    empty = {"reviewed": False, "text": ""}
    for key in sorted(set(left["notes"]) | set(right["notes"])):
        a = left["notes"].get(key, empty)
        b = right["notes"].get(key, empty)
        reviewed = a["reviewed"] and b["reviewed"]
        if a["text"] == b["text"]:
            text = a["text"]
        else:
            text = "\n\n".join(f"{label}: {item['text']}" for label, item in zip(labels, (a, b)) if item["text"])
        if not reviewed:
            pending.append(dict(citation=json.loads(key), pending=[label for label, item in zip(labels, (a, b))
                                                                   if not item["reviewed"]]))
        combined[key] = {"text": text, "reviewed": reviewed}
    return dict(schema=SCHEMA, bundle=left["bundle"], notes=combined), pending


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("left", type=Path)
    parser.add_argument("right", type=Path)
    parser.add_argument("--labels", nargs=2, default=["Reader A", "Reader B"])
    parser.add_argument("--output", type=Path, help="Save reconciled notes to open in the register")
    args = parser.parse_args()
    try:
        if args.output and args.output.resolve() in {args.left.resolve(), args.right.resolve()}:
            raise ValueError("Choose a fresh output path to preserve the original reviews")
        results, pending = reconcile(load_notes(args.left), load_notes(args.right), args.labels)
        print(f"{len(results['notes'])} annotated citations · {len(pending)} awaiting a second review")
        for item in pending:
            port, role, record, source = item["citation"]
            print(f"{port} · {role} · {record} · {source} · pending: {', '.join(item['pending'])}")
        if args.output:
            args.output.write_text(json.dumps(results, indent=2), encoding="utf-8")
    except (ValueError, OSError, TypeError, KeyError) as error:
        parser.exit(1, f"Reconcile notes: {error}\n")


if __name__ == "__main__":
    main()
