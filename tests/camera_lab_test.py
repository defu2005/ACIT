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
    def verify(self, label, *, service_found=True, virtual_id="v1000", build_type="userdebug"):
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
                    f"== Camera HAL device device@1.1/virtual/{virtual_id} (v1.1) static information: ==\n")
            self.assertEqual(command, "am")
            index = args.index("camera_id")
            self.assertEqual(args[index + 1], "v1000")
            return CompletedProcess([], 0,
                "INSTRUMENTATION_RESULT: stream=PASS: camera2 consumer camera=v1000 frames=3 "
                "center YUV=80,90,240 orientation=0 jpeg=640x480 decoded=true jpeg_RGB=250,0,0\n"
                "INSTRUMENTATION_CODE: -1\n")

        evidence = self.evidence_root / label
        with patch.object(check_camera_lab, "shell", side_effect=run_shell):
            check_camera_lab.verify("test-serial", "v1000", evidence, False, True)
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


if __name__ == "__main__":
    unittest.main()
