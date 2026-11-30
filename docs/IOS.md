# iOS and iPadOS

The SwiftUI control target is configured for iOS/iPadOS 17 or newer. AVAssetReader delivers sequential video samples, ImageIO decodes still images with orientation, and Core Image converts to preview RGBA. The app uses security-scoped URLs from the system picker while a session is active. Generated and file-backed sources feed the shared C++ session.

The project manifest is checked in at `ios/project.yml`. XcodeGen generates the Xcode project. Simulator builds require Xcode on macOS. Physical devices also require a development team and valid signing. The hosted simulator passed all four media tests at `b576e03`. The physical-camera XCTest uses the app as its test host and requests camera access when run on a device. Normal playback uses files or synthetic input. [Hosted run](https://github.com/defu2005/ACIT/actions/runs/46393237055)

CI also builds the unsigned arm64 device app and hardware test bundle against the iOS SDK. The device-build artifact includes its Xcode log, Mach-O target reports and an archive checksum. Installation and hardware runtime require a signed build on a provisioned device. [Build guide](BUILD.md#ios)

On a signed physical device, run `HardwareCameraTests` from the ACIT Xcode scheme and grant camera access on first use. The front and rear streaming cases check three BGRA frames at the native consumer. A separate rear case takes a JPEG, records one second of silent video, then decodes both files and reads video timing and a center pixel. XCTest attaches summary evidence and removes the temporary movie. The simulator skips the hardware cases. Physical-device results remain pending.
