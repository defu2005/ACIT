# Native API

`acit_create` allocates an idle session. `acit_start` takes nonzero dimensions up to 8192, and 1–240 FPS. `acit_pause` and `acit_resume` change running/paused state. `acit_stop` resets state to idle. `acit_destroy` releases the allocation. Starting resets the delivered count.

`acit_deliver` accepts borrowed RGBA bytes, byte count, row stride and a synchronous consumer callback. Frame metadata includes width, height, stride, sequence and nanosecond media time. A row may have padding. The supplied storage must cover all rows. The consumer returns zero for success and must not retain the borrowed buffer or reenter the session.

| Result | Value | Meaning |
| --- | --- | --- |
| `ACIT_OK` | 0 | Operation accepted |
| `ACIT_INVALID` | 1 | Bad dimensions, rate, buffer, stride, or callback |
| `ACIT_STATE` | 2 | Session does not accept the operation in its current state |
| `ACIT_CONSUMER_ERROR` | 3 | Consumer returned an error. Reset before starting again. |

A session must be driven from one serial context. Kotlin’s native bridge hands the callback a borrowed direct ByteBuffer. Swift uses the C header from its bridging header.

`acit_frame_transform` returns a top-left-origin affine transform for clockwise quarter turns, optional horizontal mirroring after rotation, and aspect fit or centered fill. It accepts finite, positive source and destination dimensions and returns the matrix in `acit_transform`.
