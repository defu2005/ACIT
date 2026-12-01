#!/usr/bin/env python3
"""Run the installed ACIT soak instrumentation and preserve its host evidence."""

import argparse
from datetime import datetime, timezone
from decimal import Decimal
import json
from pathlib import Path
import re
import shlex
import subprocess
import sys

from check_camera_lab import property_value, shell


def installed_apks(serial, package):
    try:
        listing = shell(serial, "pm", "path", "--user", "current", package)
    except subprocess.TimeoutExpired:
        return {"error": "Package Manager did not respond in time."}
    paths = [line.removeprefix("package:") for line in listing.stdout.splitlines() if line.startswith("package:/")]
    if listing.returncode != 0 or not paths:
        return {"error": "Package Manager did not report an installed APK path."}

    files = []
    for path in paths:
        entry = {"path": path}
        try:
            checksum = shell(serial, "sha256sum", shlex.quote(path))
            digest = re.match(r"^([0-9a-fA-F]{64})\s", checksum.stdout)
            if checksum.returncode == 0 and digest:
                entry["sha256"] = digest[1].lower()
            else:
                entry["error"] = "The ADB shell could not hash this APK."
        except subprocess.TimeoutExpired:
            entry["error"] = "The APK checksum command timed out."
        files.append(entry)
    return {"files": files}


def run(serial, seconds, evidence):
    evidence.mkdir(parents=True, exist_ok=False)
    env = {
        name: property_value(serial, name) for name in (
            "ro.build.fingerprint", "ro.product.model", "ro.product.cpu.abi", "ro.build.version.sdk",
        )
    }
    command = [
        "adb", "-s", serial, "shell", "am", "instrument", "-w", "-r",
        "-e", "soak_seconds", str(seconds), "org.acit.test/org.acit.FrameDeliveryInstrumentation",
    ]
    revision = subprocess.run(
        ["git", "rev-parse", "HEAD"], cwd=Path(__file__).resolve().parents[1],
        capture_output=True, text=True, check=True, timeout=10,
    ).stdout.strip()
    environment = {
        "device": env, "host_checkout": revision, "command": command,
        "installed_apks": {package: installed_apks(serial, package) for package in ("org.acit", "org.acit.test")},
        "started_utc": datetime.now(timezone.utc).isoformat(),
    }
    (evidence / "environment.json").write_text(json.dumps(environment, indent=2) + "\n", encoding="utf-8")

    log = evidence / "instrumentation.txt"
    with log.open("wb") as stream, (evidence / "checkpoints.txt").open("wb") as checkpoints:
        collector = subprocess.Popen(
            ["adb", "-s", serial, "logcat", "-T", "1", "-s", "ACITSoak:I", "*:S"],
            stdout=checkpoints, stderr=subprocess.STDOUT,
        )
        try:
            result = subprocess.run(command, stdout=stream, stderr=subprocess.STDOUT, timeout=seconds + 180)
        finally:
            collector.terminate()
            try:
                collector.wait(timeout=5)
            except subprocess.TimeoutExpired:
                collector.kill()
                collector.wait()

    output = log.read_text(encoding="utf-8", errors="replace")
    report = completed_soak(output, seconds)
    if result.returncode != 0 or report is None:
        raise RuntimeError(f"Android soak did not report completion. See {log}")
    (evidence / "summary.txt").write_text(report + "\n", encoding="utf-8")
    print(report)


def completed_soak(output, seconds):
    codes = list(re.finditer(r"^INSTRUMENTATION_CODE: (-?[0-9]+)$", output, re.MULTILINE))
    reports = list(re.finditer(
        rf"^SOAK: android seconds={seconds} frames=(?P<frames>[0-9]+) elapsed_ms=(?P<elapsed>[0-9]+\.[0-9]+) "
        r"startup_ms=[0-9]+\.[0-9]+ max_callback_gap_ms=(?P<max_gap>[0-9]+\.[0-9]+) "
        r"checkpoints=(?P<checkpoints>[0-9]+) "
        r"restart_startup_ms=[0-9]+\.[0-9]+(?:,[0-9]+\.[0-9]+){2}(?: [^\r\n]*)?$",
        output, re.MULTILINE,
    ))
    if len(codes) != 1 or codes[0][1] != "-1" or len(reports) != 1:
        return None
    report = reports[0]
    if report.end() >= codes[0].start():
        return None
    frames = int(report["frames"])
    elapsed_ms = Decimal(report["elapsed"])
    checkpoint_count = int(report["checkpoints"])
    max_gap_ms = Decimal(report["max_gap"])
    if frames < 3 or elapsed_ms < seconds * 1000:
        return None
    if checkpoint_count > frames or (seconds >= 60 and checkpoint_count == 0):
        return None
    # Both durations are rounded to a tenth of a millisecond by instrumentation.
    rounding_ms = Decimal("0.1")
    gap_bound = max_gap_ms + rounding_ms
    if elapsed_ms > (frames - 1) * gap_bound + rounding_ms:
        return None
    # Instrumentation emits a checkpoint on the first callback after each 60-second deadline.
    if elapsed_ms > (checkpoint_count + 1) * (60_000 + gap_bound) + rounding_ms:
        return None
    return report.group(0)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    source = parser.add_mutually_exclusive_group(required=True)
    source.add_argument("--serial", help="ADB serial of the authorized test device")
    source.add_argument("--validate-log", type=Path, help="Validate existing instrumentation output without ADB")
    parser.add_argument("--seconds", type=int, default=86_400)
    parser.add_argument("--evidence", type=Path, help="New evidence directory when running on a device")
    args = parser.parse_args()
    if not 1 <= args.seconds <= 86_400:
        parser.error("--seconds must be between 1 and 86400")
    if (args.serial is not None) != (args.evidence is not None):
        parser.error("--evidence is required with --serial and unavailable with --validate-log")
    try:
        if args.validate_log is not None:
            output = args.validate_log.read_text(encoding="utf-8", errors="replace")
            report = completed_soak(output, args.seconds)
            if report is None:
                raise RuntimeError(f"No complete Android soak report in {args.validate_log}")
            print(report)
        else:
            run(args.serial, args.seconds, args.evidence)
    except (OSError, RuntimeError, subprocess.SubprocessError) as failure:
        print(f"Soak evidence failed: {failure}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
