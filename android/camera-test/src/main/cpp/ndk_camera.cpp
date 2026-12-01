#include "acit_session.h"

#include <android/native_window_jni.h>
#include <camera/NdkCameraManager.h>
#include <jni.h>
#include <media/NdkImageReader.h>

#include <array>
#include <chrono>
#include <initializer_list>
#include <memory>
#include <stdexcept>
#include <string>
#include <thread>

namespace {

template <typename T, auto Release>
struct Resource {
    T *value = nullptr;
    ~Resource() { if (value) Release(value); }
    Resource() = default;
    Resource(const Resource &) = delete;
    Resource &operator=(const Resource &) = delete;
};

void require(bool condition, const char *message) {
    if (!condition) throw std::runtime_error(message);
}

void require_ok(int status, const char *operation) {
    if (status != 0) throw std::runtime_error(std::string(operation) + " failed: " + std::to_string(status));
}

struct Dimensions {
    int32_t width = 0;
    int32_t height = 0;
};

struct Mode {
    std::string id;
    Dimensions yuv;
    Dimensions jpeg;
};

Mode select_mode(ACameraManager *manager, bool front, const std::string &requested_id = {}) {
    Resource<ACameraIdList, ACameraManager_deleteCameraIdList> ids;
    require_ok(ACameraManager_getCameraIdList(manager, &ids.value), "Camera ID discovery");
    const uint8_t facing = front ? ACAMERA_LENS_FACING_FRONT : ACAMERA_LENS_FACING_BACK;
    for (int index = 0; index < ids.value->numCameras; ++index) {
        const char *id = ids.value->cameraIds[index];
        if (!requested_id.empty() && requested_id != id) continue;
        Resource<ACameraMetadata, ACameraMetadata_free> metadata;
        require_ok(ACameraManager_getCameraCharacteristics(manager, id, &metadata.value), "Camera characteristics");
        ACameraMetadata_const_entry entry{};
        if (ACameraMetadata_getConstEntry(metadata.value, ACAMERA_LENS_FACING, &entry) != ACAMERA_OK ||
            entry.count == 0 || entry.data.u8[0] != facing) continue;
        require_ok(ACameraMetadata_getConstEntry(metadata.value,
                   ACAMERA_SCALER_AVAILABLE_STREAM_CONFIGURATIONS, &entry), "Stream configurations");
        Mode mode{id, {}, {}};
        for (uint32_t offset = 0; offset + 3 < entry.count; offset += 4) {
            const auto *config = entry.data.i32 + offset;
            const int32_t width = config[1], height = config[2];
            if (config[3] != 0 || width <= 0 || height <= 0 || width > 8192 || height > 8192) continue;
            Dimensions *size = nullptr;
            if (config[0] == AIMAGE_FORMAT_YUV_420_888) size = &mode.yuv;
            if (config[0] == AIMAGE_FORMAT_JPEG) size = &mode.jpeg;
            if (size && (size->width == 0 || int64_t(width) * height < int64_t(size->width) * size->height))
                *size = {width, height};
        }
        if (mode.yuv.width != 0 && mode.jpeg.width != 0) return mode;
    }
    throw std::runtime_error("No NDK camera with the requested facing and YUV and JPEG outputs");
}

struct CaptureOutput {
    Resource<ACaptureSessionOutput, ACaptureSessionOutput_free> output;
    Resource<ACameraOutputTarget, ACameraOutputTarget_free> target;

    void connect(ACaptureSessionOutputContainer *container, ANativeWindow *window) {
        require_ok(ACaptureSessionOutput_create(window, &output.value), "Create session output");
        require_ok(ACaptureSessionOutputContainer_add(container, output.value), "Add session output");
        require_ok(ACameraOutputTarget_create(window, &target.value), "Create camera target");
    }
};

struct ReaderOutput {
    Resource<AImageReader, AImageReader_delete> reader;
    CaptureOutput capture;

    ReaderOutput(ACaptureSessionOutputContainer *container, Dimensions size, int32_t format, int32_t buffers) {
        ANativeWindow *window = nullptr;
        require_ok(AImageReader_new(size.width, size.height, format, buffers, &reader.value), "Create image reader");
        require_ok(AImageReader_getWindow(reader.value, &window), "Image reader window");
        capture.connect(container, window);
    }
};

struct CameraSession {
    Resource<ACaptureRequest, ACaptureRequest_free> request;
    Resource<ACameraDevice, ACameraDevice_close> device;
    Resource<ACameraCaptureSession, ACameraCaptureSession_close> session;

    CameraSession(ACameraManager *manager, const char *id, ACameraDevice_request_template type,
                  ACaptureSessionOutputContainer *outputs, std::initializer_list<ACameraOutputTarget *> targets) {
        ACameraDevice_StateCallbacks state{nullptr, [](void *, ACameraDevice *) {},
                                          [](void *, ACameraDevice *, int) {}};
        require_ok(ACameraManager_openCamera(manager, id, &state, &device.value), "Open NDK camera");
        require_ok(ACameraDevice_createCaptureRequest(device.value, type, &request.value), "Create capture request");
        for (auto *target : targets)
            require_ok(ACaptureRequest_addTarget(request.value, target), "Add repeating request target");
        const auto ignore = +[](void *, ACameraCaptureSession *) {};
        ACameraCaptureSession_stateCallbacks callbacks{nullptr, ignore, ignore, ignore};
        require_ok(ACameraDevice_createCaptureSession(device.value, outputs, &callbacks, &session.value),
                   "Create NDK camera session");
        require_ok(ACameraCaptureSession_setRepeatingRequest(session.value, nullptr, 1, &request.value, nullptr),
                   "Start repeating camera capture");
    }

    void stop() const {
        require_ok(ACameraCaptureSession_stopRepeating(session.value), "Stop repeating camera capture");
    }
};

struct Sample {
    uint32_t width;
    uint32_t height;
    uint64_t sequence = 0;
    int64_t presentation_ns = 0;
    acit_pixel_format format = ACIT_YUV_420_888;
    std::array<int, 3> center{};
};

int inspect(void *context, const acit_frame_view *frame) {
    auto &sample = *static_cast<Sample *>(context);
    if (frame->width != sample.width || frame->height != sample.height ||
        frame->sequence != sample.sequence || frame->plane_count != (sample.format == ACIT_NV21 ? 2 : 3) ||
        frame->format != sample.format ||
        frame->presentation_ns != sample.presentation_ns) return 1;
    for (uint32_t index = 0; index < frame->plane_count; ++index) {
        const auto &plane = frame->planes[index];
        const uint32_t scale = index == 0 ? 1 : 2;
        const size_t offset = (frame->width / (2 * scale)) * plane.pixel_stride +
                              (frame->height / (2 * scale)) * plane.row_stride;
        if (offset >= plane.byte_count) return 1;
        if (sample.format == ACIT_NV21 && index == 1) {
            if (plane.byte_count - offset < 2) return 1;
            sample.center[1] = plane.data[offset + 1];
            sample.center[2] = plane.data[offset];
        } else {
            sample.center[index] = plane.data[offset];
        }
    }
    ++sample.sequence;
    return 0;
}

struct CaptureResult {
    std::string evidence;
    jbyteArray jpeg;
    Dimensions jpeg_size;
};

jbyteArray capture_jpeg(JNIEnv *env, ACameraCaptureSession *session, ACameraDevice *device,
                        const ReaderOutput &jpeg, Dimensions size, int64_t &timestamp) {
    Resource<ACaptureRequest, ACaptureRequest_free> request;
    require_ok(ACameraDevice_createCaptureRequest(device, TEMPLATE_STILL_CAPTURE, &request.value), "Still request");
    require_ok(ACaptureRequest_addTarget(request.value, jpeg.capture.target.value), "Add still target");
    require_ok(ACameraCaptureSession_capture(session, nullptr, 1, &request.value, nullptr), "Capture NDK JPEG");
    Resource<AImage, AImage_delete> image;
    const auto deadline = std::chrono::steady_clock::now() + std::chrono::seconds(20);
    for (;;) {
        const auto status = AImageReader_acquireNextImage(jpeg.reader.value, &image.value);
        if (status != AMEDIA_IMGREADER_NO_BUFFER_AVAILABLE) {
            require_ok(status, "Acquire NDK JPEG");
            break;
        }
        require(std::chrono::steady_clock::now() < deadline, "Timed out checking NDK JPEG");
        std::this_thread::sleep_for(std::chrono::milliseconds(10));
    }
    int32_t width{}, height{}, format{}, count{};
    require_ok(AImage_getWidth(image.value, &width), "JPEG width");
    require_ok(AImage_getHeight(image.value, &height), "JPEG height");
    require_ok(AImage_getFormat(image.value, &format), "JPEG format");
    require_ok(AImage_getNumberOfPlanes(image.value, &count), "JPEG plane count");
    require_ok(AImage_getTimestamp(image.value, &timestamp), "JPEG timestamp");
    require(width == size.width && height == size.height && format == AIMAGE_FORMAT_JPEG &&
            count == 1 && timestamp > 0, "Unexpected NDK JPEG layout");
    uint8_t *bytes = nullptr;
    int length{};
    require_ok(AImage_getPlaneData(image.value, 0, &bytes, &length), "JPEG bytes");
    require(bytes && length > 2 && bytes[0] == 0xff && bytes[1] == 0xd8, "Invalid NDK JPEG data");
    const auto result = env->NewByteArray(length);
    if (result) env->SetByteArrayRegion(result, 0, length, reinterpret_cast<const jbyte *>(bytes));
    return result;
}

CaptureResult verify(JNIEnv *env, bool front, bool expect_red) {
    Resource<ACameraManager, ACameraManager_delete> manager;
    manager.value = ACameraManager_create();
    require(manager.value != nullptr, "Cannot allocate a camera manager");
    const Mode mode = select_mode(manager.value, front);
    Resource<ACaptureSessionOutputContainer, ACaptureSessionOutputContainer_free> outputs;
    require_ok(ACaptureSessionOutputContainer_create(&outputs.value), "Create output container");
    const ReaderOutput preview(outputs.value, mode.yuv, AIMAGE_FORMAT_YUV_420_888, 3);
    const ReaderOutput jpeg(outputs.value, mode.jpeg, AIMAGE_FORMAT_JPEG, 2);
    const CameraSession camera(manager.value, mode.id.c_str(), TEMPLATE_PREVIEW, outputs.value,
                               {preview.capture.target.value});

    Resource<acit_session, acit_destroy> frames;
    frames.value = acit_create();
    Sample sample{static_cast<uint32_t>(mode.yuv.width), static_cast<uint32_t>(mode.yuv.height)};
    require_ok(acit_start_format(frames.value, sample.width, sample.height, 30, ACIT_YUV_420_888), "Native frame format");
    const auto deadline = std::chrono::steady_clock::now() + std::chrono::seconds(20);
    int64_t first_timestamp = 0;
    int64_t previous_timestamp = 0;
    int observed = 0;
    while (observed < 3) {
        require(std::chrono::steady_clock::now() < deadline, "Timed out checking NDK camera frames");
        Resource<AImage, AImage_delete> image;
        const auto status = AImageReader_acquireLatestImage(preview.reader.value, &image.value);
        if (status == AMEDIA_IMGREADER_NO_BUFFER_AVAILABLE) {
            std::this_thread::sleep_for(std::chrono::milliseconds(10));
            continue;
        }
        require_ok(status, "Acquire NDK camera frame");
        int32_t width{}, height{}, format{}, count{};
        int64_t timestamp{};
        require_ok(AImage_getWidth(image.value, &width), "Frame width");
        require_ok(AImage_getHeight(image.value, &height), "Frame height");
        require_ok(AImage_getFormat(image.value, &format), "Frame format");
        require_ok(AImage_getNumberOfPlanes(image.value, &count), "Plane count");
        require_ok(AImage_getTimestamp(image.value, &timestamp), "Frame timestamp");
        require(width == mode.yuv.width && height == mode.yuv.height && format == AIMAGE_FORMAT_YUV_420_888 && count == 3,
                "Unexpected camera frame layout");
        require(timestamp > previous_timestamp, "Camera frame timestamp did not advance");
        if (sample.sequence == 0) first_timestamp = timestamp;
        previous_timestamp = timestamp;
        sample.presentation_ns = timestamp - first_timestamp;
        std::array<acit_plane, 3> planes{};
        for (int index = 0; index < count; ++index) {
            uint8_t *data = nullptr;
            int length{}, row{}, pixel{};
            require_ok(AImage_getPlaneData(image.value, index, &data, &length), "Plane data");
            require_ok(AImage_getPlaneRowStride(image.value, index, &row), "Plane row stride");
            require_ok(AImage_getPlanePixelStride(image.value, index, &pixel), "Plane pixel stride");
            require(length > 0 && row > 0 && pixel > 0, "Invalid camera plane metadata");
            planes[index] = {data, static_cast<size_t>(length), static_cast<size_t>(row), static_cast<size_t>(pixel)};
        }
        require_ok(acit_deliver_planes_at(frames.value, planes.data(), planes.size(), sample.presentation_ns,
                                       inspect, &sample), "Deliver YUV with sensor timestamp");
        const auto [y, u, v] = sample.center;
        if (!expect_red || (y >= 40 && y <= 120 && u >= 55 && u <= 130 && v >= 185 && v - u >= 65)) {
            ++observed;
        }
    }
    camera.stop();
    int64_t jpeg_timestamp{};
    const auto jpeg_bytes = capture_jpeg(env, camera.session.value, camera.device.value, jpeg, mode.jpeg, jpeg_timestamp);
    const auto [y, u, v] = sample.center;
    return {"camera=" + mode.id + " YUV=" + std::to_string(mode.yuv.width) + "x" + std::to_string(mode.yuv.height) +
           " frames=" + std::to_string(observed) + " native_sequence=" + std::to_string(sample.sequence - 1) +
           " sensor_timestamp_ns=" + std::to_string(previous_timestamp) +
           " first_sensor_timestamp_ns=" + std::to_string(first_timestamp) +
           " native_presentation_ns=" + std::to_string(sample.presentation_ns) +
           " center=" + std::to_string(y) + "," + std::to_string(u) + "," + std::to_string(v) +
           " jpeg_timestamp_ns=" + std::to_string(jpeg_timestamp), jpeg_bytes, mode.jpeg};
}

int64_t record(JNIEnv *env, const char *camera_id, bool front, jobject input) {
    require(input != nullptr, "Missing NDK recording surface");
    Resource<ANativeWindow, ANativeWindow_release> window;
    window.value = ANativeWindow_fromSurface(env, input);
    require(window.value != nullptr, "Cannot acquire NDK recording window");

    Resource<ACameraManager, ACameraManager_delete> manager;
    manager.value = ACameraManager_create();
    require(manager.value != nullptr, "Cannot allocate a camera manager");
    const Mode mode = select_mode(manager.value, front, camera_id);
    Resource<ACaptureSessionOutputContainer, ACaptureSessionOutputContainer_free> outputs;
    require_ok(ACaptureSessionOutputContainer_create(&outputs.value), "Create recording output container");
    const ReaderOutput timestamps(outputs.value, mode.yuv, AIMAGE_FORMAT_YUV_420_888, 3);
    CaptureOutput encoder;
    encoder.connect(outputs.value, window.value);

    const CameraSession camera(manager.value, mode.id.c_str(), TEMPLATE_RECORD, outputs.value,
                               {timestamps.capture.target.value, encoder.target.value});

    const auto deadline = std::chrono::steady_clock::now() + std::chrono::seconds(20);
    int64_t first_timestamp = 0;
    int64_t last_timestamp = 0;
    while (last_timestamp - first_timestamp < 900'000'000) {
        require(std::chrono::steady_clock::now() < deadline, "Timed out checking NDK recording");
        Resource<AImage, AImage_delete> image;
        const auto status = AImageReader_acquireLatestImage(timestamps.reader.value, &image.value);
        if (status == AMEDIA_IMGREADER_NO_BUFFER_AVAILABLE) {
            std::this_thread::sleep_for(std::chrono::milliseconds(10));
            continue;
        }
        require_ok(status, "Acquire NDK recording frame");
        int64_t timestamp{};
        require_ok(AImage_getTimestamp(image.value, &timestamp), "NDK recording timestamp");
        require(timestamp > last_timestamp, "NDK recording timestamp did not advance");
        if (first_timestamp == 0) first_timestamp = timestamp;
        last_timestamp = timestamp;
    }
    camera.stop();
    return last_timestamp - first_timestamp;
}

void preview(JNIEnv *env, const char *id, jobject input, jobject inspect) {
    require(input && inspect, "Missing NDK preview surface or pixel inspection");
    const auto callback_type = env->GetObjectClass(inspect);
    if (!callback_type) return;
    const auto callback = env->GetMethodID(callback_type, "run", "()V");
    if (!callback) return;
    Resource<ANativeWindow, ANativeWindow_release> window;
    window.value = ANativeWindow_fromSurface(env, input);
    require(window.value != nullptr, "Cannot acquire NDK preview window");
    Resource<ACameraManager, ACameraManager_delete> manager;
    manager.value = ACameraManager_create();
    require(manager.value != nullptr, "Cannot allocate a camera manager");
    Resource<ACaptureSessionOutputContainer, ACaptureSessionOutputContainer_free> outputs;
    require_ok(ACaptureSessionOutputContainer_create(&outputs.value), "Create preview output container");
    CaptureOutput output;
    output.connect(outputs.value, window.value);
    const CameraSession camera(manager.value, id, TEMPLATE_PREVIEW, outputs.value, {output.target.value});
    env->CallVoidMethod(inspect, callback);
    if (!env->ExceptionCheck()) camera.stop();
}

}  // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_org_acit_cameratest_NativeCamera_createYuv(JNIEnv *, jobject, jint width, jint height, jboolean nv21) {
    auto *session = acit_create();
    if (acit_start_format(session, width, height, 30, nv21 ? ACIT_NV21 : ACIT_YUV_420_888) != ACIT_OK) {
        acit_destroy(session);
        return 0;
    }
    return reinterpret_cast<intptr_t>(session);
}

extern "C" JNIEXPORT jint JNICALL
Java_org_acit_cameratest_NativeCamera_inspectYuv(JNIEnv *env, jobject, jlong handle, jobjectArray buffers,
                                                jintArray layout, jint width, jint height, jlong sequence,
                                                jlong presentation_ns) {
    auto *session = reinterpret_cast<acit_session *>(static_cast<intptr_t>(handle));
    if (!session || !buffers || !layout) return -ACIT_INVALID;
    const jsize count = env->GetArrayLength(buffers);
    if ((count != 2 && count != 3) || env->GetArrayLength(layout) != count * 2) return -ACIT_INVALID;
    std::array<jint, 6> strides{};
    env->GetIntArrayRegion(layout, 0, count * 2, strides.data());
    if (env->ExceptionCheck()) return -ACIT_INVALID;
    std::array<acit_plane, 3> planes{};
    for (jsize index = 0; index < count; ++index) {
        const auto buffer = env->GetObjectArrayElement(buffers, index);
        if (!buffer) return -ACIT_INVALID;
        const auto *data = static_cast<const uint8_t *>(env->GetDirectBufferAddress(buffer));
        const jlong bytes = env->GetDirectBufferCapacity(buffer);
        env->DeleteLocalRef(buffer);
        const jint row = strides[2 * index];
        const jint pixel = strides[2 * index + 1];
        if (!data || bytes <= 0 || row <= 0 || pixel <= 0) return -ACIT_INVALID;
        planes[index] = {data, static_cast<size_t>(bytes), static_cast<size_t>(row), static_cast<size_t>(pixel)};
    }
    Sample sample{static_cast<uint32_t>(width), static_cast<uint32_t>(height),
                  static_cast<uint64_t>(sequence), presentation_ns, count == 2 ? ACIT_NV21 : ACIT_YUV_420_888};
    const auto result = acit_deliver_planes_at(session, planes.data(), count, presentation_ns,
                                               inspect, &sample);
    if (result != ACIT_OK) return -result;
    const auto [y, u, v] = sample.center;
    return (y << 16) | (u << 8) | v;
}

extern "C" JNIEXPORT void JNICALL
Java_org_acit_cameratest_NativeCamera_closeYuv(JNIEnv *, jobject, jlong handle) {
    acit_destroy(reinterpret_cast<acit_session *>(static_cast<intptr_t>(handle)));
}

extern "C" JNIEXPORT jobject JNICALL
Java_org_acit_cameratest_NativeCamera_verify(JNIEnv *env, jobject, jboolean front, jboolean expect_red) {
    try {
        const auto result = verify(env, front, expect_red);
        if (!result.jpeg || env->ExceptionCheck()) return nullptr;
        const auto type = env->FindClass("org/acit/cameratest/NativeStill");
        if (!type) return nullptr;
        const auto init = env->GetMethodID(type, "<init>", "(Ljava/lang/String;[BII)V");
        if (!init) return nullptr;
        const auto evidence = env->NewStringUTF(result.evidence.c_str());
        if (!evidence) return nullptr;
        return env->NewObject(type, init, evidence, result.jpeg, result.jpeg_size.width, result.jpeg_size.height);
    } catch (const std::exception &failure) {
        if (!env->ExceptionCheck()) {
            if (const auto type = env->FindClass("java/lang/IllegalStateException"))
                env->ThrowNew(type, failure.what());
        }
        return nullptr;
    }
}

extern "C" JNIEXPORT jlong JNICALL
Java_org_acit_cameratest_NativeCamera_record(JNIEnv *env, jobject, jstring camera_id, jboolean front, jobject input) {
    try {
        require(camera_id != nullptr, "Missing NDK recording camera ID");
        const auto release = [env, camera_id](const char *value) { env->ReleaseStringUTFChars(camera_id, value); };
        const std::unique_ptr<const char, decltype(release)> id(env->GetStringUTFChars(camera_id, nullptr), release);
        if (!id) return 0;
        return record(env, id.get(), front, input);
    } catch (const std::exception &failure) {
        if (!env->ExceptionCheck()) {
            if (const auto type = env->FindClass("java/lang/IllegalStateException"))
                env->ThrowNew(type, failure.what());
        }
        return 0;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_org_acit_cameratest_NativeCamera_preview(JNIEnv *env, jobject, jstring camera_id, jobject input, jobject inspect) {
    try {
        require(camera_id != nullptr, "Missing NDK preview camera ID");
        const auto release = [env, camera_id](const char *value) { env->ReleaseStringUTFChars(camera_id, value); };
        const std::unique_ptr<const char, decltype(release)> id(env->GetStringUTFChars(camera_id, nullptr), release);
        if (id) preview(env, id.get(), input, inspect);
    } catch (const std::exception &failure) {
        if (!env->ExceptionCheck()) {
            if (const auto type = env->FindClass("java/lang/IllegalStateException"))
                env->ThrowNew(type, failure.what());
        }
    }
}
