# Troubleshooting

| Symptom | Check |
| --- | --- |
| Gradle cannot download distributions or plugins | Check JDK CA trust and network access to Gradle, Google Maven and Maven Central. CI networks with managed TLS proxies need their standard trusted CA. |
| Android native build cannot configure | Check SDK location and installed CMake 3.22.1 and NDK 27.2.12479018. |
| Android reports “Cannot decode the selected image” or “Cannot open the selected video” | Check that the file opens in another app and that its type matches its contents. Select a readable image or video and tap Start to begin a new session. |
| Preview rate is below the requested FPS | Reduce resolution or frame rate. Android time-based seeking depends on codec and file keyframe spacing. |
| Emulator is offline or cannot accelerate | Check `emulator -accel-check`. For supported x86_64 hosts use KVM or the platform hypervisor. |
| Camera fixture fails | Confirm the AVD was started with the selected camera side, the fixture is a solid-red image or video, and CAMERA was granted to the debug app. |
| iOS build cannot find ACIT.xcodeproj | Run `xcodegen generate` from `ios/` using the documented Xcode toolchain. |
