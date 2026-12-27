"""Exercise the real AccessibilityService callbacks with a temporary Android uinput gamepad."""
import argparse
import json
from pathlib import Path
import subprocess
import time

from replay_guardians import UDP, PAUSED
from verify_execution_report import verify


def registration():
    return dict(id=1, command="register", name="RetroMacro QA pad", vid=0x1234, pid=0x4321, bus="usb",
                configuration=[dict(type=100, data=[1, 3]),
                               dict(type=101, data=[304, 305, 307, 308, 310, 311, 312, 313]),
                               dict(type=103, data=[0, 1, 16, 17])],
                abs_info=[dict(code=axis, info=dict(value=0, minimum=-limit, maximum=limit,
                                                   fuzz=0, flat=0, resolution=0))
                          for axis, limit in [(0, 32767), (1, 32767), (16, 1), (17, 1)]])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--adb", default="adb")
    parser.add_argument("--serial", required=True)
    parser.add_argument("--slot", type=int, choices=[3, 4], required=True)
    parser.add_argument("--horizontal", choices=["R1", "L1"], default="R1",
                        help="physical binding for horizontal special, L1 for older builds")
    parser.add_argument("--turn", action="store_true", help="hold HAT, double tap and reverse while buffered")
    parser.add_argument("--late", action="store_true", help="reverse near the end of recovery with --turn")
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--fixtures", type=Path, default=Path(__file__).resolve().parents[1] / "acceptance/guardian-states.json")
    args = parser.parse_args()
    if args.late and not args.turn:
        parser.error("--late requires --turn")
    adb = [args.adb, "-s", args.serial]

    def command(s):
        return subprocess.check_output(adb + ["shell", UDP + s], timeout=12).decode().strip()

    def check():
        if command("u GET_STATUS") != PAUSED or command("u GET_CONFIG_PARAM state_slot") != f"GET_CONFIG_PARAM state_slot {args.slot}":
            raise RuntimeError("expected paused Guardians with selected slot")

    check()
    state = next(x for x in json.loads(args.fixtures.read_text(encoding="utf8")) if x["slot"] == args.slot)
    digest = command(f'sha256sum "/sdcard/RetroArch/states/MAME 2003-Plus/grdians.state{args.slot}"').split()[0]
    if digest != state["sha256"] or state["guardian"] != "ZELDIA":
        raise RuntimeError("wrong save state")
    args.output.mkdir(parents=True)

    def last():
        return json.loads(command("run-as retromacro.app cat files/last-execution.json"))

    def send(data):
        proc.stdin.write((json.dumps(data) + "\n").encode())
        proc.stdin.flush()

    def event(t, code, value):
        send(dict(id=1, command="inject", events=[t, code, value, 0, 0, 0]))

    def tap():
        key = 311 if args.horizontal == "R1" else 310
        event(1, key, 1)
        time.sleep(.055)
        event(1, key, 0)

    proc = subprocess.Popen(adb + ["shell", "-T", "uinput", "-"], stdin=subprocess.PIPE)
    try:
        send(registration())
        time.sleep(1.4)
        if proc.poll() is not None or "RetroMacro QA pad" not in command("dumpsys input | grep 'RetroMacro QA pad' || true"):
            raise RuntimeError("system uinput unavailable, no game input sent")
        cases = ([(16, -1, "left-then-right"), (16, 1, "right-then-left")] if args.turn else
                 [(16, -1, "hat-left"), (0, 32767, "stick-right"),
                  (0, -32767, "stick-left"), (16, 1, "hat-right")])
        for axis, value, label in cases:
            check()
            previous = last()
            status = command("u LOAD_STATE; sleep .1; u GET_STATUS")
            if status == PAUSED:
                status = command("u PAUSE_TOGGLE; u GET_STATUS")
            if status != "GET_STATUS PLAYING mame,grdians":
                raise RuntimeError("load failed")
            try:
                event(3, axis, value)
                time.sleep(.095)
                if args.turn:
                    tap()
                    time.sleep(.11)
                    tap()
                    time.sleep(.77 if args.late else .35)
                    event(3, axis, -value)
                    time.sleep(.18)
                    event(3, axis, 0)
                    time.sleep(.53 if args.late else .95)
                else:
                    event(3, axis, 0)
                    time.sleep(.10)
                    tap()
                    time.sleep(.45)
            finally:
                command('if [ "$(u GET_STATUS)" = "GET_STATUS PLAYING mame,grdians" ]; then u PAUSE_TOGGLE; fi')
            check()
            frame = subprocess.check_output(adb + ["exec-out", "screencap", "-p"], timeout=12)
            (args.output / (label + ".png")).write_bytes(frame)
            r = last()
            (args.output / (label + ".json")).write_text(json.dumps(r, indent=2), encoding="utf8")
            expected = "LEFT" if value < 0 else "RIGHT"
            if args.turn:
                trace = command("run-as retromacro.app tail -n 2 files/execution-history.jsonl")
                first, second = [json.loads(line) for line in trace.splitlines()]
                if (first.get("facing") != expected or first.get("sessionId") != r.get("sessionId")
                        or first.get("sourceLabel") != args.horizontal or first.get("requestId") != previous["requestId"] + 1
                        or second != r or verify(first) or not r.get("waitedForRecovery")
                        or r["startedNanos"] - first["startedNanos"] < 1_200_000_000):
                    raise RuntimeError("unexpected buffered repeat: " + label)
                (args.output / (label + "-first.json")).write_text(json.dumps(first, indent=2), encoding="utf8")
                expected = "RIGHT" if value < 0 else "LEFT"
            if (r["sessionId"] != previous["sessionId"] or r["requestId"] != previous["requestId"] + (2 if args.turn else 1)
                    or r.get("sourceLabel") != args.horizontal or r.get("facing") != expected or not r.get("adaptiveHorizontal")
                    or r.get("guardian") != "ZELDIA" or verify(r)):
                raise RuntimeError("unexpected gamepad report: " + label)
            print(label, r["requestId"], r["outcome"], flush=True)
    finally:
        proc.stdin.close()
        try:
            proc.wait(timeout=6)
        except subprocess.TimeoutExpired:
            proc.terminate()
            proc.wait(timeout=3)


if __name__ == "__main__":
    main()
