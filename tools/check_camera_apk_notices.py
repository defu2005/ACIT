"""Compare standalone camera APK notices with the source files used to build it."""

import argparse
from pathlib import Path
from zipfile import ZipFile


def verify(apk):
    root = Path(__file__).resolve().parents[1]
    camera = root / "android/camera-test/src/main/assets/licenses"
    playback = root / "android/app/src/main/assets/licenses"
    sources = {name: camera / name for name in (
        "COMPONENTS.txt", "runtime-components.txt", "androidx/LICENSE.txt", "coroutines/NOTICE.txt",
    )}
    for name in ("Apache-2.0.txt", "LLVM-libcxx.txt"):
        sources[name] = root / "docs/licenses" / name
    for name in ("kotlin/COPYRIGHT.txt", "kotlin/LICENSE.txt", "kotlin/boost_LICENSE.txt",
                 "kotlin/threetenbp_license.txt", "libyuv/LICENSE", "libyuv/PATENTS"):
        sources[name] = playback / name
    with ZipFile(apk) as archive:
        entries = archive.namelist()
        for name, source in sorted(sources.items()):
            entry = f"assets/licenses/{name}"
            if entries.count(entry) != 1 or archive.read(entry) != source.read_bytes():
                raise ValueError(f"Missing, duplicate or mismatched APK notice: {entry}")
    print(f"Verified {len(sources)} camera APK notice files in {apk.name}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    verify(parser.parse_args().apk)
