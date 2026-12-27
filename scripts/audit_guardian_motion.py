"""Compare a two-move power trace with both single-move controls on the same save."""
import argparse
import csv
import hashlib
import json
from pathlib import Path
from guardian_power import read_power
from verify_execution_report import verify
from audit_guardian_catalog import ROOT, expected


def compare(pair, controls):
    if not pair or len(controls) != 2 or not all(controls):
        return "NO_CONTROL"
    if any(min(c) > 8.3 or min(c) < 7.3 for c in controls):
        return "CONDITIONAL_OR_UNCALIBRATED"
    if min(pair) <= min(map(min, controls)) - 1.3:
        return "EXTRA_SPEND"
    return "NO_CLEAR_SECOND_SPEND"


def collect(folder):
    rows = {}
    seen = set()
    sessions = set()
    with (ROOT / "profiles/guardians.tsv").open(encoding="utf8") as f:
        recipes = {(r["guardian"], r["id"]): r for r in csv.DictReader(f, delimiter="\t")}
    for file in sorted(folder.glob("*.json")):
        record = json.loads(file.read_text())
        values = []
        for i, digest in enumerate(record["hashes"]):
            image = folder / f"{file.stem}-{i}.png"
            if hashlib.sha256(image.read_bytes()).hexdigest() != digest:
                raise ValueError("changed frame " + str(image))
            try:
                values.append(read_power(image))
            except ValueError:
                values.append(None)
        reports = record["reports"]
        builds = {r.get("appBuildCode") for r in reports}
        if len(builds) != 1 or None in builds or not values or len(reports) != len(record["moves"]):
            raise ValueError("incomplete trial " + file.stem)
        build = builds.pop()
        errors = list(record["errors"])
        for r, move in zip(reports, record["moves"]):
            key = r["sessionId"], r["requestId"]
            if key in seen:
                raise ValueError("duplicate request " + file.stem)
            seen.add(key)
            sessions.add(r["sessionId"])
            if len(sessions) > 1:
                raise ValueError("mixed app sessions")
            errors.extend(verify(r))
            hero = record["fixture"]["guardian"]
            if (r.get("guardian"), r.get("actionId"), r.get("facing"), r.get("followInput")) != (
                    hero, move, record["estimate"], True):
                errors.append("unexpected reported action")
            if not record.get("superFrames") and r.get("keyMap"):
                trace = sorted((e["scheduledNanos"], e["action"], e["keyCode"]) for e in r["events"])
                if trace != expected(recipes[hero, move], record["estimate"], r["keyMap"], build):
                    errors.append("trace mismatch")
        rows[file.stem] = dict(build=build, guardian=record["fixture"]["guardian"],
                               fixture=record["fixture"]["sha256"], estimate=record["estimate"],
                               moves=record["moves"], power=values, inputErrors=sorted(set(errors)),
                               frameSet=hashlib.sha256("".join(record["hashes"]).encode()).hexdigest(),
                               visualIssues=(
                                   (["HUD_MISSING"] if None in values else []) +
                                   (["LOW_FRAME_VARIETY"] if len(set(record["hashes"])) * 2 < len(record["hashes"]) else [])
                               ), gameResult="UNREVIEWED")
        if not errors and len(reports) == 2:
            rows[file.stem]["startGapMs"] = round((reports[1]["startedNanos"] - reports[0]["startedNanos"]) / 1e6, 1)
    for name, row in rows.items():
        if len(row["moves"]) == 2:
            slot, trial, case, *setup = name.split("-")
            suffix = "".join("-" + part for part in setup)
            controls = [rows.get(f"{slot}-{trial}-{key}{suffix}") for key in case.split("+")]
            if row["inputErrors"] or row["visualIssues"] or any(not c or c["inputErrors"] or c["visualIssues"] or c["moves"] != [move] or
                    any(c[k] != row[k] for k in ("guardian", "build", "fixture", "estimate"))
                    for c, move in zip(controls, row["moves"])):
                row["comparison"] = "NO_CONTROL"
            else:
                row["comparison"] = compare(row["power"], [c["power"] for c in controls])
    if not rows:
        raise ValueError("empty folder")
    return rows


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path)
    parser.add_argument("out", type=Path)
    args = parser.parse_args()
    data = collect(args.folder)
    args.out.write_text(json.dumps(data, indent=2) + "\n")
    for key, row in data.items():
        if "comparison" in row:
            print(key, row["comparison"])
        if row["inputErrors"] or row["visualIssues"]:
            print(key, row["inputErrors"], row["visualIssues"])
    raise SystemExit(int(any(r["inputErrors"] or r["visualIssues"] for r in data.values())))
