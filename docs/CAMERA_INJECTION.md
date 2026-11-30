# Frame delivery

Android and iOS source code routes synthetic, image and video frames to the owned preview through the C++ session callback. The host contract is tested with synthetic bytes, local MP4 and PNG. Mobile source time and shared output time are separate. Looping resets input time and retains output sequence and time. The shared layout applies clockwise rotation, horizontal mirroring and aspect fit or centered crop to the configured RGBA output.

A stalled UI can discard preview frames. The producer has at most one queued preview and continues its own lifecycle. Medium-resolution video may decode below the target cadence on Android because its extractor uses time-based seeks.
