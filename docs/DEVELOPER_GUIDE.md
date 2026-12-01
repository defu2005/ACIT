# Developer guide

Build and test the native target first. Add a source by implementing the Android `FrameSource` or iOS `FrameSource` contract, keeping decoder state on the playback worker and closing platform resources. Deliver fixed-dimension RGBA through the C ABI and use the provided bounded preview path. Verify an independent receiver against fixture content for every new source.

For new adapters, report actual platform capabilities and document the capture environment. Add source provenance and upstream evidence before importing code. Update [tasks](../TASKS.md), [compatibility](COMPATIBILITY.md), and [test report](TEST_REPORT.md) with reproducible commands and outcomes.

For parallel work across Codex Cloud sessions, use the [ACIT Cloud agent guide](CLOUD_AGENT_GUIDE.md) for file ownership, merge order and evidence handoff.
