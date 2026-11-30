"""Compare FFmpeg-decoded video and still image frames at the downstream consumer."""
import hashlib
from pathlib import Path
import subprocess
import sys
import tempfile


def main():
    ffmpeg, consumer = sys.argv[1:]
    width, height, fps = 96, 64, 30
    command = [ffmpeg, "-hide_banner", "-loglevel", "error", "-threads", "1",
               "-filter_threads", "1"]
    with tempfile.TemporaryDirectory() as directory:
        root = Path(directory)
        for name, encoder, frames in [
            ("fixture.mp4", ["-c:v", "mpeg4"], 12),
            ("fixture.png", ["-c:v", "png"], 1),
        ]:
            path = root / name
            subprocess.run(command + ["-f", "lavfi", "-i",
                                      f"testsrc2=size={width}x{height}:rate={fps}",
                                      "-frames:v", str(frames), *encoder, str(path)], check=True)
            formats = ["rgba", "bgra", "nv12", "nv21", "yuv420p"] if frames > 1 else ["rgba"]
            for pixel_format in formats:
                decoded = subprocess.check_output(command + ["-i", str(path), "-pix_fmt", pixel_format,
                                                             "-f", "rawvideo", "-"])
                pixels = width * height
                frame_size = pixels * 4 if pixel_format in ("rgba", "bgra") else pixels * 3 // 2
                assert len(decoded) == frame_size * frames
                if frames > 1:
                    assert decoded[:frame_size] != decoded[-frame_size:]
                arguments = [consumer, str(width), str(height), str(fps)]
                if pixel_format != "rgba":
                    arguments.append(pixel_format)
                result = subprocess.run(arguments, input=decoded, capture_output=True, check=True)
                assert result.stdout == decoded
                assert result.stderr == f"{frames} frames delivered\n".encode()
                truncated = subprocess.run(arguments, input=decoded[:-1], capture_output=True)
                assert truncated.returncode == 1
                assert b"inside a frame" in truncated.stderr
                print(f"{name}: {frames} {pixel_format} frames {hashlib.sha256(decoded).hexdigest()}")


if __name__ == "__main__":
    main()
