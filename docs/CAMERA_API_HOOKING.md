# Camera API test adapters

The separate Android `org.acit.cameratest` app opens a camera with Camera2, configures a YUV ImageReader preview stream and verifies data at the reader. The same session captures stills into a JPEG ImageReader. The probe decodes the JPEG and checks its dimensions, timestamp and center pixel. The app also opens Camera1 against a foreground SurfaceView, receives NV21 callbacks, captures a JPEG and confirms preview restarts. Camera1 reports callback arrival time. The emulator supplies the camera.

The Camera2 probe stops repeating requests, waits for the session to drain, then verifies a fresh YUV buffer using the resumed capture timestamp. The `camera2-switch` mode opens rear, front and rear again in the same test process, waits for each device to close and captures frames and a JPEG on each open. The disabled-facing test verifies that the remaining camera can still capture after the unavailable facing is detected. These checks passed on the API 35 AVD. [Android job](https://github.com/defu2005/ACIT/actions/runs/46517547160/job/142197123815) · [Session lifecycle API](https://developer.android.com/reference/android/hardware/camera2/CameraCaptureSession#stopRepeating())

The `camera2-interrupt` probe opens the same camera a second time while the first session is streaming. It requires Android's `onDisconnected` callback on the original client, closes both clients, then verifies YUV and JPEG delivery after reopening the exact ID. This probes a disconnect initiated by the owned app. Physical unplug, permission revocation and cross-app preemption remain separate cases. [Camera manager API](https://developer.android.com/reference/android/hardware/camera2/CameraManager)

CameraX binds PreviewView, YUV ImageAnalysis and ImageCapture to the activity lifecycle. CameraX and Camera1 inspect all three YUV components and decode the JPEG callback. For the rear red-video AVD fixture, both the YUV callback and the decoded JPEG must show red at the center. CameraX also checks the preview stream state and sensor timestamps. [Verification workflow](../.github/workflows/verification.yml)

CameraX tests silent recording by rebinding preview and VideoCapture after the still/analysis checks. It waits for recorded data, pauses for 450 ms, observes Pause and Resume events, then waits for at least 400 ms of additional recorded data. The probe verifies finalization and decodes a frame from the temporary MP4. For the rear video fixture, the decoded center must be red. The test removes the MP4 after inspection. OS-driven camera interruptions and recovery are tracked separately.

The NDK probe selects a YUV stream through camera2ndk, receives native image planes from AImageReader and passes borrowed planes to the shared ACIT core. It checks camera timestamps and the core's independent media timestamps and sequence. It has no visible preview or recording output.

Pass `-e camera_api camera1`, `camera2`, `camera2-switch`, `camerax`, `ndk` or `unavailable`. Use `-e facing back` or `front` for single-facing probes. The CI red fixture is on the rear camera. [Verification workflow](../.github/workflows/verification.yml)

The iOS XCTest host can own an AVCaptureSession and verify its BGRA buffers at the shared native callback. This device test uses the public AVFoundation capture path. See the [device prerequisites](IOS.md).
