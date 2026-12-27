"""Replay paused Warriors of Fate fixtures. Inspect the frames manually for game effects."""
import argparse
import hashlib
import json
from pathlib import Path
import subprocess
import uuid

from guardian_motion import split_frames
from replay_guardians import BROADCAST, UDP
from verify_execution_report import verify

PAUSED = "GET_STATUS PAUSED mame,wof"
MOVES = dict(GUAN=("rise", "throwdown"), ZHANG=("rise", "throwup"),
             ZHAO=("reachrise", "rise"), HUANG=("rise", "tacklerise"), WEI=("rise", "throwup"))


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--serial", required=True)
    p.add_argument("--adb", default="adb")
    p.add_argument("--output", type=Path, required=True)
    p.add_argument("--fixtures", type=Path, required=True)
    p.add_argument("--heroes", nargs="+", choices=MOVES, default=list(MOVES))
    p.add_argument("--keys", nargs="+", choices=["R1", "R2", "idle"], default=["R1", "R2"])
    p.add_argument("--lead", type=int, default=0, help="wait before pressing, in milliseconds")
    p.add_argument("--right-ms", type=int, default=0, help="walk right before trigger (requires WofApproach)")
    p.add_argument("--count", type=int, default=10)
    args = p.parse_args()
    if not (0 <= args.right_ms <= 1500 and 0 <= args.lead <= 3000 and 5 <= args.count <= 24):
        p.error("invalid capture timing")
    fixtures = json.loads(args.fixtures.read_text(encoding="utf-8"))
    args.output.mkdir(parents=True, exist_ok=True)

    def adb(cmd):
        return subprocess.check_output([args.adb, "-s", args.serial, "exec-out", UDP + cmd], timeout=40)

    def slot():
        words = adb("u GET_STATUS; echo; u GET_CONFIG_PARAM state_slot").decode().split()
        if words[:-1] != (PAUSED + " GET_CONFIG_PARAM state_slot").split():
            raise RuntimeError("pause wof first")
        return int(words[-1])

    def select(n):
        delta = n - slot()
        if not 0 <= n <= 999 or abs(delta) > 32:
            raise ValueError("unexpected slot")
        if delta:
            adb(("u STATE_SLOT_" + ("PLUS" if delta > 0 else "MINUS") + "; sleep .06; ") * abs(delta))
        if slot() != n:
            raise RuntimeError("slot did not change")

    failed = False
    original = slot()
    try:
        for hero in args.heroes:
            n, digest = fixtures[hero]
            select(n)
            path = f'"/sdcard/RetroArch/states/MAME 2003-Plus/wof.state{n or ""}"'
            if adb("sha256sum " + path).decode().split()[0] != digest:
                raise RuntimeError("fixture mismatch")
            for key in args.keys:
                label = uuid.uuid4().hex
                stem = f"{hero}-{key}-{args.lead}-{args.right_ms}"
                approach = (f"CLASSPATH=/data/local/tmp/retromacro-approach.jar app_process / WofApproach {args.right_ms} || exit 4; "
                            if args.right_ms else "")
                press = ":" if key == "idle" else (
                    f"{BROADCAST} --es trigger {key} --es move wof:{hero} --es requestLabel {label} >/dev/null")
                cmd = (f'[ "$(u GET_STATUS)" = "{PAUSED}" ] && '
                       f'[ "$(u GET_CONFIG_PARAM state_slot)" = "GET_CONFIG_PARAM state_slot {n}" ] || exit 1; '
                       'u LOAD_STATE; sleep .12; '
                       f'if [ "$(u GET_STATUS)" = "{PAUSED}" ]; then u PAUSE_TOGGLE; fi; '
                       '[ "$(u GET_STATUS)" = "GET_STATUS PLAYING mame,wof" ] || exit 2; '
                       f'{approach}sleep {args.lead/1000}; ({press}) & '
                       f'CLASSPATH=/data/local/tmp/retromacro-frames-v1.jar app_process / GuardianFrames {args.count}; '
                       'u PAUSE_TOGGLE; sleep .15; '
                       'if [ "$(u GET_STATUS)" = "GET_STATUS PLAYING mame,wof" ]; then u PAUSE_TOGGLE; fi; '
                       'u GET_STATUS; echo; '
                       'run-as retromacro.app cat files/last-execution.json')
                frames, lines = split_frames(adb(cmd), args.count)
                if lines[0] != PAUSED:
                    raise RuntimeError("pause failed")
                report = None
                errors = []
                if key != "idle":
                    report = json.loads(lines[-1])
                    expected = MOVES[hero][int(key[-1])-1]
                    if (report.get("sourceLabel"), report.get("trigger")) != (label, key):
                        raise RuntimeError(f"{stem}: wrong execution report")
                    errors = verify(report)
                    if (report.get("profileId"), report.get("actionId")) != ("mame:wof", expected):
                        errors.append("preset did not execute the expected move")
                    failed |= bool(errors)
                for i, frame in enumerate(frames):
                    (args.output / f"{stem}-{i}.png").write_bytes(frame)
                data = dict(hero=hero, slot=n, sha256=digest, key=key, lead=args.lead, rightMs=args.right_ms, report=report,
                            errors=errors, hashes=[hashlib.sha256(f).hexdigest() for f in frames],
                            gameResult="UNREVIEWED")
                (args.output / f"{stem}.json").write_text(json.dumps(data, indent=2))
                print(stem, errors, flush=True)
    finally:
        if slot() != original:
            select(original)
    if failed:
        raise SystemExit(1)


if __name__ == "__main__":
    main()
