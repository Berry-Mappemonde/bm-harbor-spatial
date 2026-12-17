# Review the bundled citations

From the repository root, generate a standalone register using Python 3. Open the HTML file in a browser.

```sh
python scripts/source_register.py --format html --output harbor-sources.html
```

Choose Ajaccio in the search field. Its primary and hidden records cite the same customs page. Each entry has its own record identifier, extraction date, validation state and role. Expand the details, add notes, and mark a citation reviewed. **Save review notes** downloads a JSON copy. **Open saved notes** restores progress in the same register. Annotations stay in memory until saved. Filters and notes operate locally.

## Look up sources from the command line

```sh
python scripts/citation_audit.py
python scripts/source_register.py --port marigot --format csv --output marigot.csv
python scripts/source_register.py --issues-only --format json
```

The audit groups records by cited URL. Pass `--trace URL` to look up a particular citation. Scheme, path and query are significant. Host capitalization and fragments are ignored for this lookup. Use `--role hidden` to inspect alternative records on their own. The age is measured from the extraction timestamp to the bundle reference date in UTC.

## Verification

Two reviewers can combine notes exported from the same register. A shared review mark requires both readers to have marked the citation. Differing comments carry the supplied reader names. Open the combined file in the original HTML register.

```sh
python scripts/reconcile_notes.py first.json second.json --labels Kesh Clément --output combined.json
```

```sh
python -m unittest discover -s scripts -p test_source_register.py
```
