# Camera HAL

The upstream Android [Virtual Camera service](https://android.googlesource.com/platform/frameworks/av/+/e2f098935447ca4945946de5cb69db843fe3f003/services/camera/virtualcamera/) is the current feasibility reference for a controlled AOSP target, with a Surface-based producer and separately registered camera. The project has no built HAL artifact. Verification needs a matching AOSP userdebug build, provider registration evidence, a test camera ID and an independent consumer capture. Public iOS camera APIs do not provide an equivalent HAL provider.
