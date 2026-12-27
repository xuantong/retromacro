"""Run matched single, repeated and mixed-special trials from a selected idle slot."""
import argparse
import json
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SPECIALS = ("L1", "R2")
GAPS = {"L1": 1200, "R2": 1000}


def plan():
    # The late control and the paired run have the same nominal end time.
    for first in SPECIALS:
        for second in SPECIALS:
            capture = 570
            yield first, second, capture, GAPS[first] + capture


def valid_pair(reports, control, first, second, guardian, estimate):
    all_reports = [control] + reports
    if len(reports) != 2 or len({r["requestId"] for r in all_reports}) != 3:
        return False
    if not control.get("sessionId") or len({r["sessionId"] for r in all_reports}) != 1:
        return False
    if [r["trigger"] for r in all_reports] != [first, first, second]:
        return False
    if not all(r.get("guardian") == guardian and r.get("followInput") is True
               and r.get("facing") == estimate and r.get("outcome") == "COMPLETED_INPUT"
               and r.get("appBuildCode") == control["appBuildCode"] for r in all_reports):
        return False
    requested = reports[1]["triggerNanos"] - reports[0]["triggerNanos"]
    executed = reports[1]["startedNanos"] - reports[0]["startedNanos"]
    return 0 < requested < GAPS[first] * 1_000_000 <= executed


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--adb", default="adb")
    parser.add_argument("--serial", required=True)
    parser.add_argument("--fixtures", type=Path, default=ROOT / "acceptance/guardian-states.json")
    parser.add_argument("--slot", type=int, required=True, help="already selected and paused")
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--estimate", choices=["same", "opposite"], default="opposite")
    parser.add_argument("--interval", type=int, default=100)
    args = parser.parse_args()
    if not 50 <= args.interval <= 850:
        parser.error("choose 50..850 ms")
    state = next(row for row in json.loads(args.fixtures.read_text(encoding="utf8")) if row["slot"] == args.slot)
    facing = state["facing"]
    estimate = facing if args.estimate == "same" else {"LEFT": "RIGHT", "RIGHT": "LEFT"}[facing]
    common = [sys.executable, str(ROOT / "scripts/replay_guardians.py"),
              "--adb", args.adb, "--serial", args.serial, "--slot", str(args.slot),
              "--sha256", state["sha256"], "--facing", facing, "--guardian", state["guardian"],
              "--auto-estimate", estimate]
    args.output.mkdir(parents=True)
    results, controls = [], {}

    def execute(name, first, capture, extra):
        folder = args.output / name
        subprocess.run(common + ["--output", str(folder), "--trigger", first,
                                 "--capture-ms", str(capture)] + extra, check=True)
        summary = json.loads((folder / "summary.json").read_text(encoding="utf8"))
        if not summary["recovery"]:
            raise RuntimeError("enable continuous specials in the app first")
        return summary["trials"][0]

    for first, second, capture, late in plan():
        if first not in controls:
            controls[first] = execute("control-" + first, first, late, [])
        pair = first + "-" + second
        trial = execute(pair, first, capture, ["--second", second, "--intervals", str(args.interval), "--frames"])
        if trial["injectionGapMs"] is None or trial["injectionGapMs"] < GAPS[first]:
            raise RuntimeError("missing or short injection gap")
        folder = args.output / pair
        # Replaced/missing requests or rotated app sessions cannot form a matched pair.
        reports = [json.loads((folder / f"001-{i}.json").read_text(encoding="utf8")) for i in (1, 2)]
        control = json.loads((args.output / ("control-" + first) / "001-1.json").read_text(encoding="utf8"))
        if not valid_pair(reports, control, first, second, state["guardian"], estimate):
            raise RuntimeError("mismatched pair or control")
        results.append(dict(first=first, second=second, triggerGapMs=trial["triggerGapMs"],
                            injectionGapMs=trial["injectionGapMs"], controlSha256=controls[first]["frameSha256"],
                            pairedSha256=trial["frameSha256"], visualResult="UNVERIFIED"))
    (args.output / "pairs.json").write_text(json.dumps(dict(state=state, estimate=estimate,
        intervalMs=args.interval, pairs=results), indent=2), encoding="utf8")


if __name__ == "__main__":
    main()
