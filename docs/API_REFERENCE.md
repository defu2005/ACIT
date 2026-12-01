# Native API

`acit_create` allocates an idle session. `acit_start` takes nonzero dimensions up to 8192, and 1–240 FPS. `acit_pause` and `acit_resume` change running/paused state. `acit_stop` resets state to idle. `acit_destroy` releases the allocation. Starting resets the delivered count.

`acit_deliver` accepts borrowed RGBA bytes, byte count, row stride and a synchronous consumer callback. Frame metadata includes width, height, stride, sequence and nanosecond media time. A row may have padding. The supplied storage must cover all rows. The consumer returns zero for success and must not retain the borrowed buffer or reenter the session.

`acit_start_format` selects a format, resolution and output rate for a new session. The producer and consumer agree on these settings before starting. To change them, stop and start a new session. `acit_deliver_planes` accepts the following plane layouts:

| Format | Planes | Bytes between adjacent samples |
| --- | --- | --- |
| RGBA8888, BGRA8888 | Packed | 4 |
| NV12, NV21 | Y, interleaved UV or VU | 1 for Y, 2 for chroma |
| I420 | Y, U, V | 1 |
| YUV_420_888 | Y, U, V | 1 for Y, caller-supplied chroma stride |

Subsampled chroma uses ceiling division by two for both dimensions. Producers provide the readable span, row stride and pixel stride for each plane. The frame view carries pointers into the original storage and limits each readable span to the last active sample, so padding after the final row is optional. Flexible U and V may be views into the same allocation. The core preserves bytes and layout metadata. Color conversion, crop metadata and colorimetry remain producer or consumer responsibilities.

For captured frames, `acit_deliver_planes_at` accepts the same planes plus a source presentation timestamp in nanoseconds relative to the producer's timeline origin. The first accepted frame selects source timing or the generated sequence/FPS clock for the session. Source timestamps must be nonnegative and strictly increasing across accepted frames, including after resume. A rejected timestamp leaves the sequence and clock unchanged. A fresh session may select either clock.

| Result | Value | Meaning |
| --- | --- | --- |
| `ACIT_OK` | 0 | Operation accepted |
| `ACIT_INVALID` | 1 | Bad dimensions, rate, buffer, stride, callback, or source timestamp |
| `ACIT_STATE` | 2 | Session does not accept the operation in its current state or timing mode |
| `ACIT_CONSUMER_ERROR` | 3 | Consumer returned an error. Reset before starting again. |

A session must be driven from one serial context. Kotlin’s native bridge hands the callback a borrowed direct ByteBuffer. Swift uses the C header from its bridging header.

`acit_frame_transform` returns a top-left-origin affine transform for clockwise quarter turns, optional horizontal mirroring after rotation, and aspect fit or centered fill. It accepts finite, positive source and destination dimensions and returns the matrix in `acit_transform`.
