#include <android/bitmap.h>
#include <jni.h>
#include <libyuv/convert_argb.h>

#include <array>
#include <cstdint>
#include <limits>

namespace {
bool readable(jlong capacity, jint row, jint step, uint32_t width, uint32_t height) {
    if (capacity <= 0 || row <= 0 || step <= 0 || width == 0 || height == 0) return false;
    const auto active = uint64_t(width - 1) * step + 1;
    return active <= static_cast<uint64_t>(row) &&
           uint64_t(height - 1) * row + active <= static_cast<uint64_t>(capacity);
}
}

extern "C" JNIEXPORT jboolean JNICALL
Java_org_acit_NativeYuv_convert(JNIEnv *env, jobject, jobject y, jint y_row,
                                       jobject u, jint u_row, jobject v, jint v_row,
                                       jint uv_step, jint standard, jboolean full, jobject bitmap) {
    if (!y || !u || !v || !bitmap) return JNI_FALSE;
    AndroidBitmapInfo info{};
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS ||
        info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 ||
        info.width == 0 || info.height == 0 || info.width > 8192 || info.height > 8192 ||
        info.stride < info.width * 4 || info.stride > std::numeric_limits<int>::max() ||
        (uv_step != 1 && uv_step != 2)) return JNI_FALSE;
    const std::array<jobject, 3> buffers{y, u, v};
    const std::array<jint, 3> rows{y_row, u_row, v_row};
    std::array<const uint8_t *, 3> pixels{};
    for (size_t index = 0; index < buffers.size(); ++index) {
        const auto width = index == 0 ? info.width : (info.width + 1) / 2;
        const auto height = index == 0 ? info.height : (info.height + 1) / 2;
        if (!readable(env->GetDirectBufferCapacity(buffers[index]), rows[index],
                      index == 0 ? 1 : uv_step, width, height)) return JNI_FALSE;
        pixels[index] = static_cast<const uint8_t *>(env->GetDirectBufferAddress(buffers[index]));
        if (!pixels[index]) return JNI_FALSE;
    }

    const libyuv::YuvConstants *matrix;
    switch (standard) {
        case 1:  // MediaFormat.COLOR_STANDARD_BT709
            matrix = full ? &libyuv::kYvuF709Constants : &libyuv::kYvuH709Constants;
            break;
        case 6:  // MediaFormat.COLOR_STANDARD_BT2020
            matrix = full ? &libyuv::kYvuV2020Constants : &libyuv::kYvu2020Constants;
            break;
        default:
            matrix = full ? &libyuv::kYvuJPEGConstants : &libyuv::kYvuI601Constants;
            break;
    }
    void *output = nullptr;
    if (AndroidBitmap_lockPixels(env, bitmap, &output) != ANDROID_BITMAP_RESULT_SUCCESS) return JNI_FALSE;
    // The mirrored matrix plus V/U order produces RGBA bytes on Android.
    const int result = libyuv::Android420ToARGBMatrix(pixels[0], y_row, pixels[2], v_row, pixels[1],
        u_row, uv_step, static_cast<uint8_t *>(output), info.stride, matrix, info.width, info.height);
    const auto unlocked = AndroidBitmap_unlockPixels(env, bitmap);
    return result == 0 && unlocked == ANDROID_BITMAP_RESULT_SUCCESS ? JNI_TRUE : JNI_FALSE;
}
