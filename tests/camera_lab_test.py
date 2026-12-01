"""Host checks for provider and camera-ID evidence validation."""

from pathlib import Path
from subprocess import CompletedProcess
from tempfile import TemporaryDirectory
import sys
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "tools"))
import check_camera_lab


class CameraLabTest(unittest.TestCase):
    def verify(self, label, *, service_found=True, virtual_id="v1000", build_type="userdebug",
               baseline_camera_id=None, baseline_provider="internal", mapped_device_id=None,
               connected_camera_id="v1000", preexisting_connect=False, native_time=66_666_666,
               rgb="250,0,0"):
        properties = {
            "ro.build.fingerprint": "test/fingerprint",
            "ro.build.type": build_type,
            "ro.product.cpu.abi": "x86_64",
            "ro.product.model": "test model",
            "ro.build.version.sdk": "36",
        }

        fixture_captured = False

        def run_shell(serial, command, *args, **kwargs):
            nonlocal fixture_captured
            if command == "getprop":
                return CompletedProcess([], 0, properties[args[0]])
            if command == "service":
                self.assertEqual(args, (
                    "check", "android.hardware.camera.provider.ICameraProvider/virtual/0",
                ))
                status = "found" if service_found else "not found"
                return CompletedProcess([], 0, f"Service {args[1]}: {status}\n")
            if command == "dumpsys":
                connected = (
                    f"11-30 22:24:31 : CONNECT device {connected_camera_id} "
                    "client for package org.acit.cameratest (PID 4242)\n"
                    if mapped_device_id and (fixture_captured or preexisting_connect) else ""
                )
                return CompletedProcess([], 0,
                    "== Camera HAL device device@1.1/internal/v1000 (v1.1) static information: ==\n"
                    f"== Camera HAL device device@3.7/{baseline_provider}/0 (v3.7) static information: ==\n"
                    f"== Camera HAL device device@1.1/virtual/{virtual_id} (v1.1) static information: ==\n"
                    + connected)
            self.assertEqual(command, "am")
            camera_id = args[args.index("camera_id") + 1]
            expect_red = args[args.index("expect_red") + 1]
            identity = ""
            if mapped_device_id and "virtual_device_id" in args:
                self.assertEqual(args[args.index("virtual_device_id") + 1], str(mapped_device_id))
                self.assertEqual(camera_id, "0")
                self.assertEqual(expect_red, "true")
                fixture_captured = True
                identity = f"LAB: device_id={mapped_device_id} consumer_pid=4242\n"
            elif camera_id == "v1000":
                self.assertEqual(expect_red, "true")
            else:
                self.assertEqual(camera_id, baseline_camera_id)
                self.assertEqual(expect_red, "false")
            return CompletedProcess([], 0,
                f"INSTRUMENTATION_RESULT: stream=PASS: camera2 consumer camera={camera_id} 640x480 "
                f"frames=3 timestamp_ns=70000000 center YUV=80,90,240 native_sequence=2 "
                f"native_presentation_ns={native_time} preview_resumed_ns=200000000 "
                f"jpeg=640x480 jpeg_timestamp_ns=150000000 jpeg_RGB={rgb}\n"
                f"{identity}"
                "INSTRUMENTATION_CODE: -1\n")

        evidence = self.evidence_root / label
        with patch.object(check_camera_lab, "shell", side_effect=run_shell):
            check_camera_lab.verify("test-serial", "v1000", evidence, False, True, baseline_camera_id,
                                    mapped_device_id, "0" if mapped_device_id else None)
        return evidence

    def setUp(self):
        directory = TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.evidence_root = Path(directory.name)

    def test_collects_provider_registration_and_consumer_evidence(self):
        evidence = self.verify("valid")
        self.assertIn("sdk=36", (evidence / "environment.txt").read_text())
        self.assertTrue((evidence / "provider.txt").is_file())
        self.assertTrue((evidence / "camera-service.txt").is_file())
        self.assertTrue((evidence / "instrumentation.txt").is_file())

    def test_rejects_service_missing_even_when_adb_returns_zero(self):
        with self.assertRaisesRegex(RuntimeError, "provider is unavailable"):
            self.verify("missing", service_found=False)

    def test_rejects_camera_id_registered_to_another_provider(self):
        with self.assertRaisesRegex(RuntimeError, "absent from the virtual provider"):
            self.verify("wrong-id", virtual_id="v10001")
        self.assertFalse((self.evidence_root / "wrong-id" / "instrumentation.txt").exists())

    def test_requires_userdebug(self):
        with self.assertRaisesRegex(RuntimeError, "expected userdebug"):
            self.verify("user-build", build_type="user")

    def test_checks_nonvirtual_camera_after_the_fixture(self):
        evidence = self.verify("baseline", baseline_camera_id="0")
        self.assertIn("baseline_camera_id=0", (evidence / "environment.txt").read_text())
        self.assertIn("camera=0", (evidence / "instrumentation-baseline.txt").read_text())

    def test_rejects_a_virtual_camera_as_baseline(self):
        with self.assertRaisesRegex(RuntimeError, "absent from non-virtual providers"):
            self.verify("virtual-baseline", baseline_camera_id="0", baseline_provider="virtual")

    def test_rejects_the_fixture_id_as_baseline(self):
        with self.assertRaisesRegex(RuntimeError, "must differ"):
            self.verify("same-id", baseline_camera_id="v1000")

    def test_correlates_remapped_camera_by_the_consumers_pid(self):
        evidence = self.verify("mapped", mapped_device_id=5, baseline_camera_id="0")
        self.assertIn("consumer_camera_id=0", (evidence / "environment.txt").read_text())
        self.assertIn("device_id=5 consumer_pid=4242", (evidence / "instrumentation.txt").read_text())
        self.assertIn("CONNECT device v1000", (evidence / "camera-service-after-capture.txt").read_text())
        self.assertNotIn("LAB:", (evidence / "instrumentation-baseline.txt").read_text())

    def test_rejects_a_capture_from_the_wrong_hal_device(self):
        with self.assertRaisesRegex(RuntimeError, "opening HAL camera v1000"):
            self.verify("wrong-capture", mapped_device_id=5, connected_camera_id="0")

    def test_rejects_a_preexisting_connection_event(self):
        with self.assertRaisesRegex(RuntimeError, "opening HAL camera v1000"):
            self.verify("stale-capture", mapped_device_id=5, preexisting_connect=True)

    def test_rejects_invalid_native_timing(self):
        with self.assertRaisesRegex(RuntimeError, "did not pass"):
            self.verify("missing-time", native_time=0)

    def test_rejects_the_wrong_fixture_color_even_after_pass(self):
        with self.assertRaisesRegex(RuntimeError, "unexpected fixture pixels"):
            self.verify("wrong-color", rgb="0,0,250")


if __name__ == "__main__":
    unittest.main()
