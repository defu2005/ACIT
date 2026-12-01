# ADR 0003 — Sequential video frames on Android

The Android app requests flexible YUV output from MediaCodec and feeds compressed samples in extractor order. Presentation time selects the current decoded picture and one lookahead picture. The video source retains two bitmaps and reuses their storage when dimensions agree. Looping flushes the decoder and restarts from the first sync point.

Decoded pictures must arrive in nondecreasing presentation order. The sequential reader checks each timestamp against the preceding decoded picture and resets that check on rewind. The red-to-blue playback fixture checks both sides of the source timestamp boundary at 400000 microseconds.

We reuse MediaCodec for decoding and the pinned libyuv Android 4:2:0 conversion for strided planes. This path keeps decoded timestamps and avoids a new time seek per rendered frame. The MediaExtractor track's quarter-turn rotation is applied by the shared transform with the user's rotation before fit, fill and mirroring. MediaCodec supplies unrotated planes without an output surface. MediaMetadataRetriever remains the compatibility reader for unsupported plane layouts, unsupported rotation metadata, HDR transfer or codec setup failure. The default codec is selected by Android. The release evidence must name its tested image and ABI. [MediaFormat rotation](https://developer.android.com/reference/android/media/MediaFormat#KEY_ROTATION)

CameraX and Media3 cover higher-level camera and playback surfaces. This pipeline needs RGBA on the synchronous native callback and uses the media APIs that expose decoder planes before display. Exact-size untransformed decoded bitmaps can be submitted directly. Canvas handles scaling, rotation and compositing.
