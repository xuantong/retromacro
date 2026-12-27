"""Collect in-game sequences, never infer move success from injection reports."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import subprocess
import uuid

from replay_guardian_catalog import UDP, PNG, ROOT
from replay_guardians import ACTIONS, PAUSED, BROADCAST
from verify_execution_report import verify

END = b"IEND\xaeB\x60\x82"


def split_frames(raw, count):
    frames = []
    for _ in range(count):
        if not raw.startswith(PNG):
            raise ValueError("missing PNG")
        end = raw.index(END) + len(END)
        frames.append(raw[:end])
        raw = raw[end:]
    return frames, raw.decode().strip().splitlines()


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--adb", default="adb")
    p.add_argument("--serial", required=True)
    p.add_argument("--fixtures", type=Path, default=ROOT / "acceptance/guardian-states.json")
    p.add_argument("--slots", type=int, nargs="+", required=True)
    p.add_argument("--cases", nargs="+", default=["L1", "R2", "L1+L1", "R2+R2", "L1+R2", "R2+L1"])
    p.add_argument("--output", type=Path, required=True)
    p.add_argument("--opposite", action="store_true")
    p.add_argument("--approach-ms", type=int, default=0, help="walk towards enemies on the right before triggering")
    p.add_argument("--lead-ms", type=int, default=0)
    p.add_argument("--super-frames", type=int, choices=range(1, 9), help="debug build 16+, super only")
    p.add_argument("--dense", action="store_true", help="requires GuardianFrames on the phone")
    p.add_argument("--trials", type=int, default=1)
    a = p.parse_args()
    if a.super_frames and a.cases != ["super"]:
        p.error("--super-frames requires --cases super")
    if not 0 <= a.lead_ms <= 5000 or not 0 <= a.approach_ms <= 1500:
        p.error("invalid lead")
    if a.trials < 1 or a.trials > 100:
        p.error("expected 1..100 trials")
    fixtures = {s["slot"]: s for s in json.loads(a.fixtures.read_text(encoding="utf8"))}

    def adb(cmd):
        return subprocess.check_output([a.adb, "-s", a.serial, "exec-out", UDP + cmd], timeout=35)

    def current():
        for _ in range(3):
            lines = adb("u GET_STATUS; echo; u GET_CONFIG_PARAM state_slot").decode().split()
            if lines[:-1] == (PAUSED + " GET_CONFIG_PARAM state_slot").split():
                return int(lines[-1])
        raise RuntimeError("expected paused Guardians")

    def select(slot):
        diff = slot - current()
        if abs(diff) > 32:
            raise ValueError("slot too far")
        if diff:
            adb(("u STATE_SLOT_" + ("PLUS" if diff > 0 else "MINUS") + "; sleep .06; ") * abs(diff))
            if current() != slot:
                raise RuntimeError("wrong slot")

    a.output.mkdir(parents=True, exist_ok=True)
    failed = False
    initial = current()
    try:
        for slot in a.slots:
            state = fixtures[slot]
            hero = state["guardian"]
            if not re.fullmatch("[A-Z]+", hero) or not 1 <= slot <= 999 or (a.approach_ms and state["facing"] != "RIGHT"):
                raise ValueError("invalid fixture")
            digest = adb(f'sha256sum "/sdcard/RetroArch/states/MAME 2003-Plus/grdians.state{slot}"').decode().split()[0]
            if digest != state["sha256"]:
                raise ValueError("changed save")
            select(slot)
            face = state["facing"]
            estimate = {"LEFT": "RIGHT", "RIGHT": "LEFT"}[face] if a.opposite else face
            for trial in range(a.trials):
                for case in a.cases:
                    if not re.fullmatch(r"\w+(\+\w+)?", case) or estimate not in ("LEFT", "RIGHT"):
                        raise ValueError("invalid case")
                    stem = f"{slot:02}-{trial+1:02}-{case}"
                    approach = ""
                    if a.approach_ms:
                        stem += f"-walk{a.approach_ms}"
                        approach = f"input keycombination -t {a.approach_ms} 22 59; "
                    if a.lead_ms:
                        stem += f"-lead{a.lead_ms}"
                    if a.super_frames:
                        stem += f"-f{a.super_frames}"
                    out = a.output / (stem + ".json")
                    if out.exists():
                        old = json.loads(out.read_text())
                        if old["fixture"] != state or old["estimate"] != estimate or old.get("dense", False) != a.dense:
                            raise ValueError("changed scenario")
                        failed |= bool(old["errors"])
                        continue
                    label = uuid.uuid4().hex
                    keys = case.split("+")
                    moves = [ACTIONS.get(k, k) for k in keys]
                    count = 8 if len(keys) == 2 else 5
                    sampler = f'sleep .26; for n in {" ".join(map(str, range(count)))}; do screencap -p; done'
                    if a.dense:
                        count = 16 if len(keys) == 2 else 10
                        sampler = f'CLASSPATH=/data/local/tmp/retromacro-frames-v1.jar app_process / GuardianFrames {count}'
                    presses = []
                    for i, key in enumerate(keys):
                        trigger = key if key in ACTIONS else "R3"
                        presses.append(f"{BROADCAST} --es trigger {trigger} --es guardian {hero} --es move {moves[i]} "
                                       f"--es estimate {estimate} --es requestLabel {label}{i} >/dev/null")
                    if a.super_frames:
                        presses[0] += f" --ei superFrames {a.super_frames}"
                    seq = " & sleep .14; ".join(presses)
                    cmd = (
                        f'[ "$(u GET_CONFIG_PARAM state_slot)" = "GET_CONFIG_PARAM state_slot {slot}" ] || exit 1; '
                        'u LOAD_STATE; s=$(u GET_STATUS); '
                        f'if [ "$s" = "{PAUSED}" ]; then u PAUSE_TOGGLE; s=$(u GET_STATUS); fi; '
                        '[ "$s" = "GET_STATUS PLAYING mame,grdians" ] || exit 2; '
                        f'{approach}sleep {a.lead_ms / 1000}; ({seq}) & {sampler}; '
                        'u PAUSE_TOGGLE; sleep .12; '
                        'if [ "$(u GET_STATUS)" = "GET_STATUS PLAYING mame,grdians" ]; then sleep .15; '
                        'if [ "$(u GET_STATUS)" = "GET_STATUS PLAYING mame,grdians" ]; then u PAUSE_TOGGLE; fi; fi; '
                        'u GET_STATUS; echo; run-as retromacro.app tail -n 4 files/execution-history.jsonl')
                    frames, lines = split_frames(adb(cmd), count)
                    if not lines or lines[0] != PAUSED:
                        raise RuntimeError("pause failed for " + stem)
                    reports = [json.loads(s) for s in lines[1:] if label in s]
                    errors = []
                    if [r.get("sourceLabel") for r in reports] != [label + str(i) for i in range(len(keys))]:
                        errors.append("missing request")
                    for r, move in zip(reports, moves):
                        if r.get("testSuperFrames") != a.super_frames:
                            errors.append("tempo mismatch")
                        errors.extend(verify(r))
                        if (r.get("actionId"), r.get("guardian"), r.get("facing"), r.get("followInput")) != (move, hero, estimate, True):
                            errors.append("unexpected input")
                    for i, frame in enumerate(frames):
                        (a.output / f"{stem}-{i}.png").write_bytes(frame)
                    data = dict(leadMs=a.lead_ms, approachMs=a.approach_ms, superFrames=a.super_frames,
                                dense=a.dense, fixture=state, estimate=estimate, moves=moves, reports=reports, errors=errors,
                                hashes=[hashlib.sha256(f).hexdigest() for f in frames], gameResult="UNREVIEWED")
                    out.write_text(json.dumps(data, indent=2))
                    failed |= bool(errors)
                    print(stem, errors, flush=True)
    finally:
        # If the stream was interrupted in flight, restore pause only for the expected game.
        adb('if [ "$(u GET_STATUS)" = "GET_STATUS PLAYING mame,grdians" ]; then u PAUSE_TOGGLE; fi')
        select(initial)
    return int(failed)


if __name__ == "__main__":
    raise SystemExit(main())
