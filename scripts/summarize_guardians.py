"""Export a shareable LB/RT summary after reviewing four separate 30-trial batches."""
import argparse
import hashlib
import json
from pathlib import Path

from verify_guardians_batch import audit, read


def summarize(folders):
    common = None
    ids = set()
    slots = {}
    batches = {}
    for folder in folders:
        failures = audit(folder)
        if failures:
            raise ValueError(f"{folder.name} failed: {failures}")
        summary = read(folder / "summary.json")
        env = read(folder / "environment.json")
        key = summary["trigger"] + "-" + summary["facing"]
        if key in batches:
            raise ValueError("duplicate trigger/facing")
        same = {k: env[k] for k in (
            "appBuildCode", "appVersion", "sessionId", "androidBuildFingerprint", "deviceModel",
            "retroArchVersion", "coreNameAndBuild", "romSetAndChecksum", "character", "stage",
            "intendedFps", "inputPath", "profileRevision", "runtimeSpeedAndSyncOptions")}
        same["recovery"] = summary["recovery"]
        if common is None:
            common = same
        if same != common:
            raise ValueError("batches must use the same build, session and environment")
        facing = summary["facing"]
        if slots.setdefault(facing, summary["sha256"]) != summary["sha256"]:
            raise ValueError("LB and RT must use the same state for a given facing")
        late = []
        for row in summary["trials"]:
            report = read(folder / f"{row['trial']:03}-1.json")
            if report["requestId"] in ids:
                raise ValueError("reused input record")
            ids.add(report["requestId"])
            late.append(report["maxLatenessNanos"])
        batches[key] = dict(confirmed=len(late), maxLatenessNanos=max(late),
                            captureMs=summary["captureMs"],
                            reviewSha256=hashlib.sha256((folder / "review.json").read_bytes()).hexdigest())
    if len(batches) != 4 or len(set(slots.values())) != 2:
        raise ValueError("four distinct LB/RT cases with separate left/right states required")
    return dict(schemaVersion=1, scope="fixed-state ADB single move only",
                appVersion=common["appVersion"], appBuildCode=common["appBuildCode"],
                profileRevision=common["profileRevision"], recovery=common["recovery"],
                fixture="../docs/GUARDIANS_REPLAY.md", stateSha256=slots, batches=batches)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folders", nargs=4, type=Path)
    print(json.dumps(summarize(parser.parse_args().folders), indent=2, sort_keys=True))
