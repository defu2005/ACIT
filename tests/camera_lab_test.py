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
               baseline_camera_id=None, baseline_provider="internal"):
        properties = {
            "ro.build.fingerprint": "test/fingerprint",
            "ro.build.type": build_type,
            "ro.product.cpu.abi": "x86_64",
            "ro.product.model": "test model",
            "ro.build.version.sdk": "36",
        }

        def run_shell(serial, command, *args, **kwargs):
            if command == "getprop":
                return CompletedProcess([], 0, properties[args[0]])
            if command == "service":
                self.assertEqual(args, (
                    "check", "android.hardware.camera.provider.ICameraProvider/virtual/0",
                ))
                status = "found" if service_found else "not found"
                return CompletedProcess([], 0, f"Service {args[1]}: {status}\n")
            if command == "dumpsys":
                return CompletedProcess([], 0,
                    "== Camera HAL device device@1.1/internal/v1000 (v1.1) static information: ==\n"
                    f"== Camera HAL device device@3.7/{baseline_provider}/0 (v3.7) static information: ==\n"
                    f"== Camera HAL device device@1.1/virtual/{virtual_id} (v1.1) static information: ==\n")
            self.assertEqual(command, "am")
            camera_id = args[args.index("camera_id") + 1]
            expect_red = args[args.index("expect_red") + 1]
            if camera_id == "v1000":
                self.assertEqual(expect_red, "true")
            else:
                self.assertEqual(camera_id, baseline_camera_id)
                self.assertEqual(expect_red, "false")
            return CompletedProcess([], 0,
                f"INSTRUMENTATION_RESULT: stream=PASS: camera2 consumer camera={camera_id} frames=3 "
                "center YUV=80,90,240 orientation=0 jpeg=640x480 decoded=true jpeg_RGB=250,0,0\n"
                "INSTRUMENTATION_CODE: -1\n")

        evidence = self.evidence_root / label
        with patch.object(check_camera_lab, "shell", side_effect=run_shell):
            check_camera_lab.verify("test-serial", "v1000", evidence, False, True, baseline_camera_id)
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


if __name__ == "__main__":
    unittest.main()
