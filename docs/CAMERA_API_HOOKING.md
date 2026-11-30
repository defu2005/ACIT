# Camera API test adapters

ACIT exposes a replaceable media source and a downstream receiver within its own app. Neither Android Camera1/Camera2/CameraX/NDK lifecycle callbacks nor iOS AVCaptureSession callbacks currently route through an owned integration harness. These are separate tasks from existing frame delivery.
