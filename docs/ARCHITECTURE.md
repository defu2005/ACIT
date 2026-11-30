# Architecture

```mermaid
flowchart LR
    UI[Platform control UI] --> W[Serial playback worker]
    W --> M[Media source adapter]
    M --> R[Platform RGBA conversion]
    R --> S[Shared C++ session]
    S --> C[Owned frame callback]
    C --> V[Bounded preview queue]
    V --> UI
```

The native C ABI computes frame transforms and validates dimensions, stride and borrowed RGBA storage. Android Canvas and iOS Core Image render the computed transform before delivery. It assigns a zero-based sequence and timestamps at the configured constant output rate with integer arithmetic. Delivery is synchronous. The caller owns memory and the consumer must copy data before returning if it needs to keep the frame.

The session moves from idle to running, with running/paused transitions. Consumer error marks the session failed. Stop permits a fresh start. The C ABI assumes one serial caller and callbacks must not reenter it. Android uses a scheduled executor and a main-thread callback with one pending preview. iOS uses a detached task and a one-slot async stream. Both pace ticks with a monotonic clock. Generated timestamps are media time and exclude pauses. Slow decoders can lower observed frame rate.

The shared C ABI does not depend on Android or iOS. The host test runner uses FFmpeg to generate media and checks raw frames at a separate process consuming the native callback.

The multi-plane native API validates packed and 4:2:0 layouts and delivers borrowed plane views with a shared sequence and timebase. The existing mobile bridges and preview pipeline still use the RGBA ABI. See [native formats](API_REFERENCE.md).
