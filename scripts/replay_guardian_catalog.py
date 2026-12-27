"""Replay the exported Guardians catalog on existing read-only state fixtures."""
import argparse
import csv
import hashlib
import json
import re
import subprocess
import uuid
from pathlib import Path

from replay_guardians import BROADCAST, PAUSED, ACTIONS
from verify_execution_report import verify

ROOT = Path(__file__).resolve().parents[1]
UDP = 'u(){ echo "$*" | timeout .12 nc -u 127.0.0.1 55355 || [ $? = 124 ]; }; '
PNG = b"\x89PNG\r\n\x1a\n"


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--serial", required=True)
    p.add_argument("--adb", default="adb")
    p.add_argument("--fixtures", type=Path, default=ROOT / "acceptance/guardian-states.json")
    p.add_argument("--catalog", type=Path, default=ROOT / "core/build/guardian-catalog.tsv")
    p.add_argument("--slots", type=int, nargs="+", required=True)
    p.add_argument("--moves", nargs="+")
    p.add_argument("--estimate", choices=["LEFT", "RIGHT", "opposite", "same"], default="same")
    p.add_argument("--trials", type=int, default=1)
    p.add_argument("--capture-ms", type=int, default=0, help="minimum time from broadcast to pause")
    p.add_argument("--resume", action="store_true", help="continue an interrupted run with matching fixtures")
    p.add_argument("--output", type=Path, required=True)
    a = p.parse_args()
    if not 0 <= a.capture_ms <= 5000 or not 1 <= a.trials <= 100 or len(set(a.slots)) != len(a.slots):
        p.error("require unique slots and 1..100 trials")
    states = {row["slot"]: row for row in json.loads(a.fixtures.read_text(encoding="utf8"))}
    with a.catalog.open(encoding="utf8") as source:
        catalog = list(csv.DictReader(source, delimiter="\t"))

    def adb(command):
        return subprocess.check_output([a.adb, "-s", a.serial, "exec-out", UDP + command], timeout=20)

    def current():
        for _ in range(3):
            data = adb("u GET_STATUS; echo; u GET_CONFIG_PARAM state_slot").decode().split()
            if data[:-1] == (PAUSED + " GET_CONFIG_PARAM state_slot").split():
                return int(data[-1])
        if data[:-1] != (PAUSED + " GET_CONFIG_PARAM state_slot").split():
            raise RuntimeError("expected paused Guardians, outside menus")
        return int(data[-1])

    def select(target):
        delta = target - current()
        if abs(delta) > 32:
            raise ValueError("choose a closer initial slot")
        if delta:
            adb(("u STATE_SLOT_" + ("PLUS" if delta > 0 else "MINUS") + "; sleep .06; ") * abs(delta))
        if current() != target:
            raise RuntimeError("slot selection failed")

    initial = current()
    for n in a.slots:
        if not 1 <= n <= 999 or states[n]["facing"] not in ("LEFT", "RIGHT"):
            p.error("expected a numbered slot and fixed facing")
        digest = adb(f'sha256sum "/sdcard/RetroArch/states/MAME 2003-Plus/grdians.state{n}"').decode().split()[0]
        if digest != states[n]["sha256"]:
            raise RuntimeError(f"fixture mismatch for slot {n}")
    a.output.mkdir(parents=True, exist_ok=a.resume)
    journal = a.output / "results.json"
    rows = json.loads(journal.read_text(encoding="utf8")) if a.resume else []
    done = {row["name"]: row for row in rows}
    try:
        for n in a.slots:
            select(n)
            hero, face = states[n]["guardian"], states[n]["facing"]
            estimate = {"same": face, "opposite": "LEFT" if face == "RIGHT" else "RIGHT"}.get(a.estimate, a.estimate)
            moves = {row["id"]: row for row in catalog if row["guardian"] == hero}
            if not moves or not re.fullmatch("[A-Z]+", hero):
                raise ValueError("unknown guardian")
            for trial in range(1, a.trials + 1):
                for move in a.moves or moves:
                    if not re.fullmatch("[a-zA-Z0-9_]+", move) or move not in moves:
                        raise ValueError("unknown move")
                    name = f"{n:02}-{trial:03}-{move}"
                    if name in done:
                        if done[name]["fixture"] != states[n] or done[name]["estimate"] != estimate:
                            raise ValueError("cannot resume with changed fixture or estimate")
                        continue
                    token = uuid.uuid4().hex
                    trigger = next((k for k, v in ACTIONS.items() if v == move), "R3")
                    capture = max(0.43, int(moves[move]["frames"]) / 60 + .11)
                    if move == "universal_special_du":
                        capture = .53
                    capture = max(capture, a.capture_ms / 1000)
                    sequence = (
                        f'[ "$(u GET_CONFIG_PARAM state_slot)" = "GET_CONFIG_PARAM state_slot {n}" ] || exit 1; '
                        'u LOAD_STATE; s=$(u GET_STATUS); '
                        f'if [ "$s" = "{PAUSED}" ]; then u PAUSE_TOGGLE; s=$(u GET_STATUS); fi; '
                        '[ "$s" = "GET_STATUS PLAYING mame,grdians" ] || exit 2; '
                        f'{BROADCAST} --es guardian {hero} --es move {move} --es estimate {estimate} '
                        f'--es requestLabel {token} --es trigger {trigger}; sleep {capture:.3f}; '
                        'u PAUSE_TOGGLE; sleep .06; s=$(u GET_STATUS); '
                        'if [ "$s" = "GET_STATUS PLAYING mame,grdians" ]; then sleep .15; '
                        'if [ "$(u GET_STATUS)" = "GET_STATUS PLAYING mame,grdians" ]; then u PAUSE_TOGGLE; fi; fi; '
                        'u GET_STATUS; echo; run-as retromacro.app cat files/last-execution.json; '
                        'echo; screencap -p')
                    header, signature, pixels = adb(sequence).partition(PNG)
                    if not signature or not pixels.endswith(b"IEND\xaeB\x60\x82") or PAUSED.encode() not in header:
                        raise RuntimeError("failed to load or pause game for " + name)
                    r = json.loads(header.strip().splitlines()[-1])
                    if r.get("sourceLabel") != token:
                        # A long animation can still be injecting when the screenshot was requested.
                        r = json.loads(adb("sleep .45; run-as retromacro.app cat files/last-execution.json"))
                    if r.get("sourceLabel") != token:
                        raise RuntimeError("stale report for " + name)
                    errors = verify(r)
                    if (r.get("guardian"), r.get("actionId"), r.get("facing"), r.get("followInput")) != (hero, move, estimate, True):
                        errors.append("unexpected hero, move or estimate")
                    frame = signature + pixels
                    (a.output / (name + ".png")).write_bytes(frame)
                    (a.output / (name + ".json")).write_text(json.dumps(r, indent=2), encoding="utf8")
                    rows.append(dict(name=name, fixture=states[n], estimate=estimate, errors=errors,
                                     sha256=hashlib.sha256(frame).hexdigest(), gameResult="UNVERIFIED"))
                    journal.write_text(json.dumps(rows, indent=2), encoding="utf8")
                    print(name, errors, flush=True)
    finally:
        (a.output / "results.json").write_text(json.dumps(rows, indent=2), encoding="utf8")
        select(initial)
    return int(any(row["errors"] for row in rows))


if __name__ == "__main__":
    raise SystemExit(main())
