"""ADB input-only sampling. Does not reset save states or certify an in-game move."""
import argparse
import datetime
import json
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path
from verify_execution_report import verify


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--adb", default="adb")
    parser.add_argument("--serial", required=True)
    parser.add_argument("--case-id", required=True)
    parser.add_argument("--expected-profile", required=True)
    parser.add_argument("--expected-action", required=True)
    parser.add_argument("--trigger", choices=["R1", "L1", "R2", "L2", "R3", "L3"], default="R1")
    parser.add_argument("--facing", choices=["LEFT", "RIGHT"], default="RIGHT")
    parser.add_argument("--trials", type=int, default=5)
    parser.add_argument("--interval-ms", type=int, default=1000, help="idle interval after each completed sample")
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    if not 1 <= args.trials <= 100 or args.interval_ms < 0:
        parser.error("trials must be 1..100 and interval-ms must be nonnegative")
    stamp = datetime.datetime.now(datetime.timezone.utc).strftime("%Y%m%dT%H%M%S%fZ")
    output = args.output or Path(__file__).resolve().parent.parent / "device-assets" / ("baseline-" + stamp)
    output.mkdir(parents=True, exist_ok=False)

    def adb(*arguments, check=True):
        result = subprocess.run([args.adb, "-s", args.serial, *arguments], capture_output=True,
                                text=True, encoding="utf-8", errors="replace", timeout=15)
        if check and result.returncode:
            raise RuntimeError(result.stderr or result.stdout)
        return result.stdout

    def last_report():
        try:
            return json.loads(adb("shell", "run-as", "retromacro.app", "cat", "files/last-execution.json"))
        except (ValueError, RuntimeError):
            return {}

    records = []
    original_facing = "FOLLOW_INPUT"
    try:
        try:
            preferences = ET.fromstring(adb("shell", "run-as", "retromacro.app", "cat", "shared_prefs/retromacro.xml"))
            node = preferences.find("./string[@name='facing_mode']")
            if node is not None and node.text in {"FOLLOW_INPUT", "LEFT", "RIGHT"}:
                original_facing = node.text
        except (ET.ParseError, RuntimeError):
            pass
        (output / "device.txt").write_text(adb("shell", "getprop ro.build.fingerprint; getprop ro.product.model; getprop ro.build.version.sdk"), encoding="utf-8")
        (output / "input.txt").write_text(adb("shell", "dumpsys", "input"), encoding="utf-8")
        adb("shell", "am", "broadcast", "-n", "retromacro.app/.MacroTestReceiver", "-a", "retromacro.app.TRIGGER_TEST",
            "--es", "facing", args.facing, "--ez", "configureOnly", "true")
        for trial in range(1, args.trials + 1):
            old_report = last_report()
            previous = (old_report.get("sessionId"), old_report.get("requestId"))
            request_label = f"baseline:{stamp}:{trial}"
            adb("shell", "am", "broadcast", "-n", "retromacro.app/.MacroTestReceiver", "-a", "retromacro.app.TRIGGER_TEST",
                "--es", "trigger", args.trigger, "--es", "requestLabel", request_label)
            deadline = time.monotonic() + 7
            report = {}
            while time.monotonic() < deadline:
                candidate = last_report()
                identity = (candidate.get("sessionId"), candidate.get("requestId"))
                if identity != previous and candidate.get("sourceLabel") == request_label:
                    report = candidate
                    break
                time.sleep(0.1)
            if not report:
                raise RuntimeError("no new report: check foreground, PLAYING state and backend; stale evidence was rejected")
            report["caseId"] = args.case_id
            (output / f"trial-{trial:03}.json").write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
            errors = verify(report)
            if report.get("profileId") != args.expected_profile or report.get("actionId") != args.expected_action:
                errors.append("unexpected profile/action; evidence cannot count toward this case")
            records.append({"trial": trial, "sessionId": report.get("sessionId"), "requestId": report.get("requestId"), "outcome": report.get("outcome"),
                            "maxLatenessNanos": report.get("maxLatenessNanos"), "errors": errors,
                            "gameResult": "UNVERIFIED"})
            print(f"trial={trial} input={report.get('outcome')} game=UNVERIFIED")
            if trial < args.trials:
                time.sleep(args.interval_ms / 1000)
    finally:
        # Manual test orientation must not unexpectedly persist into ordinary play.
        try:
            adb("shell", "am", "broadcast", "-n", "retromacro.app/.MacroTestReceiver", "-a", "retromacro.app.TRIGGER_TEST",
                "--es", "facing", original_facing, "--ez", "configureOnly", "true", check=False)
            (output / "runtime.txt").write_text(adb("shell", "run-as", "retromacro.app", "cat", "files/probe-events.log", check=False), encoding="utf-8")
            (output / "execution-history.jsonl").write_text(adb("shell", "run-as", "retromacro.app", "cat", "files/execution-history.jsonl", check=False), encoding="utf-8")
        finally:
            summary = {"schemaVersion": 1, "caseId": args.case_id, "createdUtc": stamp, "triggerPath": "debug_broadcast",
                       "trigger": args.trigger, "facing": args.facing, "plannedTrials": args.trials,
                       "completedTrials": len(records), "trials": records, "gameResult": "UNVERIFIED"}
            (output / "summary.json").write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding="utf-8")
            print(f"Saved input evidence: {output}")
    return 0 if len(records) == args.trials and all(not row["errors"] for row in records) else 1


if __name__ == "__main__":
    raise SystemExit(main())
