package org.acit;

import java.nio.ByteBuffer;

public final class NativeJniSmoke {
    public static void main(String[] args) {
        NativeSession bridge = NativeSession.INSTANCE;
        float[] transform = new float[9];
        require(bridge.frameTransform(4, 2, 8, 8, 1, true, false, transform) == 0,
            "build Android frame transform");
        float[] expected = {0, 2, 2, 2, 0, 0, 0, 0, 1};
        for (int i = 0; i < expected.length; i++) {
            require(transform[i] == expected[i], "Android rotation and mirror matrix entry " + i);
        }
        long handle = bridge.create();
        require(handle != 0, "allocate");
        try {
            require(bridge.start(handle, 2, 2, 30) == 0, "start");
            ByteBuffer frames = ByteBuffer.allocateDirect(16);
            for (int i = 0; i < frames.capacity(); i++) {
                frames.put(i, (byte) (0x80 + i));
            }
            long[] delivered = {0};
            FrameConsumer consumer = (bytes, sequence, time) -> {
                require(bytes.isDirect() && bytes.capacity() == 16, "direct borrowed buffer");
                require(sequence == delivered[0], "sequence");
                require(time == sequence * 1_000_000_000 / 30, "presentation time");
                for (int i = 0; i < frames.capacity(); i++) {
                    require(bytes.get(i) == (byte) (0x80 + i), "pixel " + i);
                }
                delivered[0]++;
            };
            require(bridge.submit(handle, ByteBuffer.allocate(16), 8, consumer) == 1,
                "reject a heap buffer");
            require(bridge.submit(handle, null, 8, consumer) == 1, "reject a missing buffer");
            require(bridge.submit(handle, frames, 8, null) == 1, "reject a missing consumer");
            require(bridge.submit(handle, frames, 0, consumer) == 1, "reject a nonpositive row stride");
            require(bridge.submit(handle, ByteBuffer.allocateDirect(15), 8, consumer) == 1,
                "reject an undersized direct buffer");
            require(bridge.submit(handle, frames, 8, consumer) == 0, "deliver");
            require(bridge.pause(handle) == 0, "pause");
            require(bridge.submit(handle, frames, 8, consumer) == 2, "paused delivery");
            require(bridge.resume(handle) == 0, "resume");
            require(bridge.submit(handle, frames, 8, consumer) == 0, "deliver after resume");
            require(delivered[0] == 2, "exact callback count");
            try {
                bridge.submit(handle, frames, 8, (bytes, sequence, time) -> {
                    throw new IllegalStateException("fixture rejection");
                });
                throw new AssertionError("consumer exception was lost");
            } catch (IllegalStateException rejection) {
                require("fixture rejection".equals(rejection.getMessage()), "exact consumer exception");
            }
            require(bridge.submit(handle, frames, 8, consumer) == 2, "failed delivery");
        } finally {
            bridge.destroy(handle);
        }
        System.out.println("PASS: Android JNI bridge on Linux JVM");
    }

    private static void require(boolean condition, String operation) {
        if (!condition) {
            throw new AssertionError(operation);
        }
    }
}
