# ADR 0002 — Borrowed frame planes

Status: accepted for the native session.

Packed RGBA/BGRA, interleaved NV12/NV21 and planar or flexible YUV 4:2:0 can all use borrowed plane views. The producer supplies the actual readable span and two strides. The session verifies bounds before invoking the existing synchronous delivery model. Callers that already use the RGBA ABI retain their original padding and failure semantics.

FFmpeg and libyuv offer pixel conversion and can be reused where a producer and consumer need a conversion step. Here the required operation is a metadata and lifetime contract for platform-provided memory. Converting every input would couple the session to a library and allocate or copy storage even when participants already agree on a layout. Canonical YUV conversion and platform decoder integration can be evaluated independently against measured needs.
