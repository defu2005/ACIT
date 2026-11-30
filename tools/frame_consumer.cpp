#include "acit_session.h"

#include <array>
#include <charconv>
#include <iostream>
#include <memory>
#include <string_view>
#include <vector>

namespace {
bool parse(std::string_view text, uint32_t &value) {
    const auto result = std::from_chars(text.data(), text.data() + text.size(), value);
    return result.ec == std::errc{} && result.ptr == text.data() + text.size();
}

int copy_frame(void *, const acit_frame *frame) {
    std::cout.write(reinterpret_cast<const char *>(frame->rgba),
                    static_cast<std::streamsize>(frame->byte_count));
    return std::cout ? 0 : 1;
}

int copy_planes(void *, const acit_frame_view *frame) {
    for (uint32_t index = 0; index < frame->plane_count; ++index) {
        const auto &plane = frame->planes[index];
        std::cout.write(reinterpret_cast<const char *>(plane.data),
                        static_cast<std::streamsize>(plane.byte_count));
    }
    return std::cout ? 0 : 1;
}

struct Format {
    std::string_view name;
    acit_pixel_format pixel_format;
    uint32_t plane_count;
    std::array<size_t, ACIT_MAX_PLANES> pixel_strides;
};

constexpr Format formats[] = {
    {"rgba", ACIT_RGBA8888, 1, {4}},
    {"bgra", ACIT_BGRA8888, 1, {4}},
    {"nv12", ACIT_NV12, 2, {1, 2}},
    {"nv21", ACIT_NV21, 2, {1, 2}},
    {"yuv420p", ACIT_I420, 3, {1, 1, 1}},
};

const Format *find_format(std::string_view name) {
    for (const auto &format : formats) {
        if (format.name == name) return &format;
    }
    return nullptr;
}
}

int main(int argc, char **argv) {
    uint32_t width = 0;
    uint32_t height = 0;
    uint32_t fps = 0;
    const std::unique_ptr<acit_session, decltype(&acit_destroy)> session(acit_create(), acit_destroy);
    const bool legacy = argc == 4;
    const Format *format = legacy ? &formats[0] : argc == 5 ? find_format(argv[4]) : nullptr;
    if (!format || !parse(argv[1], width) || !parse(argv[2], height) || !parse(argv[3], fps) ||
        (legacy ? acit_start(session.get(), width, height, fps) :
                  acit_start_format(session.get(), width, height, fps, format->pixel_format)) != ACIT_OK) {
        std::cerr << "Usage: acit_frame_consumer WIDTH HEIGHT FPS [rgba|bgra|nv12|nv21|yuv420p]\n";
        return 2;
    }

    std::array<acit_plane, ACIT_MAX_PLANES> planes{};
    size_t byte_count = 0;
    for (uint32_t index = 0; index < format->plane_count; ++index) {
        const size_t columns = index == 0 ? width : (width + 1) / 2;
        const size_t rows = index == 0 ? height : (height + 1) / 2;
        const size_t stride = columns * format->pixel_strides[index];
        planes[index] = {nullptr, stride * rows, stride, format->pixel_strides[index]};
        byte_count += planes[index].byte_count;
    }
    std::vector<uint8_t> pixels(byte_count);
    const uint8_t *start = pixels.data();
    for (uint32_t index = 0; index < format->plane_count; ++index) {
        planes[index].data = start;
        start += planes[index].byte_count;
    }
    const auto frame_size = static_cast<std::streamsize>(pixels.size());
    while (std::cin.read(reinterpret_cast<char *>(pixels.data()), frame_size)) {
        const auto status = legacy ?
            acit_deliver(session.get(), pixels.data(), pixels.size(), planes[0].row_stride, copy_frame, nullptr) :
            acit_deliver_planes(session.get(), planes.data(), format->plane_count, copy_planes, nullptr);
        if (status != ACIT_OK) {
            std::cerr << "Consumer stopped with status " << status << '\n';
            return 1;
        }
    }
    if (!std::cin.eof() || std::cin.gcount() != 0) {
        std::cerr << "Input ended inside a frame or a read failed\n";
        return 1;
    }
    std::cout.flush();
    std::cerr << acit_delivered(session.get()) << " frames delivered\n";
    return std::cout ? 0 : 1;
}
