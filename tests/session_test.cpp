#include "acit_session.h"

#include <array>
#include <cstdlib>
#include <iostream>
#include <limits>
#include <memory>

namespace {
void check(bool condition, const char *message) {
    if (!condition) {
        std::cerr << message << '\n';
        std::exit(1);
    }
}

struct Observation {
    uint64_t sequence = 0;
    int64_t timestamp = 0;
    uint8_t last_pixel = 0;
};

int inspect(void *context, const acit_frame *frame) {
    check(frame->width == 2 && frame->height == 2, "dimensions");
    check(frame->byte_count == 24 && frame->row_stride == 12, "padded rows");
    auto &observed = *static_cast<Observation *>(context);
    observed = {frame->sequence, frame->presentation_ns, frame->rgba[19]};
    return 0;
}

void check_point(const acit_transform &m, double x, double y,
                 double expected_x, double expected_y) {
    check(m.a * x + m.c * y + m.tx == expected_x, "transformed x");
    check(m.b * x + m.d * y + m.ty == expected_y, "transformed y");
}

void verify_transforms() {
    acit_transform m{};
    check(acit_frame_transform(4, 2, 8, 8, 0, 0, 0, &m) == ACIT_OK, "fit");
    check_point(m, 0, 0, 0, 2);
    check_point(m, 4, 2, 8, 6);
    check(acit_frame_transform(4, 2, 8, 8, 0, 0, 1, &m) == ACIT_OK, "fill");
    check_point(m, 0, 0, -4, 0);
    check_point(m, 4, 2, 12, 8);
    check(acit_frame_transform(4, 2, 8, 8, 1, 0, 0, &m) == ACIT_OK, "90 degrees");
    check_point(m, 0, 0, 6, 0);
    check_point(m, 4, 2, 2, 8);
    check(acit_frame_transform(4, 2, 8, 8, 2, 0, 0, &m) == ACIT_OK, "180 degrees");
    check_point(m, 0, 0, 8, 6);
    check_point(m, 4, 2, 0, 2);
    check(acit_frame_transform(4, 2, 8, 8, 3, 0, 0, &m) == ACIT_OK, "270 degrees");
    check_point(m, 0, 0, 2, 8);
    check_point(m, 4, 2, 6, 0);
    check(acit_frame_transform(4, 2, 8, 8, 1, 1, 0, &m) == ACIT_OK, "mirror after rotation");
    check_point(m, 0, 0, 2, 0);
    check_point(m, 4, 2, 6, 8);
    check(acit_frame_transform(4, 2, 8, 8, 4, 0, 0, &m) == ACIT_INVALID, "invalid rotation");
    check(acit_frame_transform(0, 2, 8, 8, 0, 0, 0, &m) == ACIT_INVALID, "empty source");
    check(acit_frame_transform(4, 2, std::numeric_limits<double>::infinity(), 8, 0, 0, 0, &m)
          == ACIT_INVALID, "infinite output size");
}

int reject(void *, const acit_frame *) {
    return 1;
}
}

int main() {
    verify_transforms();
    const std::unique_ptr<acit_session, decltype(&acit_destroy)> session(acit_create(), acit_destroy);
    auto *s = session.get();
    std::array<uint8_t, 24> pixels{};
    pixels[19] = 197;
    Observation seen;
    const auto deliver = [&] {
        return acit_deliver(s, pixels.data(), pixels.size(), 12, inspect, &seen);
    };

    check(acit_start(s, 2, 2, 0) == ACIT_INVALID, "invalid fps");
    check(acit_start(s, 2, 2, 30) == ACIT_OK, "start");
    check(acit_start(s, 2, 2, 30) == ACIT_STATE, "reject concurrent session");
    check(acit_deliver(s, pixels.data(), 23, 12, inspect, &seen) == ACIT_INVALID, "short input");
    check(deliver() == ACIT_OK && seen.sequence == 0 && seen.timestamp == 0 &&
          seen.last_pixel == 197, "deliver first frame");
    check(acit_pause(s) == ACIT_OK && deliver() == ACIT_STATE, "pause");
    check(acit_resume(s) == ACIT_OK && deliver() == ACIT_OK, "resume");
    check(seen.sequence == 1 && seen.timestamp == 33'333'333, "second frame timing");
    for (int i = 2; i <= 30; ++i) {
        check(deliver() == ACIT_OK, "deliver frame");
    }
    check(seen.sequence == 30 && seen.timestamp == 1'000'000'000, "no timestamp drift");
    check(acit_deliver(s, pixels.data(), pixels.size(), 12, reject, nullptr) == ACIT_CONSUMER_ERROR,
          "consumer failure");
    check(deliver() == ACIT_STATE && acit_delivered(s) == 31, "failure stops delivery");
    for (int i = 0; i < 100; ++i) {
        acit_stop(s);
        check(acit_start(s, 2, 2, 30) == ACIT_OK && deliver() == ACIT_OK &&
              seen.sequence == 0 && seen.timestamp == 0, "repeatable lifecycle");
    }
    acit_stop(s);
    check(deliver() == ACIT_STATE, "stop");
}
