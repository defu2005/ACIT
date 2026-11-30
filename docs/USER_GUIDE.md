# User guide

1. Select **Frame delivery** and choose an image, a local video, or the synthetic test pattern. **Camera emulation** uses the in-app synthetic pattern.
2. Choose output resolution and target frame rate. Enable **Loop video** for repeated playback. Use **Rotation**, **Mirror horizontally**, or **Crop to fill** to adjust the delivered frame. The default fits the frame inside the output.
3. Select **Start**. The preview and diagnostics show the delivered image, frame sequence, media time and preview drops.
4. Use **Pause** or **Resume** to control delivery. **Stop** clears the preview and releases the source. Moving the app to the background stops the session.

During playback, change **Resolution** or **Target frame rate** and tap **Restart with output settings**. The new session opens the same source from the beginning. Its frame sequence and media time reset to zero.

When Android recreates the control activity, it restores your selected source, backend and output settings. Tap **Start** to open a new session with those settings.

## Backend availability

The backend picker shows the app's startable playback routes and the prerequisites for external test backends. Frame delivery accepts a local image, video or synthetic pattern. Camera emulation always supplies the synthetic pattern. Both app routes expose RGBA8888 and the supported resolution and frame-rate presets. The camera API adapters run in the separate Android camera-test APK or the signed iOS XCTest host. AOSP HAL checks require a registered lab provider. iOS has no public HAL provider interface.
