# Frame delivery

Android and iOS source code routes synthetic, image and video frames to the owned preview through the C++ session callback. The host contract is tested with synthetic bytes, local MP4 and PNG. Mobile source time and shared output time are separate. Looping resets input time and retains output sequence and time. The shared layout applies clockwise rotation, horizontal mirroring and aspect fit or centered crop to the configured RGBA output.

A stalled UI can discard preview frames. The producer has at most one queued preview and continues its own lifecycle. Android video playback prefers `MediaExtractor` and `MediaCodec` with sequential decoded PTS and two reusable RGBA bitmaps. libyuv converts the flexible YUV input. The compatibility reader uses time-based seeks for unsupported formats or decoder errors.

Both still-image decoders preserve source aspect ratio before the shared fit/fill transform. The PNG fixture checks green at the center in both modes, black at the edge in fit mode and green at the same edge in fill mode.

The iOS playback engine also accepts a synchronous `FrameSink` at the native output boundary. An owned caller can use `Playback.deliver` for headless delivery or pass a sink to `Playback.frames` to receive the same output as the preview. The sink may inspect the borrowed RGBA bytes and frame metadata during the callback. A slow synchronous sink delays production. A thrown error ends the session and reaches the caller, which can start another session. The XCTest target uses the shared red MP4 fixture to inspect decoded pixels, dimensions, sequence and timestamps without a preview.

On Android, an owned caller can attach a `PlaybackSink` and omit the preview callback for headless delivery. Each callback receives a read-only borrowed buffer, dimensions, stride, sequence and presentation time. Instrumentation reads three frames per source for synthetic, PNG and H.264 media. The separate Camera2 test app exercises Android camera outputs from the emulator and has its own evidence.
