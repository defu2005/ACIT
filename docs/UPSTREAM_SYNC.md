# Upstream sync

When upgrading Gradle or Kotlin, pin the new version, verify the official distribution checksum, regenerate the Gradle Wrapper, and rebuild the app and instrumentation APKs. Run lint and cross-check the native libraries for both packaged ABIs. For FFmpeg updates, rerun CTest and compare delivered-frame hashes for the new packaged version. The decoded fixture hash can change across decoder versions.

Before adopting an upstream dependency, record its exact revision, dependency and license notice, build result, security boundary and device evidence in the research and provenance files. For Android or Apple SDK upgrades, rerun the on-platform media and background-stop tests.
