import unittest
from verify_guardians_batch import check_move


class MoveTests(unittest.TestCase):
    def setUp(self):
        self.report = dict(keyMap=dict(B=54, LEFT=21, RIGHT=22, DOWN=20, UP=19),
                           events=[dict(action=a, keyCode=k) for a, k in zip(
                               ["DOWN", "DOWN", "UP", "DOWN", "UP", "UP"], [54, 21, 21, 22, 22, 54])])

    def test_opposite_facing_fails_even_with_valid_key_pairs(self):
        self.assertTrue(check_move(self.report, "L1", "RIGHT"))
        self.assertFalse(check_move(self.report, "L1", "LEFT"))

    def test_vertical_never_mirrors(self):
        for event, code in zip(self.report["events"][1:5], [20, 20, 19, 19]):
            event["keyCode"] = code
        for facing in ("LEFT", "RIGHT"):
            self.assertTrue(check_move(self.report, "R2", facing))

    def test_release_before_second_direction_is_rejected(self):
        events = self.report["events"]
        events.insert(3, events.pop())
        self.assertFalse(check_move(self.report, "L1", "RIGHT"))

class ReviewTests(unittest.TestCase):
    def test_template_cannot_certify_or_overwrite_review(self):
        from pathlib import Path
        import json
        import tempfile
        from verify_guardians_batch import prepare_review
        with tempfile.TemporaryDirectory() as d:
            folder = Path(d)
            (folder / "summary.json").write_text(json.dumps({
                "trials": [dict(trial=1, delayMs=0, frameSha256="a" * 64)]}))
            (folder / "001-1.json").write_text(json.dumps({
                "sessionId": "one", "requestId": 1, "caseId": "case", "gameResult": "MOVE_CONFIRMED"}))
            prepare_review(folder)
            obs = json.loads((folder / "review.json").read_text())[0]
            self.assertEqual("UNVERIFIED", obs["result"])
            self.assertFalse(obs["preconditionsConfirmed"])
            self.assertEqual("", obs["actualFacing"])
            with self.assertRaises(FileExistsError):
                prepare_review(folder)

    def test_double_press_requires_separate_review(self):
        from pathlib import Path
        import json
        import tempfile
        from verify_guardians_batch import prepare_review
        with tempfile.TemporaryDirectory() as d:
            folder = Path(d)
            (folder / "summary.json").write_text(json.dumps({"trials": [dict(delayMs=100)]}))
            with self.assertRaises(ValueError):
                prepare_review(folder)

class SuiteTests(unittest.TestCase):
    def test_incomplete_suite_is_rejected(self):
        from summarize_guardians import summarize
        with self.assertRaises(ValueError):
            summarize([])

    def test_negative_control_is_not_an_ordinary_trial(self):
        from pathlib import Path
        import tempfile
        from verify_guardians_batch import audit
        with tempfile.TemporaryDirectory() as d:
            folder = Path(d)
            (folder / "summary.json").write_text('{"trigger":"L1","facing":"LEFT","oppositeControl":true}')
            (folder / "environment.json").write_text('{}')
            (folder / "review.json").write_text('[]')
            with self.assertRaisesRegex(ValueError, "negative controls"):
                audit(folder)
