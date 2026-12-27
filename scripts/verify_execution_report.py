"""Validate input evidence without treating Android injection as game-move success."""
import argparse
import json
import sys
import math
import re
from pathlib import Path


def verify(report):
    errors = []
    if report.get("evidence") != "input_injection_only":
        errors.append("missing input evidence; request may have been rejected before execution")
    if report.get("outcome") != "COMPLETED_INPUT":
        errors.append("input outcome is " + str(report.get("outcome")))
    if report.get("cleanupFailures", -1) != 0:
        errors.append("cleanup did not complete")
    events = report.get("events", [])
    ordinary = [event for event in events if not event.get("cleanup")]
    if len(ordinary) != report.get("requestedEvents"):
        errors.append("event count differs from compiled timeline")
    held = set()
    previous_actual = -1
    previous_scheduled = -1
    observed_lateness = 0
    for index, event in enumerate(events):
        actual = event.get("actualNanos", -1)
        scheduled = event.get("scheduledNanos", -1)
        if not isinstance(actual, int) or not isinstance(scheduled, int):
            errors.append(f"event {index}: invalid timestamp")
            continue
        if actual < previous_actual or actual < 0:
            errors.append(f"event {index}: invalid actual event order")
        previous_actual = actual
        if not event.get("cleanup"):
            if scheduled < previous_scheduled or scheduled < 0:
                errors.append(f"event {index}: invalid scheduled event order")
            previous_scheduled = scheduled
            observed_lateness = max(observed_lateness, actual - scheduled)
        if event.get("accepted") is not True:
            errors.append(f"event {index}: injection not accepted")
        key = event.get("keyCode")
        action = event.get("action")
        if action == "DOWN":
            if key in held:
                errors.append(f"event {index}: duplicate down")
            held.add(key)
        elif action == "UP":
            if key not in held:
                errors.append(f"event {index}: unmatched up")
            held.discard(key)
        else:
            errors.append(f"event {index}: invalid action")
    if held:
        errors.append("keys remain held in trace")
    budget = report.get("latenessBudgetNanos", 0)
    recorded_lateness = report.get("maxLatenessNanos", -1)
    if not isinstance(budget, int) or budget <= 0:
        errors.append("missing positive lateness budget")
    elif observed_lateness >= budget or recorded_lateness >= budget:
        errors.append("one or more transitions missed the timing budget")
    if recorded_lateness < observed_lateness:
        errors.append("recorded lateness understates the trace")
    return errors


def verify_environment(report, environment):
    baseline = Path(__file__).resolve().parent.parent / "acceptance" / "baseline-v1.json"
    required = json.loads(baseline.read_text(encoding="utf-8"))["requiredEnvironment"]

    def known(value):
        if value is None:
            return False
        if isinstance(value, str):
            return bool(value.strip()) and value.strip().upper() not in {"UNKNOWN", "UNVERIFIED", "PENDING", "TBD"}
        if isinstance(value, dict):
            return bool(value) and all(known(item) for item in value.values())
        if isinstance(value, list):
            return bool(value) and all(known(item) for item in value)
        return not isinstance(value, float) or math.isfinite(value)

    errors = ["environment schemaVersion must be 1"] if environment.get("schemaVersion") != 1 else []
    for name in required:
        if name == "controllerFirmwareOrUnknown" and environment.get(name) == "UNKNOWN":
            continue
        if not known(environment.get(name)):
            errors.append("missing or unknown fixture field: " + name)
    for name in ["appVersion", "appBuildCode", "sessionId"]:
        if environment.get(name) != report.get(name):
            errors.append("fixture/report mismatch: " + name)
    if environment.get("actualFacing") != report.get("facing"):
        errors.append("fixture/report mismatch: actualFacing")
    if environment.get("intendedFps") != report.get("fps"):
        errors.append("fixture/report mismatch: intendedFps")
    mapping = environment.get("effectiveKeyboardMapAndOverrides")
    if not isinstance(mapping, dict) or mapping.get("keyMap") != report.get("keyMap"):
        errors.append("fixture/report mismatch: keyboard mapping")
    rom = environment.get("romSetAndChecksum")
    if not isinstance(rom, dict) or not re.fullmatch(r"[0-9a-fA-F]{64}", str(rom.get("sha256", ""))):
        errors.append("ROM fixture requires a SHA-256 checksum")
    if not re.fullmatch(r"[0-9a-fA-F]{64}", str(environment.get("saveStateChecksum", ""))):
        errors.append("save-state fixture requires a SHA-256 checksum")
    return errors


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("report", type=Path)
    parser.add_argument("--require-game-success", action="store_true")
    parser.add_argument("--observation", type=Path, help="separate human or game-oracle observation JSON")
    parser.add_argument("--environment", type=Path, help="fixed device/game fixture manifest")
    args = parser.parse_args()
    try:
        report = json.loads(args.report.read_text(encoding="utf-8-sig"))
        errors = verify(report)
        environment_errors = ["fixed environment manifest is required for game-level verification"]
        if args.environment:
            environment = json.loads(args.environment.read_text(encoding="utf-8-sig"))
            environment_errors = verify_environment(report, environment)
        game_verified = False
        if args.observation:
            observation = json.loads(args.observation.read_text(encoding="utf-8-sig"))
            evidence = Path(observation.get("evidenceFile", ""))
            if not evidence.is_absolute():
                evidence = args.observation.parent / evidence
            game_verified = (
                observation.get("requestId") == report.get("requestId")
                and bool(report.get("sessionId"))
                and observation.get("sessionId") == report.get("sessionId")
                and observation.get("result") == "MOVE_CONFIRMED"
                and bool(report.get("caseId"))
                and observation.get("caseId") == report.get("caseId")
                and observation.get("preconditionsConfirmed") is True
                and observation.get("actualFacing") == report.get("facing")
                and bool(observation.get("observer"))
                and evidence.is_file()
                and evidence.stat().st_size > 0
                and not environment_errors
            )
        if args.require_game_success and not game_verified:
            errors.append("game move remains unverified; injection alone cannot pass this gate")
            errors.extend(environment_errors)
        print(json.dumps({"requestId": report.get("requestId"), "inputChecksPassed": not verify(report),
                          "gameMoveConfirmed": game_verified, "errors": errors}, ensure_ascii=False, indent=2))
        return 1 if errors else 0
    except (OSError, ValueError, TypeError, AttributeError) as error:
        print(json.dumps({"errors": [str(error)]}), file=sys.stderr)
        return 2


if __name__ == "__main__":
    raise SystemExit(main())
