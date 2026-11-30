import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "tools"))
from run_android_soak import completed_soak


class AndroidSoakEvidenceTest(unittest.TestCase):
    report = "SOAK: android seconds=65 frames=1951 elapsed_ms=65000.0 max_callback_gap_ms=61.5 checkpoints=1"

    def test_accepts_requested_duration_and_one_successful_exit(self):
        log = self.report + "\nINSTRUMENTATION_CODE: -1\n"
        self.assertEqual(completed_soak(log, 65), self.report)
        self.assertIsNone(completed_soak(log, 86_400))

    def test_rejects_truncated_or_failed_run(self):
        self.assertIsNone(completed_soak(self.report, 65))
        self.assertIsNone(completed_soak(self.report + "\nINSTRUMENTATION_CODE: 0\n", 65))
        log = self.report + "\nINSTRUMENTATION_CODE: -1\nINSTRUMENTATION_CODE: 0\n"
        self.assertIsNone(completed_soak(log, 65))

    def test_rejects_short_elapsed_time_and_incomplete_start(self):
        log = self.report + "\nINSTRUMENTATION_CODE: -1\n"
        self.assertIsNone(completed_soak(log.replace("65000.0", "64999.9"), 65))
        self.assertIsNone(completed_soak(log.replace("frames=1951", "frames=2"), 65))


if __name__ == "__main__":
    unittest.main()
