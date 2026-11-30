#!/usr/bin/env python3
"""Measure local decoded-frame throughput through the native downstream consumer."""

import argparse
import json
from pathlib import Path
import subprocess
import time


def resolution(value):
    width, separator, height = value.partition("x")
    if not separator or not width.isdecimal() or not height.isdecimal():
        raise argparse.ArgumentTypeError("Expected WIDTHxHEIGHT")
    dimensions = int(width), int(height)
    if any(not 1 <= dimension <= 8192 for dimension in dimensions):
        raise argparse.ArgumentTypeError("Dimensions must be between 1 and 8192")
    return dimensions


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("build", type=Path)
    parser.add_argument("--ffmpeg", default="ffmpeg")
    parser.add_argument("--size", type=resolution, default=(1280, 720))
    parser.add_argument("--fps", type=int, choices=range(1, 241), default=30, metavar="[1–240]")
    parser.add_argument("--frames", type=int, default=300)
    args = parser.parse_args()
    if args.frames <= 0:
        parser.error("--frames must be positive")
    width, height = args.size
    command = [
        args.ffmpeg, "-hide_banner", "-loglevel", "error", "-threads", "1", "-filter_threads", "1",
        "-f", "lavfi", "-i", f"testsrc2=size={width}x{height}:rate={args.fps}",
        "-frames:v", str(args.frames), "-pix_fmt", "rgba", "-f", "rawvideo", "-",
    ]
    start = time.perf_counter()
    with subprocess.Popen(command, stdout=subprocess.PIPE) as producer:
        with producer.stdout:
            sink = subprocess.run(
                [str(args.build.resolve() / "acit_frame_consumer"), str(width), str(height), str(args.fps)],
                stdin=producer.stdout, stdout=subprocess.DEVNULL, stderr=subprocess.PIPE,
                text=True, check=True,
            )
        if producer.wait() != 0:
            raise SystemExit("FFmpeg fixture generation failed")
    elapsed = time.perf_counter() - start
    if sink.stderr.strip() != f"{args.frames} frames delivered":
        raise SystemExit(f"Unexpected downstream frame count: {sink.stderr}")
    print(json.dumps({
        "width": width, "height": height, "input_fps": args.fps, "frames": args.frames,
        "elapsed_seconds": round(elapsed, 3), "throughput_fps": round(args.frames / elapsed, 2),
        "undelivered": 0,
    }))


if __name__ == "__main__":
    main()
