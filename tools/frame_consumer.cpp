#include "acit_session.h"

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
}

int main(int argc, char **argv) {
    uint32_t width = 0;
    uint32_t height = 0;
    uint32_t fps = 0;
    const std::unique_ptr<acit_session, decltype(&acit_destroy)> session(acit_create(), acit_destroy);
    if (argc != 4 || !parse(argv[1], width) || !parse(argv[2], height) || !parse(argv[3], fps) ||
        acit_start(session.get(), width, height, fps) != ACIT_OK) {
        std::cerr << "Usage: acit_frame_consumer WIDTH HEIGHT FPS < input.rgba > output.rgba\n";
        return 2;
    }

    const size_t stride = static_cast<size_t>(width) * 4;
    std::vector<uint8_t> pixels(stride * height);
    const auto frame_size = static_cast<std::streamsize>(pixels.size());
    while (std::cin.read(reinterpret_cast<char *>(pixels.data()), frame_size)) {
        const auto status = acit_deliver(session.get(), pixels.data(), pixels.size(), stride,
                                         copy_frame, nullptr);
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
