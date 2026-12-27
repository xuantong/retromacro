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
