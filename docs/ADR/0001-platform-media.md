# ADR 0001 — Shared frame contract and platform codecs

Status: accepted for the application-owned slice.

Examined Android Camera Samples, AndroidX Media, AOSP Virtual Camera, FFmpeg, libyuv, and the Apple media SDK. FFmpeg is suitable as an external host test dependency. Bundling a separate mobile codec and conversion stack would increase deployment cost and require device and license validation. Android and Apple SDKs can already deliver decoded frames and scale images.

Forking the reference apps would bring platform-specific Gradle or Xcode app architecture into the shared session. They do not provide the C ABI used by both clients. Refactoring or extending these apps would still require the same portable contract and both platform adapters. Implement a small C++20 session contract and keep decode and GPU operations in the SDK. The trade-off is separate source adapters and copies when constructing immutable mobile previews. Measure those costs on devices before expanding the buffer format.
