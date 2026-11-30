# iOS and iPadOS

The SwiftUI control target is configured for iOS/iPadOS 17 or newer. AVAssetReader delivers sequential video samples, ImageIO decodes still images with orientation, and Core Image converts to preview RGBA. The app uses security-scoped URLs from the system picker while a session is active. Generated and file-backed sources feed the shared C++ session.

The project manifest is checked in at `ios/project.yml`. XcodeGen generates the Xcode project. Simulator builds require Xcode on macOS. Physical devices also require a development team and valid signing. The source does not request camera permission or special camera entitlements. No Xcode build or runtime test has been performed in the Linux workspace.
