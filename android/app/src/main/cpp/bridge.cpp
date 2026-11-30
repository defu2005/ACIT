#include <jni.h>

#include "acit_session.h"

#ifdef __ANDROID__
#include <android/bitmap.h>
#include <limits>
#endif

namespace {
acit_session *session(jlong handle) {
    return reinterpret_cast<acit_session *>(handle);
}

struct Delivery {
    JNIEnv *env;
    jobject consumer;
    jmethodID accept;
};

int deliver(void *context, const acit_frame *frame) {
    auto &delivery = *static_cast<Delivery *>(context);
    auto *env = delivery.env;
    const auto buffer = env->NewDirectByteBuffer(const_cast<uint8_t *>(frame->rgba),
                                                  frame->byte_count);
    if (!buffer) {
        return 1;
    }
    env->CallVoidMethod(delivery.consumer, delivery.accept, buffer,
                        static_cast<jlong>(frame->sequence), frame->presentation_ns);
    env->DeleteLocalRef(buffer);
    return env->ExceptionCheck() ? 1 : 0;
}

acit_result submit_rgba(JNIEnv *env, jlong handle, const uint8_t *pixels, size_t capacity,
                        size_t stride, jobject consumer) {
    const auto type = env->GetObjectClass(consumer);
    if (!type) {
        return ACIT_INVALID;
    }
    const auto accept = env->GetMethodID(type, "accept", "(Ljava/nio/ByteBuffer;JJ)V");
    env->DeleteLocalRef(type);
    if (!accept) {
        return ACIT_INVALID;
    }
    Delivery delivery{env, consumer, accept};
    return acit_deliver(session(handle), pixels, capacity, stride, deliver, &delivery);
}
}

extern "C" JNIEXPORT jlong JNICALL
Java_org_acit_NativeSession_create(JNIEnv *, jobject) {
    return reinterpret_cast<jlong>(acit_create());
}

extern "C" JNIEXPORT void JNICALL
Java_org_acit_NativeSession_destroy(JNIEnv *, jobject, jlong handle) {
    acit_destroy(session(handle));
}

extern "C" JNIEXPORT jint JNICALL
Java_org_acit_NativeSession_start(JNIEnv *, jobject, jlong handle, jint width, jint height, jint fps) {
    return acit_start(session(handle), width, height, fps);
}

extern "C" JNIEXPORT jint JNICALL
Java_org_acit_NativeSession_pause(JNIEnv *, jobject, jlong handle) {
    return acit_pause(session(handle));
}

extern "C" JNIEXPORT jint JNICALL
Java_org_acit_NativeSession_resume(JNIEnv *, jobject, jlong handle) {
    return acit_resume(session(handle));
}

extern "C" JNIEXPORT jint JNICALL
Java_org_acit_NativeSession_submit(JNIEnv *env, jobject, jlong handle, jobject pixels, jint stride,
                                    jobject consumer) {
    if (!pixels || !consumer || stride <= 0) {
        return ACIT_INVALID;
    }
    const auto capacity = env->GetDirectBufferCapacity(pixels);
    if (capacity <= 0) {
        return ACIT_INVALID;
    }
    return submit_rgba(env, handle, static_cast<const uint8_t *>(env->GetDirectBufferAddress(pixels)),
                       capacity, stride, consumer);
}

#ifdef __ANDROID__
extern "C" JNIEXPORT jint JNICALL
Java_org_acit_NativeBitmap_submit(JNIEnv *env, jobject, jlong handle, jobject bitmap,
                                  jobject consumer) {
    AndroidBitmapInfo info{};
    if (!bitmap || !consumer ||
        AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS ||
        info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 || info.height == 0 ||
        info.stride > std::numeric_limits<size_t>::max() / info.height) {
        return ACIT_INVALID;
    }
    void *pixels = nullptr;
    if (AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) {
        return ACIT_INVALID;
    }
    const auto result = submit_rgba(env, handle, static_cast<const uint8_t *>(pixels),
                                    size_t(info.stride) * info.height, info.stride, consumer);
    // Unlock with no pending Java exception, then restore the original callback error.
    const auto failure = env->ExceptionOccurred();
    if (failure) env->ExceptionClear();
    const auto unlocked = AndroidBitmap_unlockPixels(env, bitmap);
    if (failure) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        env->Throw(failure);
        env->DeleteLocalRef(failure);
    }
    return unlocked == ANDROID_BITMAP_RESULT_SUCCESS ? result : ACIT_STATE;
}
#endif

extern "C" JNIEXPORT jint JNICALL
Java_org_acit_NativeSession_frameTransform(JNIEnv *env, jobject, jint source_width,
                                            jint source_height, jint width, jint height,
                                            jint turns, jboolean mirror, jboolean fill,
                                            jfloatArray destination) {
    if (!destination || env->GetArrayLength(destination) != 9 || turns < 0) {
        return ACIT_INVALID;
    }

    acit_transform transform{};
    const auto result = acit_frame_transform(source_width, source_height, width, height,
                                             static_cast<uint32_t>(turns), mirror, fill, &transform);
    if (result != ACIT_OK) {
        return result;
    }

    const jfloat values[] = {
        static_cast<jfloat>(transform.a), static_cast<jfloat>(transform.c),
        static_cast<jfloat>(transform.tx), static_cast<jfloat>(transform.b),
        static_cast<jfloat>(transform.d), static_cast<jfloat>(transform.ty), 0, 0, 1,
    };
    env->SetFloatArrayRegion(destination, 0, 9, values);
    return ACIT_OK;
}
