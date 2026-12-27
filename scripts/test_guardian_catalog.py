import csv
import unittest
from pathlib import Path

from audit_guardian_catalog import expected


class CatalogTests(unittest.TestCase):
    def test_two_orders_share_one_attack_press(self):
        row = {"id": "universal_special_lr", "relative": "true",
               "steps": "0,3,B;0,5,B+LEFT;0,1,B;0,5,B+RIGHT;0,1,B"}
        mapping = {"B": 54, "LEFT": 21, "RIGHT": 22}
        self.assertEqual([54, 22, 21, 22], [k for t, action, k in expected(row, "LEFT", mapping)
                                             if action == "DOWN"])
        self.assertEqual([54, 21, 22, 21], [k for t, action, k in expected(row, "RIGHT", mapping)
                                             if action == "DOWN"])

    def test_rou_rearms_only_from_build_18(self):
        row = {"guardian": "ROU", "id": "universal_special_lr", "relative": "true",
               "steps": "0,3,B;0,5,B+LEFT;0,1,B;0,5,B+RIGHT;0,1,B"}
        keys = dict(B=54, LEFT=21, RIGHT=22)
        for build, frames in [(15, 22), (17, 16), (18, 37)]:
            events = expected(row, "LEFT", keys, build)
            self.assertEqual(round(frames * 1e9 / 60), events[-1][0])
            self.assertEqual(2 if build == 18 else 1, sum(
                1 for _, act, key in events if key == 54 and act == "DOWN"))

    def test_explicit_delay_releases_all_keys(self):
        row = {"id": "dash", "relative": "true", "steps": "0,4,RIGHT;2,4,RIGHT"}
        self.assertEqual([(0, "DOWN", 21), (66666667, "UP", 21), (100000000, "DOWN", 21),
                          (166666667, "UP", 21)], expected(row, "LEFT", {"LEFT": 21}))

    def test_catalog_has_no_ambiguous_actions_or_broken_recipes(self):
        catalog = Path(__file__).resolve().parents[1] / "profiles/guardians.tsv"
        keys = dict(B=54, A=52, Y=29, LEFT=21, RIGHT=22, DOWN=20, UP=19, START=66)
        groups = {}
        with catalog.open(encoding="utf8") as source:
            for row in csv.DictReader(source, delimiter="\t"):
                ids = groups.setdefault(row["guardian"], set())
                self.assertNotIn(row["id"], ids)
                ids.add(row["id"])
                frames = sum(int(s.split(",")[0]) + int(s.split(",")[1]) for s in row["steps"].split(";"))
                self.assertEqual(frames, int(row["frames"]))
                for facing in ("LEFT", "RIGHT"):
                    events = expected(row, facing, keys)
                    self.assertGreater(len(events), 0)
                    self.assertLessEqual(events[-1][0], 5_000_000_000)
        self.assertEqual(8, len(groups))
        for ids in groups.values():
            self.assertTrue({"super", "universal_special_lr", "universal_special_du", "guard_attack_ab",
                             "guard_attack_ac", "attack_combo"}.issubset(ids))

class PairTests(unittest.TestCase):
    def test_controls_match_duration_of_same_and_alternating_pairs(self):
        from replay_guardian_pairs import plan, GAPS
        pairs = set()
        for first, second, capture, late in plan():
            pairs.add((first, second))
            self.assertEqual(late, GAPS[first] + capture)
        self.assertEqual(4, len(pairs))

    def test_combined_input_guard(self):
        from replay_guardian_pairs import valid_pair

        def report(index, trigger, request, start):
            return dict(sessionId="a", guardian="ZELDIA", requestId=index, trigger=trigger,
                        triggerNanos=request, startedNanos=start, followInput=True, facing="LEFT",
                        appBuildCode=15, outcome="COMPLETED_INPUT")

        control = report(1, "L1", 0, 1)
        data = [report(2, "L1", 0, 0), report(3, "R2", 100_000_000, 1_200_000_000)]

        def check():
            return valid_pair(data, control, "L1", "R2", "ZELDIA", "LEFT")

        self.assertTrue(check())
        data[1]["startedNanos"] -= 1
        self.assertFalse(check())
        data[1]["startedNanos"] += 1
        data[1]["sessionId"] = "b"
        self.assertFalse(check())
        data[1]["sessionId"] = "a"
        data[1]["requestId"] = 1
        self.assertFalse(check())
