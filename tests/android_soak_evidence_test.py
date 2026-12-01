import sys
import unittest
from pathlib import Path
from subprocess import CompletedProcess, TimeoutExpired
from unittest.mock import call, patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "tools"))
from run_android_soak import completed_soak, installed_apks


class AndroidSoakEvidenceTest(unittest.TestCase):
    report = (
        "SOAK: android seconds=65 frames=1951 elapsed_ms=65000.0 startup_ms=2.6 "
        "max_callback_gap_ms=61.5 checkpoints=1 restart_startup_ms=1.9,2.0,2.0 "
        "cpu_ms=853 pss_kib_before=97953 pss_kib_after=101685 peak_sampled_pss_kib=101685"
    )

    def test_accepts_requested_duration_and_one_successful_exit(self):
        log = self.report + "\nINSTRUMENTATION_CODE: -1\n"
        self.assertEqual(completed_soak(log, 65), self.report)
        self.assertIsNone(completed_soak(log, 86_400))

    def test_rejects_truncated_or_failed_run(self):
        self.assertIsNone(completed_soak(self.report, 65))
        self.assertIsNone(completed_soak(self.report + "\nINSTRUMENTATION_CODE: 0\n", 65))
        log = self.report + "\nINSTRUMENTATION_CODE: -1\nINSTRUMENTATION_CODE: 0\n"
        self.assertIsNone(completed_soak(log, 65))
        self.assertIsNone(completed_soak("INSTRUMENTATION_CODE: -1\n" + self.report, 65))

    def test_rejects_short_elapsed_time_and_incomplete_start(self):
        log = self.report + "\nINSTRUMENTATION_CODE: -1\n"
        self.assertIsNone(completed_soak(log.replace("65000.0", "64999.9"), 65))
        self.assertIsNone(completed_soak(log.replace("frames=1951", "frames=2"), 65))

    def test_requires_three_restarts_and_periodic_evidence_for_long_runs(self):
        log = self.report + "\nINSTRUMENTATION_CODE: -1\n"
        self.assertIsNone(completed_soak(log.replace("1.9,2.0,2.0", "1.9,2.0"), 65))
        self.assertIsNone(completed_soak(log.replace("1.9,2.0,2.0", "1.9,2.0,2.0,2.0"), 65))
        no_checkpoint = log.replace("checkpoints=1", "checkpoints=0")
        self.assertIsNone(completed_soak(no_checkpoint, 65))
        short = no_checkpoint.replace("seconds=65", "seconds=8").replace("elapsed_ms=65000.0", "elapsed_ms=8000.0")
        self.assertEqual(completed_soak(short, 8), short.splitlines()[0])

    def test_rejects_impossible_frame_and_checkpoint_counts(self):
        log = self.report + "\nINSTRUMENTATION_CODE: -1\n"
        self.assertIsNone(completed_soak(log.replace("frames=1951", "frames=3"), 65))
        self.assertIsNone(completed_soak(log.replace("checkpoints=1", "checkpoints=1952"), 65))
        day = log.replace("seconds=65", "seconds=86400").replace("elapsed_ms=65000.0", "elapsed_ms=86400000.0")
        day = day.replace("frames=1951", "frames=2580001")
        self.assertIsNone(completed_soak(day, 86_400))
        complete = day.replace("checkpoints=1", "checkpoints=1439")
        self.assertEqual(completed_soak(complete, 86_400), complete.splitlines()[0])


class InstalledApkEvidenceTest(unittest.TestCase):
    def test_captures_each_apk_and_does_not_confuse_failures_with_checksums(self):
        base = "/data/app/org.acit/base.apk"
        split = "/data/app/org.acit/split test.apk"
        digest = "AB" * 32
        responses = [
            CompletedProcess([], 0, f"package:{base}\npackage:{split}\n"),
            CompletedProcess([], 0, f"{digest}  {base}\n"),
            CompletedProcess([], 1, "Permission denied\n"),
        ]
        with patch("run_android_soak.shell", side_effect=responses) as adb:
            self.assertEqual(installed_apks("target", "org.acit"), {"files": [
                {"path": base, "sha256": digest.lower()},
                {"path": split, "error": "The ADB shell could not hash this APK."},
            ]})
        self.assertEqual(adb.call_args_list, [
            call("target", "pm", "path", "--user", "current", "org.acit"),
            call("target", "sha256sum", base),
            call("target", "sha256sum", f"'{split}'"),
        ])

    def test_records_package_manager_timeout(self):
        with patch("run_android_soak.shell", side_effect=TimeoutExpired(["adb"], 20)):
            self.assertIn("error", installed_apks("target", "org.acit.test"))


if __name__ == "__main__":
    unittest.main()
