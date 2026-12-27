"""Compare every reported transition with the exported frame table. No visual claims."""
import argparse
import csv
import hashlib
import json
from pathlib import Path

from verify_execution_report import verify

ROOT = Path(__file__).resolve().parents[1]


def expected(row, estimate, mapping, build=18):
    steps = row["steps"].split(";")
    if row["id"] == "universal_special_lr":
        steps += ["0,5,B+LEFT", "0,2,B"]
        if row.get("guardian") == "ROU" and build >= 17:
            steps = [s.replace("0,5,B+", "0,3,B+") for s in steps]
            if build >= 18:
                steps += ["0,6,", "0,3,B", "0,5,B+RIGHT", "0,1,B", "0,5,B+LEFT", "0,1,B"]
    flip = {"LEFT": "RIGHT", "RIGHT": "LEFT"} if estimate == "LEFT" and row["relative"] == "true" else {}
    events, active, frame = [], set(), 0

    def transition(keys):
        time = round(frame * 1_000_000_000 / 60)
        for action, changed in (("UP", active - keys), ("DOWN", keys - active)):
            events.extend((time, action, mapping[key]) for key in changed)
        active.clear()
        active.update(keys)

    for step in steps:
        delay, duration, buttons = step.split(",")
        if int(delay):
            transition(set())
            frame += int(delay)
        transition({flip.get(key, key) for key in buttons.split("+") if key})
        frame += int(duration)
    transition(set())
    return sorted(events)


def audit(folder, catalog, require_full=True, retries=()):
    with catalog.open(encoding="utf8") as source:
        recipes = {(row["guardian"], row["id"]): row for row in csv.DictReader(source, delimiter="\t")}
    runs = [(directory, json.loads((directory / "results.json").read_text(encoding="utf8")))
            for directory in [folder, *retries]]
    rows = [(directory, row) for directory, batch in runs for row in batch]
    ids, tested, errors, builds, sessions = set(), set(), {}, set(), set()
    worst = 0
    for folder, row in rows:
        name = row["name"]
        if Path(name).name != name:
            raise ValueError("invalid filename")
        r = json.loads((folder / (name + ".json")).read_text(encoding="utf8"))
        issues = verify(r) + row["errors"]
        identity = r["sessionId"], r["requestId"]
        if identity in ids:
            issues.append("duplicate request")
        ids.add(identity)
        sessions.add(r["sessionId"])
        builds.add(r["appBuildCode"])
        hero = row["fixture"]["guardian"]
        move = name.split("-", 2)[2]
        estimate = row["estimate"]
        recipe = recipes[hero, move]
        if (r.get("profileId"), r.get("guardian"), r.get("actionId"), r.get("facing"), r.get("followInput"),
            r.get("adaptiveHorizontal"), r.get("fps")) != (
                "mame:grdians", hero, move, estimate, True, move == "universal_special_lr", 60):
            issues.append("wrong profile, move, timing or facing")
        if row["sha256"] != hashlib.sha256((folder / (name + ".png")).read_bytes()).hexdigest():
            issues.append("frame changed")
        trace = [(e["scheduledNanos"], e["action"], e["keyCode"]) for e in r.get("events", [])]
        if not trace or not r.get("keyMap") or sorted(trace) != expected(recipe, estimate, r["keyMap"], r["appBuildCode"]):
            issues.append("recipe differs from trace")
        if issues:
            if not trace and r.get("outcome") not in ("COMPLETED_INPUT", None):
                issues = ["no injection trace: " + r["outcome"]] + [x for x in issues if x == "frame changed"]
            errors[folder.name + "/" + name] = list(dict.fromkeys(issues))
        else:
            tested.add((hero, move))
        worst = max(worst, r.get("maxLatenessNanos", 0))
    missing = sorted(set(recipes) - tested) if require_full else []
    return dict(schemaVersion=1, builds=sorted(builds), sessions=len(sessions), reports=len(rows),
                verifiedInputMappings=len(tested), gameResult="UNVERIFIED", errors=errors, missing=missing,
                maxLatenessNanos=worst, catalogSha256=hashlib.sha256(catalog.read_bytes()).hexdigest(),
                scope="all" if require_full else "sample",
                inputPassed=bool(rows) and len(sessions) == 1 and len(builds) == 1 and not errors and not missing,
                counts={hero: sum(h == hero for h, _ in tested) for hero in sorted({h for h, _ in recipes})})


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path)
    parser.add_argument("--catalog", type=Path, default=ROOT / "core/build/guardian-catalog.tsv")
    parser.add_argument("--retry", type=Path, action="append", default=[], help="include follow-up reports without hiding original failures")
    parser.add_argument("--sample", action="store_true")
    args = parser.parse_args()
    result = audit(args.folder, args.catalog, not args.sample, args.retry)
    print(json.dumps(result, indent=2))
    raise SystemExit(0 if result["inputPassed"] else 1)
