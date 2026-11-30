#!/usr/bin/env python3
"""Collect Camera2 evidence for a specific camera ID on a designated Android target."""

import argparse
from pathlib import Path
import re
import subprocess
import sys


def shell(serial, *args, timeout=20):
    return subprocess.run(
        ["adb", "-s", serial, "shell", *args],
        text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=timeout,
    )


def property_value(serial, name):
    result = shell(serial, "getprop", name)
    value = result.stdout.strip()
    if result.returncode != 0 or not value:
        raise RuntimeError(f"Cannot read {name} from {serial}: {result.stdout}")
    return value


def verify(serial, camera_id, evidence, require_userdebug):
    evidence.mkdir(parents=True, exist_ok=False)
    fingerprint = property_value(serial, "ro.build.fingerprint")
    build_type = property_value(serial, "ro.build.type")
    abi = property_value(serial, "ro.product.cpu.abi")
    (evidence / "environment.txt").write_text(
        f"fingerprint={fingerprint}\nbuild_type={build_type}\nabi={abi}\ncamera_id={camera_id}\n",
        encoding="utf-8",
    )
    if require_userdebug and build_type != "userdebug":
        raise RuntimeError(f"The configured lab target is {build_type}, expected userdebug.")

    result = shell(
        serial, "am", "instrument", "-w", "-r",
        "-e", "camera_api", "camera2", "-e", "camera_id", camera_id, "-e", "expect_red", "true",
        "org.acit.cameratest.test/org.acit.cameratest.CameraInstrumentation", timeout=150,
    )
    (evidence / "instrumentation.txt").write_text(result.stdout, encoding="utf-8")
    passed = re.search(r"^INSTRUMENTATION_CODE: -1$", result.stdout, re.MULTILINE)
    selected = re.search(
        rf"^(?:INSTRUMENTATION_RESULT: stream=)?PASS: camera2 consumer camera={re.escape(camera_id)} "
        r".*center YUV=[0-9,]+ .*jpeg=[0-9]+x[0-9]+ .*jpeg_RGB=[0-9,]+$",
        result.stdout, re.MULTILINE,
    )
    if result.returncode != 0 or not passed or not selected:
        raise RuntimeError(f"Camera {camera_id} did not pass the red YUV and JPEG checks. See {evidence}.")
    print(f"Camera {camera_id} passed red YUV and JPEG checks. Evidence: {evidence}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True, help="ADB serial for the authorized test target")
    parser.add_argument("--camera-id", required=True, help="Camera2 ID explicitly assigned for this test")
    parser.add_argument("--evidence", type=Path, required=True, help="New folder for the test result")
    parser.add_argument("--require-userdebug", action="store_true")
    args = parser.parse_args()
    if not re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9_.:/-]*", args.camera_id):
        parser.error("camera ID must use letters, digits, periods, underscores, colons, slashes or hyphens")
    try:
        verify(args.serial, args.camera_id, args.evidence, args.require_userdebug)
    except (OSError, RuntimeError, subprocess.TimeoutExpired) as failure:
        print(f"Camera check failed: {failure}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
