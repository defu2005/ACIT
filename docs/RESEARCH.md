# Research and feasibility

[Open-source research](OPEN_SOURCE_RESEARCH.md) records examined versions, architecture, exclusions and validation gaps. [Code provenance](CODE_PROVENANCE.md) and the [reuse matrix](REUSE_MATRIX.md) map decisions to source files.

The [Android camera architecture](https://source.android.com/docs/core/camera) distinguishes in-process application APIs from CameraService and a camera provider. A separate provider requires system deployment and registration on a controlled AOSP build. Test seams belong in the owned application. ADB found no attached camera target in the Linux workspace.

iOS exposes media decoding, frame buffers, and public capture sessions through [AVFoundation](https://developer.apple.com/documentation/avfoundation), [Core Media](https://developer.apple.com/documentation/coremedia), [Core Video](https://developer.apple.com/documentation/corevideo), [VideoToolbox](https://developer.apple.com/documentation/videotoolbox), and [Metal](https://developer.apple.com/documentation/metal). ACIT uses app-level media source substitution. Camera HAL parity and simulator camera-device support require separate capability evidence. macOS camera extensions have a different platform contract.

The [compatibility matrix](COMPATIBILITY.md) keeps implementation, build, and runtime evidence distinct. GitLab, Codeberg, additional forks, wider issue and PR history, and unattended upstream builds remain outside the completed research.
