#!/usr/bin/env python3
"""Launch a dedicated Android Emulator AVD with an official camera source."""
import argparse
import os
from pathlib import Path
import shutil
import subprocess


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("avd", help="Dedicated AVD name")
    parser.add_argument("--side", choices=["back", "front"], default="back")
    source = parser.add_mutually_exclusive_group()
    source.add_argument("--image", type=Path)
    source.add_argument("--video", type=Path)
    parser.add_argument("--headless", action="store_true")
    parser.add_argument("--software", action="store_true", help="Try booting without KVM")
    args = parser.parse_args()

    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    binary = shutil.which("emulator")
    if not binary and sdk:
        staged = Path(sdk) / "emulator" / ("emulator.exe" if os.name == "nt" else "emulator")
        if staged.is_file():
            binary = str(staged)
    if not binary:
        parser.error("Android Emulator is required in PATH or ANDROID_HOME")
    cameras = subprocess.run([binary, f"-help-camera-{args.side}"],
                             capture_output=True, text=True, check=True)
    documented = cameras.stdout + cameras.stderr
    mode = "emulated"
    file = args.image or args.video
    if file:
        if not file.is_file():
            parser.error(f"Camera source does not exist: {file}")
        prefix = "imagefile:" if args.image else "videofile:"
        if prefix not in documented:
            parser.error(f"The installed emulator does not advertise {prefix}")
        mode = prefix + str(file.resolve())
    elif "emulated" not in documented:
        parser.error("The installed emulator does not advertise software camera emulation")

    command = [binary, "-avd", args.avd, f"-camera-{args.side}", mode,
               "-no-snapshot-load", "-no-snapshot-save"]
    if args.headless:
        command += ["-no-window", "-no-audio", "-gpu", "swiftshader_indirect"]
    if args.software:
        command += ["-accel", "off"]
    raise SystemExit(subprocess.call(command))


if __name__ == "__main__":
    main()
