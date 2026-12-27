"""Audit one facing of the Guardians single-move baseline after independent review."""
import argparse
import hashlib
import json
from pathlib import Path

from replay_guardians import ACTIONS
from verify_execution_report import verify, verify_environment


def read(path):
    return json.loads(path.read_text(encoding="utf-8-sig"))


def check_move(report, trigger, facing):
    # Validate order against the intended move, independently from the app's mirror flag.
    if trigger == "L1":
        first, second = ("RIGHT", "LEFT") if facing == "LEFT" else ("LEFT", "RIGHT")
    else:
        first, second = "DOWN", "UP"
    mapping = report["keyMap"]
    if len({mapping["B"], mapping[first], mapping[second]}) != 3:
        return False
    expected = [(direction, mapping[button]) for direction, button in (
        ("DOWN", "B"), ("DOWN", first), ("UP", first),
        ("DOWN", second), ("UP", second), ("UP", "B"))]
    return [(event["action"], event["keyCode"]) for event in report["events"]] == expected


def prepare_review(folder):
    """Build an unverified checklist, never overwrite reviewer decisions."""
    summary = read(folder / "summary.json")
    if any(row["delayMs"] for row in summary["trials"]):
        raise ValueError("only single-action batches have one observation per image")
    observations = []
    for row in summary["trials"]:
        stem = f"{row['trial']:03}"
        report = read(folder / f"{stem}-1.json")
        observations.append(dict(schemaVersion=1, sessionId=report["sessionId"],
                                 requestId=report["requestId"], caseId=report["caseId"],
                                 frameSha256=row["frameSha256"], evidenceFile=f"{stem}.png",
                                 actualFacing="", preconditionsConfirmed=False,
                                 result="UNVERIFIED", observer="", notes=""))
    with (folder / "review.json").open("x", encoding="utf8") as output:
        json.dump(observations, output, indent=2)


def audit(folder):
    summary = read(folder / "summary.json")
    env = read(folder / "environment.json")
    review = read(folder / "review.json")
    required = read(Path(__file__).resolve().parents[1] / "acceptance/baseline-v1.json")["releaseGate"]
    count = required["singleMoveTrialsPerFacing"]
    facing, trigger = summary["facing"], summary["trigger"]
    cases = {"L1": "guardians-special-lr-idle", "R2": "guardians-special-du-idle"}
    if summary.get("oppositeControl"):
        raise ValueError("negative controls cannot be counted as confirmed single moves")
    if summary.get("autoEstimate") or summary.get("guardian", "ZELDIA") != "ZELDIA":
        raise ValueError("only fixed-mode Zeldia cases can use this baseline")
    if trigger not in cases or facing not in ("LEFT", "RIGHT"):
        raise ValueError("only fixed-facing LB/RT supported")
    if (env["saveStateChecksum"] != summary["sha256"] or env["actualFacing"] != facing
            or env["facingMode"] != facing or env["character"] != "Zeldia"):
        raise ValueError("fixture mismatch")
    if len(summary["trials"]) != count or len(review) != count:
        raise ValueError(f"expected {count} separate reviews and trials")
    ids, errors = set(), []
    for n, (row, obs) in enumerate(zip(summary["trials"], review), 1):
        report = read(folder / f"{n:03}-1.json")
        frame = (folder / f"{n:03}.png").read_bytes()
        if not frame.startswith(b"\x89PNG\r\n\x1a\n") or not frame.endswith(b"IEND\xaeB\x60\x82"):
            raise ValueError(f"incomplete PNG for trial {n}")
        digest = hashlib.sha256(frame).hexdigest()
        key = report["sessionId"], report["requestId"]
        issues = verify(report) + verify_environment(report, env)
        if (not check_move(report, trigger, facing) or key in ids or row["trial"] != n or row["delayMs"] != 0 or row["errors"]
                or report["profileId"] != "mame:grdians" or report["actionId"] != ACTIONS[trigger]
                or report["caseId"] != cases[trigger] or report["trigger"] != trigger
                or report["mirrorHorizontal"] != (trigger == "L1" and facing == "LEFT")):
            issues.append("wrong case, repeat or duplicate")
        ids.add(key)
        if (digest != row["frameSha256"] or digest != obs["frameSha256"]
                or obs["evidenceFile"] != f"{n:03}.png"
                or (obs["sessionId"], obs["requestId"]) != key or obs["caseId"] != cases[trigger]
                or obs["result"] != "MOVE_CONFIRMED" or not obs["observer"].strip()
                or obs["actualFacing"] != facing or obs["preconditionsConfirmed"] is not True):
            issues.append("missing or mismatched observation")
        if issues:
            errors.append((n, issues))
    return errors


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path)
    parser.add_argument("--prepare-review", action="store_true", help="create an unverified checklist and exit")
    args = parser.parse_args()
    folder = args.folder
    if args.prepare_review:
        prepare_review(folder)
        raise SystemExit(0)
    failures = audit(folder)
    print(json.dumps({"folder": folder.name, "errors": failures, "passed": not failures}))
    raise SystemExit(int(bool(failures)))
