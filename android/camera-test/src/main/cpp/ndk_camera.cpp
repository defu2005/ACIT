#include "acit_session.h"

#include <camera/NdkCameraManager.h>
#include <jni.h>
#include <media/NdkImageReader.h>

#include <array>
#include <chrono>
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

struct Mode {
    std::string id;
    int32_t width = 0;
    int32_t height = 0;
};

Mode select_mode(ACameraManager *manager, bool front) {
    Resource<ACameraIdList, ACameraManager_deleteCameraIdList> ids;
    require_ok(ACameraManager_getCameraIdList(manager, &ids.value), "Camera ID discovery");
    const uint8_t facing = front ? ACAMERA_LENS_FACING_FRONT : ACAMERA_LENS_FACING_BACK;
    for (int index = 0; index < ids.value->numCameras; ++index) {
        const char *id = ids.value->cameraIds[index];
        Resource<ACameraMetadata, ACameraMetadata_free> metadata;
        require_ok(ACameraManager_getCameraCharacteristics(manager, id, &metadata.value), "Camera characteristics");
        ACameraMetadata_const_entry entry{};
        if (ACameraMetadata_getConstEntry(metadata.value, ACAMERA_LENS_FACING, &entry) != ACAMERA_OK ||
            entry.count == 0 || entry.data.u8[0] != facing) continue;
        require_ok(ACameraMetadata_getConstEntry(metadata.value,
                   ACAMERA_SCALER_AVAILABLE_STREAM_CONFIGURATIONS, &entry), "Stream configurations");
        Mode mode{id};
        for (uint32_t offset = 0; offset + 3 < entry.count; offset += 4) {
            const auto *config = entry.data.i32 + offset;
            const int32_t width = config[1], height = config[2];
            if (config[0] == AIMAGE_FORMAT_YUV_420_888 && config[3] == 0 &&
                width > 0 && height > 0 && width <= 8192 && height <= 8192 &&
                (mode.width == 0 || int64_t(width) * height < int64_t(mode.width) * mode.height)) {
                mode.width = width;
                mode.height = height;
            }
        }
        if (mode.width != 0) return mode;
    }
    throw std::runtime_error("No NDK camera with the requested facing and a YUV output");
}

struct Sample {
    uint32_t width;
    uint32_t height;
    uint64_t sequence = 0;
    std::array<int, 3> center{};
};

int inspect(void *context, const acit_frame_view *frame) {
    auto &sample = *static_cast<Sample *>(context);
    if (frame->width != sample.width || frame->height != sample.height ||
        frame->sequence != sample.sequence || frame->plane_count != 3 ||
        frame->format != ACIT_YUV_420_888 ||
        frame->presentation_ns != int64_t(sample.sequence * 1'000'000'000 / 30)) return 1;
    for (uint32_t index = 0; index < frame->plane_count; ++index) {
        const auto &plane = frame->planes[index];
        const uint32_t scale = index == 0 ? 1 : 2;
        const size_t offset = (frame->width / (2 * scale)) * plane.pixel_stride +
                              (frame->height / (2 * scale)) * plane.row_stride;
        if (offset >= plane.byte_count) return 1;
        sample.center[index] = plane.data[offset];
    }
    ++sample.sequence;
    return 0;
}

std::string verify(bool front, bool expect_red) {
    Resource<ACameraManager, ACameraManager_delete> manager;
    manager.value = ACameraManager_create();
    require(manager.value != nullptr, "Cannot allocate a camera manager");
    const Mode mode = select_mode(manager.value, front);
    Resource<AImageReader, AImageReader_delete> reader;
    require_ok(AImageReader_new(mode.width, mode.height, AIMAGE_FORMAT_YUV_420_888, 3, &reader.value),
               "YUV image reader");
    ANativeWindow *window = nullptr;
    require_ok(AImageReader_getWindow(reader.value, &window), "Image reader window");

    Resource<ACaptureSessionOutputContainer, ACaptureSessionOutputContainer_free> outputs;
    Resource<ACaptureSessionOutput, ACaptureSessionOutput_free> output;
    Resource<ACameraOutputTarget, ACameraOutputTarget_free> target;
    Resource<ACaptureRequest, ACaptureRequest_free> request;
    Resource<ACameraDevice, ACameraDevice_close> device;
    ACameraDevice_StateCallbacks state{nullptr, [](void *, ACameraDevice *) {},
                                      [](void *, ACameraDevice *, int) {}};
    require_ok(ACameraManager_openCamera(manager.value, mode.id.c_str(), &state, &device.value), "Open NDK camera");
    require_ok(ACaptureSessionOutputContainer_create(&outputs.value), "Create output container");
    require_ok(ACaptureSessionOutput_create(window, &output.value), "Create YUV output");
    require_ok(ACaptureSessionOutputContainer_add(outputs.value, output.value), "Add YUV output");
    require_ok(ACameraOutputTarget_create(window, &target.value), "Create YUV target");
    require_ok(ACameraDevice_createCaptureRequest(device.value, TEMPLATE_PREVIEW, &request.value), "Preview request");
    require_ok(ACaptureRequest_addTarget(request.value, target.value), "Add preview target");
    Resource<ACameraCaptureSession, ACameraCaptureSession_close> session;
    const auto ignore = +[](void *, ACameraCaptureSession *) {};
    ACameraCaptureSession_stateCallbacks callbacks{nullptr, ignore, ignore, ignore};
    require_ok(ACameraDevice_createCaptureSession(device.value, outputs.value, &callbacks, &session.value),
               "Create NDK camera session");
    require_ok(ACameraCaptureSession_setRepeatingRequest(session.value, nullptr, 1, &request.value, nullptr),
               "Start repeating camera capture");

    Resource<acit_session, acit_destroy> frames;
    frames.value = acit_create();
    Sample sample{static_cast<uint32_t>(mode.width), static_cast<uint32_t>(mode.height)};
    require_ok(acit_start_format(frames.value, sample.width, sample.height, 30, ACIT_YUV_420_888), "Native frame format");
    const auto deadline = std::chrono::steady_clock::now() + std::chrono::seconds(20);
    int64_t previous_timestamp = 0;
    int observed = 0;
    while (observed < 3) {
        require(std::chrono::steady_clock::now() < deadline, "Timed out checking NDK camera frames");
        Resource<AImage, AImage_delete> image;
        const auto status = AImageReader_acquireLatestImage(reader.value, &image.value);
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
        require(width == mode.width && height == mode.height && format == AIMAGE_FORMAT_YUV_420_888 && count == 3,
                "Unexpected camera frame layout");
        require(timestamp > previous_timestamp, "Camera frame timestamp did not advance");
        previous_timestamp = timestamp;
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
        require_ok(acit_deliver_planes(frames.value, planes.data(), planes.size(), inspect, &sample), "Deliver YUV");
        const auto [y, u, v] = sample.center;
        if (!expect_red || (y >= 40 && y <= 120 && u >= 55 && u <= 130 && v >= 185 && v - u >= 65)) {
            ++observed;
        }
    }
    require_ok(ACameraCaptureSession_stopRepeating(session.value), "Stop repeating camera capture");
    const auto [y, u, v] = sample.center;
    return "camera=" + mode.id + " YUV=" + std::to_string(mode.width) + "x" + std::to_string(mode.height) +
           " frames=" + std::to_string(observed) + " native_sequence=" + std::to_string(sample.sequence - 1) +
           " sensor_timestamp_ns=" + std::to_string(previous_timestamp) +
           " center=" + std::to_string(y) + "," + std::to_string(u) + "," + std::to_string(v);
}

}  // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_org_acit_cameratest_NativeCamera_verify(JNIEnv *env, jobject, jboolean front, jboolean expect_red) {
    try {
        return env->NewStringUTF(verify(front, expect_red).c_str());
    } catch (const std::exception &failure) {
        if (const auto type = env->FindClass("java/lang/IllegalStateException")) {
            env->ThrowNew(type, failure.what());
        }
        return nullptr;
    }
}
