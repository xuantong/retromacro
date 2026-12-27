"""Replay an existing paused Guardians fixture. Never write a save state."""
import argparse
import hashlib
import json
import subprocess
import uuid
import xml.etree.ElementTree as ET
from pathlib import Path

from verify_execution_report import verify

BROADCAST = "am broadcast -n retromacro.app/.MacroTestReceiver -a retromacro.app.TRIGGER_TEST"
UDP = "u(){ echo \"$*\" | timeout .15 nc -u 127.0.0.1 55355 || [ $? = 124 ]; }; "
PAUSED = "GET_STATUS PAUSED mame,grdians"
ACTIONS = {"L1": "universal_special_lr", "R2": "universal_special_du",
           "R1": "attack_combo", "L2": "guard_attack_ab"}


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--adb", default="adb")
    p.add_argument("--serial", required=True)
    p.add_argument("--slot", required=True, type=int)
    p.add_argument("--sha256", required=True)
    p.add_argument("--facing", choices=["LEFT", "RIGHT"], required=True)
    p.add_argument("--opposite", action="store_true",
                   help="negative control: send opposite LB mapping, keep --facing equal to actual fixture")
    p.add_argument("--trigger", choices=ACTIONS, default="L1")
    p.add_argument("--second", choices=["L1", "R2"], help="second special for mixed repeat tests")
    p.add_argument("--auto-estimate", choices=["LEFT", "RIGHT"],
                   help="exercise FOLLOW_INPUT with a simulated last direction, even if opposite to the state")
    p.add_argument("--guardian", choices=["ZELDIA", "JINREI", "BELVA", "SKULLBYULE", "TULKS",
                                        "ROU", "GIRULIAN", "KUROKISHI"], default="ZELDIA")
    p.add_argument("--trials", type=int, default=1)
    p.add_argument("--intervals", type=int, nargs="+", default=[0],
                   help="0 for single, otherwise second broadcast delay in ms, actual interval recorded")
    p.add_argument("--capture-ms", type=int, default=360)
    p.add_argument("--frames", action="store_true",
                   help="capture intermediate PNG frames during double presses; keep only the game on screen")
    p.add_argument("--output", type=Path, required=True)
    a = p.parse_args()
    if not (0 <= a.slot <= 999 and 1 <= a.trials <= 100 and 250 <= a.capture_ms <= 3000
            and all(0 <= i <= 5000 for i in a.intervals)):
        p.error("invalid slot, count or timing")

    if a.opposite and (a.trigger != "L1" or any(a.intervals)):
        p.error("--opposite is only for single LB controls")
    if a.auto_estimate and a.opposite:
        p.error("use --auto-estimate or --opposite separately")
    if a.second and (a.trigger not in {"L1", "R2"} or not any(a.intervals)):
        p.error("--second requires two special triggers and a positive interval")
    second = a.second or a.trigger
    configured = ({"LEFT": "RIGHT", "RIGHT": "LEFT"}[a.facing] if a.opposite else a.facing)

    def adb(*args):
        return subprocess.check_output([a.adb, "-s", a.serial, *args], timeout=20)

    def shell(command):
        return adb("shell", command).decode().strip()

    def check_slot():
        status = shell(UDP + 'u GET_STATUS; echo; u GET_CONFIG_PARAM state_slot').split()
        if status != (PAUSED + " GET_CONFIG_PARAM state_slot " + str(a.slot)).split():
            raise RuntimeError(f"expected paused Guardians slot {a.slot}, got {status}")

    check_slot()
    state = "/sdcard/RetroArch/states/MAME 2003-Plus/grdians.state" + str(a.slot or "")
    if shell(f'sha256sum "{state}"').split()[0] != a.sha256.lower():
        raise RuntimeError("wrong fixture")
    pref = ET.fromstring(shell("run-as retromacro.app cat shared_prefs/retromacro.xml"))
    recovery = pref.find("./boolean[@name='zeldia_recovery'][@value='true']") is not None
    original = pref.findtext("./string[@name='facing_mode']", "FOLLOW_INPUT")
    if original not in {"LEFT", "RIGHT", "FOLLOW_INPUT"}:
        raise RuntimeError("unknown facing mode")
    a.output.mkdir(parents=True)
    rows = []
    token = uuid.uuid4().hex
    case = {"L1": "guardians-special-lr-idle", "R2": "guardians-special-du-idle",
            "R1": "guardians-combo-target", "L2": "guardians-guard-energy"}[a.trigger]
    if a.opposite:
        case = "guardians-lr-opposite-control"
    try:
        for delay in a.intervals * a.trials:
            n = len(rows) + 1
            label = f"replay:{token}:{n}:"
            mode = "FOLLOW_INPUT" if a.auto_estimate else configured

            def press(trigger, index):
                hint = f" --es estimate {a.auto_estimate}" if a.auto_estimate else ""
                return (f"{BROADCAST} --es facing {mode} --es trigger {trigger} --es guardian {a.guardian}"
                        f" --es move {ACTIONS[trigger]} --es requestLabel {label}{index}{hint}")
            # Run both broadcasts on-device, without the host/Wi-Fi round trip.
            sequence = press(a.trigger, 1)
            if delay:
                sequence += f" & first=$!; sleep {delay/1000}; {press(second, 2)}; wait $first"
            # Dispatch starts in parallel with the timer. Compensate only the
            # screenshot time. Use reported timestamps, never sleep, for the actual gap.
            minimum = {"L1": 1200, "R2": 1000}.get(a.trigger, 0) if recovery and delay else 0
            capture = a.capture_ms + max(0, minimum - delay)
            load = (
                'u LOAD_STATE; sleep .08; s=$(u GET_STATUS); '
                f'if [ "$s" = "{PAUSED}" ]; then u PAUSE_TOGGLE; s=$(u GET_STATUS); fi; '
                '[ "$s" = "GET_STATUS PLAYING mame,grdians" ] || exit 2; '
            )
            stem = f"{n:03}"
            command = UDP + load + sequence + f"; sleep {capture/1000}; u PAUSE_TOGGLE; sleep .06; u GET_STATUS"
            if not delay:
                # One round trip per sample keeps a long run practical on Wi-Fi.
                raw = adb("exec-out", command +
                          '; echo; u GET_CONFIG_PARAM state_slot; echo; '
                          'run-as retromacro.app cat files/last-execution.json; echo; screencap -p')
                header, marker, pixels = raw.partition(b"\x89PNG\r\n\x1a\n")
                image = marker + pixels
                lines = [line.strip() for line in header.decode().splitlines() if line.strip()]
                if len(lines) < 3 or lines[-2] != f"GET_CONFIG_PARAM state_slot {a.slot}":
                    raise RuntimeError("unexpected save slot or missing execution report")
                result, history = lines[-3], lines[-1]
            elif a.frames:
                # Concurrent capture only. No recording utility, audio or device files.
                # Late samples can match the paused frame, so review the full sequence.
                marker = b"\x89PNG\r\n\x1a\n"
                end = b"IEND\xaeB" + bytes([96, 130])
                sampler = "(sleep .38; for i in 1 2 3 4; do screencap -p; sleep .10; done) & grab=$!; "
                quiet = sequence.replace(BROADCAST, BROADCAST + " > /dev/null")
                raw = adb("exec-out", UDP + load + sampler + quiet +
                          f"; sleep {capture/1000}; u PAUSE_TOGGLE; wait $grab; sleep .06; u GET_STATUS")
                for i in range(4):
                    start = raw.index(marker)
                    stop = raw.index(end, start) + len(end)
                    (a.output / f"{stem}-frame-{i}.png").write_bytes(raw[start:stop])
                    raw = raw[stop:]
                result = raw.decode().strip()
            else:
                result = shell(command)
            if not result.endswith(PAUSED):
                raise RuntimeError(result)
            if delay:
                image = adb("exec-out", "screencap", "-p")
            if not image.startswith(b"\x89PNG"):
                raise RuntimeError("capture failed")
            (a.output / f"{stem}.png").write_bytes(image)
            if delay:
                history = shell("run-as retromacro.app tail -n 8 files/execution-history.jsonl")
            reports = [json.loads(line) for line in history.splitlines() if label in line]
            expected = [label + "1"] + ([label + "2"] if delay else [])
            if [r["sourceLabel"] for r in reports] != expected:
                raise RuntimeError("missing or unexpected request, inspect history")
            errors = []
            for j, report in enumerate(reports, 1):
                report["caseId"] = ("retrigger-rapid" if delay <= 500 else "retrigger-game-recovery") if delay else case
                if a.auto_estimate:
                    report["caseId"] = "guardians-auto-retrigger" if delay else "guardians-auto-facing"
                errors.extend(verify(report))
                intended = a.trigger if j == 1 else second
                if report.get("appBuildCode", 0) >= 15 and (
                        report.get("guardian") != a.guardian or report.get("followInput") != bool(a.auto_estimate)
                        or report.get("trigger") != intended
                        or report.get("adaptiveHorizontal") != bool(a.auto_estimate and intended == "L1")):
                    errors.append("unexpected character, binding or auto mode")
                if (report.get("profileId"), report.get("actionId"), report.get("facing")) != (
                        "mame:grdians", ACTIONS[intended], a.auto_estimate or configured):
                    errors.append("wrong action or facing")
                (a.output / f"{stem}-{j}.json").write_text(json.dumps(report, indent=2), encoding="utf8")
            actual = (reports[-1]["triggerNanos"] - reports[0]["triggerNanos"]) / 1e6
            gap = None
            if delay and all("startedNanos" in r for r in reports):
                gap = (reports[1]["startedNanos"] - reports[0]["startedNanos"]) / 1e6
                if gap < minimum:
                    errors.append("injection started before recovery window elapsed")
            rows.append(dict(trial=n, injectionGapMs=gap, captureAfterLastMs=capture, delayMs=delay, triggerGapMs=actual, errors=errors,
                             frameSha256=hashlib.sha256(image).hexdigest(), gameResult="UNVERIFIED"))
            print(stem, round(actual), errors, flush=True)
            if delay:
                check_slot()
    finally:
        (a.output / "summary.json").write_text(json.dumps(dict(slot=a.slot, sha256=a.sha256,
            guardian=a.guardian, second=second, autoEstimate=a.auto_estimate,
            oppositeControl=a.opposite, configuredFacing=configured, recovery=recovery, facing=a.facing, trigger=a.trigger, captureMs=a.capture_ms, trials=rows), indent=2), encoding="utf8")
        shell(f"{BROADCAST} --es facing {original} --ez configureOnly true")
    return int(any(row["errors"] for row in rows))


if __name__ == "__main__":
    raise SystemExit(main())
