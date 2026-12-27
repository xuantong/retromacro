import csv
import json
import unittest
from pathlib import Path
from audit_guardian_motion import compare
from guardian_motion import split_frames, PNG, END


class MotionTest(unittest.TestCase):
    def test_visual_review_inventory(self):
        root = Path(__file__).resolve().parents[1]
        with (root / "acceptance/guardian-visual.tsv").open(encoding="utf8") as f:
            observations = list(csv.DictReader(f, delimiter="\t"))
        self.assertEqual(281, len({(r["guardian"], r["id"]) for r in observations}))
        for row in observations:
            self.assertRegex(row["frameSHA256"], "^[0-9a-f]{64}$")
            self.assertIn(row["build15Observation"], {"POSE_VISIBLE", "INCONCLUSIVE", "INPUT_BLOCKED"})

    def test_motion_matrix_has_all_controls_and_no_promoted_failures(self):
        root = Path(__file__).resolve().parents[1]
        runs = json.loads((root / "acceptance/guardian-motion.json").read_text())["runs"]
        for group in runs.values():
            for record in group.values():
                if record["gameResult"] == "VISIBLE":
                    self.assertFalse(record["inputErrors"] or record["visualIssues"])
                self.assertRegex(record["frameSet"], "^[0-9a-f]{64}$")
        final = {**runs["rearm"], **runs["final-q"]}
        for slot in (3, 4, 6, 7, 10, 11, 13, 14, 15):
            for case in ("L1", "R2", "L1+L1", "L1+R2", "R2+L1", "R2+R2"):
                row = final[f"{slot:02}-01-{case}"]
                self.assertEqual(18, row["build"])
                self.assertNotEqual("UNREVIEWED", row["gameResult"])

    def test_binary_stream_preserves_order(self):
        frames = [PNG + bytes([i]) + END for i in range(2)]
        self.assertEqual((frames, ["PAUSED"]), split_frames(b"".join(frames) + b"PAUSED\n", 2))

    def test_missing_or_partial_frame_rejected(self):
        for raw in (b"", b"noise" + PNG + END, PNG + b"partial"):
            with self.assertRaises(ValueError):
                split_frames(raw, 1)

    def test_two_spends_are_not_a_move_verdict(self):
        controls = [[9.6, 7.7], [7.7, 9.6]]
        self.assertEqual("EXTRA_SPEND", compare([9.6, 7.7, 5.8], controls))
        self.assertEqual("NO_CLEAR_SECOND_SPEND", compare([7.7, 9.6, 7.7], controls))
        self.assertEqual("NO_CONTROL", compare([5.8], controls[:1]))
        self.assertEqual("CONDITIONAL_OR_UNCALIBRATED", compare([5.8], [[9.6], [7.7]]))
