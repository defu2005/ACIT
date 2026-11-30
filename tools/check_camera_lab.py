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


def verify(serial, camera_id, evidence, require_userdebug, require_aosp_provider=False, baseline_camera_id=None):
    if baseline_camera_id is not None and baseline_camera_id == camera_id:
        raise RuntimeError("The baseline camera ID must differ from the fixture camera ID.")
    evidence.mkdir(parents=True, exist_ok=False)
    properties = {
        "fingerprint": "ro.build.fingerprint",
        "build_type": "ro.build.type",
        "abi": "ro.product.cpu.abi",
        "model": "ro.product.model",
        "sdk": "ro.build.version.sdk",
    }
    environment = {key: property_value(serial, name) for key, name in properties.items()}
    environment["camera_id"] = camera_id
    if baseline_camera_id is not None:
        environment["baseline_camera_id"] = baseline_camera_id
    (evidence / "environment.txt").write_text(
        "".join(f"{name}={value}\n" for name, value in environment.items()),
        encoding="utf-8",
    )
    if (require_userdebug or require_aosp_provider) and environment["build_type"] != "userdebug":
        raise RuntimeError(f"The configured lab target is {environment['build_type']}, expected userdebug.")

    if require_aosp_provider:
        provider = "android.hardware.camera.provider.ICameraProvider/virtual/0"
        status = shell(serial, "service", "check", provider)
        (evidence / "provider.txt").write_text(status.stdout, encoding="utf-8")
        if status.returncode != 0 or f"Service {provider}: found" not in status.stdout.splitlines():
            raise RuntimeError(f"The upstream virtual camera provider is unavailable. See {evidence}.")
        camera_service = shell(serial, "dumpsys", "-t", "15", "media.camera")
        (evidence / "camera-service.txt").write_text(camera_service.stdout, encoding="utf-8")
        registered = re.search(
            rf"^== Camera HAL device device@[0-9]+\.[0-9]+/virtual/{re.escape(camera_id)} "
            r"\(v[0-9]+\.[0-9]+\) static information: ==$",
            camera_service.stdout, re.MULTILINE,
        )
        if camera_service.returncode != 0 or not registered:
            raise RuntimeError(f"Camera {camera_id} is absent from the virtual provider dump. See {evidence}.")
        if baseline_camera_id is not None:
            baseline = re.search(
                rf"^== Camera HAL device device@[0-9]+\.[0-9]+/(?!virtual/)[^/\s]+/{re.escape(baseline_camera_id)} "
                r"\(v[0-9]+\.[0-9]+\) static information: ==$",
                camera_service.stdout, re.MULTILINE,
            )
            if not baseline:
                raise RuntimeError(f"Baseline camera {baseline_camera_id} is absent from non-virtual providers.")

    check_capture(serial, camera_id, evidence / "instrumentation.txt", expect_red=True)
    if baseline_camera_id is not None:
        check_capture(serial, baseline_camera_id, evidence / "instrumentation-baseline.txt", expect_red=False)


def check_capture(serial, camera_id, log, expect_red):
    result = shell(
        serial, "am", "instrument", "-w", "-r",
        "-e", "camera_api", "camera2", "-e", "camera_id", camera_id,
        "-e", "expect_red", "true" if expect_red else "false",
        "org.acit.cameratest.test/org.acit.cameratest.CameraInstrumentation", timeout=150,
    )
    log.write_text(result.stdout, encoding="utf-8")
    passed = re.search(r"^INSTRUMENTATION_CODE: -1$", result.stdout, re.MULTILINE)
    selected = re.search(
        rf"^(?:INSTRUMENTATION_RESULT: stream=)?PASS: camera2 consumer camera={re.escape(camera_id)} "
        r".*center YUV=[0-9,]+ .*jpeg=[0-9]+x[0-9]+ .*jpeg_RGB=[0-9,]+$",
        result.stdout, re.MULTILINE,
    )
    fixture = "red " if expect_red else ""
    if result.returncode != 0 or not passed or not selected:
        raise RuntimeError(f"Camera {camera_id} did not pass the {fixture}YUV and JPEG checks. See {log}.")
    print(f"Camera {camera_id} passed {fixture}YUV and JPEG checks. Evidence: {log}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True, help="ADB serial for the authorized test target")
    parser.add_argument("--camera-id", required=True, help="Camera2 ID explicitly assigned for this test")
    parser.add_argument("--baseline-camera-id", help="Existing camera ID to capture after the fixture camera")
    parser.add_argument("--evidence", type=Path, required=True, help="New folder for the test result")
    parser.add_argument("--require-userdebug", action="store_true")
    parser.add_argument(
        "--require-aosp-provider", action="store_true",
        help="Require a userdebug image running the upstream AIDL virtual provider and save the camera service dump",
    )
    args = parser.parse_args()
    for camera_id in (args.camera_id, args.baseline_camera_id):
        if camera_id is not None and not re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9_.:/-]*", camera_id):
            parser.error("camera IDs must use letters, digits, periods, underscores, colons, slashes or hyphens")
    try:
        verify(args.serial, args.camera_id, args.evidence, args.require_userdebug, args.require_aosp_provider,
               args.baseline_camera_id)
    except (OSError, RuntimeError, subprocess.TimeoutExpired) as failure:
        print(f"Camera check failed: {failure}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
