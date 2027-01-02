"""Exercise the WOF overlay via Android uinput. No save-state or layout writes."""
import argparse
import json
from pathlib import Path
import subprocess as sp
import time

from guardian_virtual_pad import registration
from replay_guardians import UDP


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--adb", default="adb")
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    adb = [args.adb, "-s", args.serial]

    def shell(command):
        return sp.check_output(adb + ["shell", command], timeout=10).decode().strip()

    def focus():
        if "com.retroarch." not in shell("dumpsys window | grep mCurrentFocus"):
            raise RuntimeError("Bring RetroArch to the foreground")

    def status():
        return shell(UDP + "u GET_STATUS")

    def logs():
        return shell("run-as retromacro.app tail -n 90 files/probe-events.log")

    def shot(name):
        focus()
        raw = sp.check_output(adb + ["exec-out", "screencap", "-p"], timeout=15)
        (args.output / (name + ".png")).write_bytes(raw)

    focus()
    original = status()
    paused = "GET_STATUS PAUSED mame,wof"
    if original not in (paused, "GET_STATUS PLAYING mame,wof"):
        raise RuntimeError("Expected original WOF under MAME 2003-Plus")
    start = logs().splitlines()[-1]
    args.output.mkdir(parents=True, exist_ok=False)
    pad = sp.Popen(adb + ["shell", "-T", "uinput", "-"], stdin=sp.PIPE)

    def send(data):
        pad.stdin.write((json.dumps(data) + "\n").encode())
        pad.stdin.flush()

    def tap(kind, code, value=1, seconds=.085):
        for v, delay in ((value, seconds), (0, .14)):
            send(dict(id=1, command="inject", events=[kind, code, v, 0, 0, 0]))
            time.sleep(delay)

    try:
        device = registration()
        device["configuration"][2]["data"].extend([2, 5])
        for axis in (2, 5):
            device["abs_info"].append(dict(code=axis, info=device["abs_info"][0]["info"]))
        send(device)
        time.sleep(1.5)
        tap(3, 5, -32767, .22)
        time.sleep(1)
        if "wof panel opened" in logs().split(start)[-1] or status() != original:
            raise RuntimeError("short throw opened the panel or changed game status")
        tap(3, 5, -32767, 1.35)
        time.sleep(.45)
        if status() != paused or "wof panel opened" not in logs().split(start)[-1]:
            raise RuntimeError("overlay did not open")
        shot("open")
        tap(3, 16)  # next hero
        tap(3, 17)
        tap(3, 16)  # next slot
        tap(1, 310)  # LB picker
        tap(3, 17)
        shot("picker")
        tap(1, 304)  # A: edit draft
        shot("draft")
        tap(1, 305)  # B: discard
        time.sleep(.8)
        events = logs().split(start)[-1]
        if (events.count("wof panel opened") != 1 or "wof panel closed saved=false" not in events
                or "trigger L1" in events or "held directions" in events or status() != original):
            raise RuntimeError("check panel lifecycle, leaked input and pause state")
        # Do not move the left stick or recreate the pad between opens. The opening
        # gesture must rearm when RZ returns to zero while the menu is visible.
        tap(3, 5, -32767, 1.35)
        time.sleep(.45)
        events = logs().split(start)[-1]
        if status() != paused or events.count("wof panel opened") != 2:
            raise RuntimeError("immediate reopen failed")
        shot("reopened")
        tap(1, 305)
        time.sleep(.8)
        if status() != original or logs().split(start)[-1].count("wof panel closed saved=false") != 2:
            raise RuntimeError("reopened panel did not close cleanly")
        print("PASS: short throw, open, no macro/direction leakage, cancel, reopen, original pause state")
        print("Inspect open.png, picker.png and draft.png for UI and binding changes")
    finally:
        pad.stdin.close()
        pad.wait(6)


if __name__ == "__main__":
    main()
