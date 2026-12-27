import unittest
import json
import subprocess
import sys
import tempfile
from pathlib import Path
from verify_execution_report import verify, verify_environment


def valid_report():
    return {"evidence": "input_injection_only", "outcome": "COMPLETED_INPUT", "requestedEvents": 2,
            "cleanupFailures": 0, "latenessBudgetNanos": 10, "maxLatenessNanos": 0,
            "events": [{"actualNanos": 0, "scheduledNanos": 0, "action": "DOWN", "keyCode": 54,
                        "accepted": True}, {"actualNanos": 20, "scheduledNanos": 20, "action": "UP",
                                            "keyCode": 54, "accepted": True}]}


class ReportTests(unittest.TestCase):
    def test_valid_input_does_not_require_or_invent_game_success(self):
        self.assertEqual([], verify(valid_report()))

    def test_failed_cleanup_is_rejected(self):
        report = valid_report()
        report["cleanupFailures"] = 1
        self.assertTrue(verify(report))

    def test_missing_event_is_rejected(self):
        report = valid_report()
        report["events"].pop()
        self.assertTrue(verify(report))

    def test_overrun_is_rejected_even_if_injection_was_accepted(self):
        report = valid_report()
        report["events"][1]["actualNanos"] = 35
        report["maxLatenessNanos"] = 15
        self.assertTrue(verify(report))

    def test_noncompleted_result_is_rejected(self):
        report = valid_report()
        report["outcome"] = "CANCELLED"
        self.assertTrue(verify(report))

    def test_injected_input_cannot_pass_the_game_gate_without_observation(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "report.json"
            path.write_text(json.dumps(valid_report()), encoding="utf-8")
            result = subprocess.run([sys.executable, str(Path(__file__).with_name("verify_execution_report.py")),
                                     str(path), "--require-game-success"], capture_output=True, text=True)
            self.assertEqual(1, result.returncode)
            self.assertFalse(json.loads(result.stdout)["gameMoveConfirmed"])

    def test_forged_game_result_in_injection_report_is_ignored(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "report.json"
            report = valid_report()
            report["gameResult"] = "MOVE_CONFIRMED"
            path.write_text(json.dumps(report), encoding="utf-8")
            result = subprocess.run([sys.executable, str(Path(__file__).with_name("verify_execution_report.py")),
                                     str(path), "--require-game-success"], capture_output=True, text=True)
            self.assertEqual(1, result.returncode)

    def test_unknown_environment_cannot_pass_game_verification(self):
        template = Path(__file__).resolve().parent.parent / "acceptance" / "environment.example.json"
        environment = json.loads(template.read_text(encoding="utf-8"))
        self.assertTrue(verify_environment(valid_report(), environment))


if __name__ == "__main__":
    unittest.main()
