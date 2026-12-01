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

void verify_plane_delivery(acit_session *session) {
    // 3x3 luma and 2x2 chroma. Final row padding is deliberately absent.
    const std::array<uint8_t, 11> y{10, 11, 12, 0, 13, 14, 15, 0, 16, 17, 18};
    const std::array<uint8_t, 8> uv{20, 30, 21, 31, 22, 32, 23, 33};
    const std::array<uint8_t, 4> u{20, 21, 22, 23};
    const std::array<uint8_t, 4> v{30, 31, 32, 33};
    const std::array<uint8_t, 4> packed{7, 15, 23, 255};
    struct Fixture {
        acit_pixel_format format;
        uint32_t width;
        uint32_t height;
        uint32_t plane_count;
        std::array<acit_plane, ACIT_MAX_PLANES> planes;
        std::array<uint8_t, ACIT_MAX_PLANES> last_byte;
    };
    const acit_plane luma{y.data(), y.size(), 4, 1};
    const acit_plane pixel{packed.data(), packed.size(), 8, 4};
    const std::array<Fixture, 6> fixtures{{
        {ACIT_RGBA8888, 1, 1, 1, {{pixel}}, {{255}}},
        {ACIT_BGRA8888, 1, 1, 1, {{pixel}}, {{255}}},
        {ACIT_NV12, 3, 3, 2, {{luma, {uv.data(), uv.size(), 4, 2}}}, {{18, 33}}},
        {ACIT_NV21, 3, 3, 2, {{luma, {uv.data(), uv.size(), 4, 2}}}, {{18, 33}}},
        {ACIT_I420, 3, 3, 3, {{luma, {u.data(), u.size(), 2, 1},
                               {v.data(), v.size(), 2, 1}}}, {{18, 23, 33}}},
        {ACIT_YUV_420_888, 3, 3, 3, {{luma, {uv.data(), uv.size(), 4, 2},
                                       {uv.data() + 1, uv.size() - 1, 4, 2}}}, {{18, 23, 33}}},
    }};
    struct Expected {
        const Fixture &fixture;
        uint64_t calls = 0;
    };
    const auto inspect_planes = +[](void *context, const acit_frame_view *frame) {
        auto &expected = *static_cast<Expected *>(context);
        const auto &fixture = expected.fixture;
        check(frame->format == fixture.format && frame->width == fixture.width &&
              frame->height == fixture.height && frame->plane_count == fixture.plane_count,
              "negotiated format and dimensions");
        for (uint32_t index = 0; index < frame->plane_count; ++index) {
            const auto &plane = frame->planes[index];
            const auto &input = fixture.planes[index];
            const size_t span = fixture.format == ACIT_YUV_420_888 && index == 1
                ? input.byte_count - 1 : input.byte_count;
            check(plane.data == input.data && plane.byte_count == span &&
                  plane.row_stride == input.row_stride && plane.pixel_stride == input.pixel_stride &&
                  plane.data[span - 1] == fixture.last_byte[index], "borrowed plane content and span");
        }
        check(frame->sequence == expected.calls &&
              frame->presentation_ns == static_cast<int64_t>(expected.calls * 1'000'000'000 / 60),
              "plane sequence and timestamp");
        ++expected.calls;
        return 0;
    };
    check(acit_start_format(session, 1, 1, 60, UINT32_MAX) == ACIT_INVALID, "unrecognized format");
    for (const auto &fixture : fixtures) {
        Expected expected{fixture};
        check(acit_start_format(session, fixture.width, fixture.height, 60, fixture.format) == ACIT_OK,
              "start plane session");
        auto bad = fixture.planes;
        bad[0].byte_count--;
        check(acit_deliver_planes(session, bad.data(), fixture.plane_count, inspect_planes, &expected)
              == ACIT_INVALID, "reject truncated plane");
        bad = fixture.planes;
        bad[0].pixel_stride = 0;
        check(acit_deliver_planes(session, bad.data(), fixture.plane_count, inspect_planes, &expected)
              == ACIT_INVALID, "reject zero pixel stride");
        check(acit_deliver_planes(session, fixture.planes.data(), 0, inspect_planes, &expected)
              == ACIT_INVALID, "reject wrong plane count");
        for (int frame = 0; frame < 2; ++frame) {
            check(acit_deliver_planes(session, fixture.planes.data(), fixture.plane_count,
                                      inspect_planes, &expected) == ACIT_OK, "deliver planes");
        }
        check(expected.calls == 2 && acit_delivered(session) == 2, "count only accepted planes");
        acit_stop(session);
    }
}

void verify_source_timestamps(acit_session *session) {
    const std::array<uint8_t, 4> pixels{7, 15, 23, 255};
    const acit_plane plane{pixels.data(), pixels.size(), 4, 4};
    Observation seen{};
    const auto observe = +[](void *context, const acit_frame_view *frame) {
        auto &value = *static_cast<Observation *>(context);
        value = {frame->sequence, frame->presentation_ns, frame->planes[0].data[3]};
        return 0;
    };
    const auto timed = [&](int64_t ns) {
        return acit_deliver_planes_at(session, &plane, 1, ns, observe, &seen);
    };
    const auto generated = [&] { return acit_deliver_planes(session, &plane, 1, observe, &seen); };
    check(acit_start_format(session, 1, 1, 30, ACIT_BGRA8888) == ACIT_OK, "start source clock");
    check(timed(-1) == ACIT_INVALID && acit_delivered(session) == 0, "reject negative source time");
    check(timed(0) == ACIT_OK && seen.sequence == 0 && seen.timestamp == 0 && seen.last_pixel == 255,
          "deliver first timed frame");
    check(generated() == ACIT_STATE, "reject generated clock in a source-timed session");
    check(timed(41'000'117) == ACIT_OK && seen.sequence == 1 && seen.timestamp == 41'000'117,
          "preserve irregular source timestamp");
    check(timed(41'000'117) == ACIT_INVALID && timed(39'000'000) == ACIT_INVALID &&
          acit_delivered(session) == 2, "reject duplicate and backwards timestamps without counting frames");
    check(acit_pause(session) == ACIT_OK && timed(66'000'191) == ACIT_STATE, "pause timed delivery");
    check(acit_resume(session) == ACIT_OK && timed(66'000'191) == ACIT_OK &&
          seen.sequence == 2 && seen.timestamp == 66'000'191, "resume preserves source timing");
    acit_stop(session);

    check(acit_start_format(session, 1, 1, 30, ACIT_BGRA8888) == ACIT_OK &&
          timed(0) == ACIT_OK && seen.sequence == 0, "restart resets the source clock");
    acit_stop(session);
    check(acit_start_format(session, 1, 1, 30, ACIT_BGRA8888) == ACIT_OK &&
          generated() == ACIT_OK && timed(70'000'000) == ACIT_STATE &&
          generated() == ACIT_OK && seen.sequence == 1 && seen.timestamp == 33'333'333,
          "the generated clock keeps its cadence after a rejected clock change");
    acit_stop(session);
}
}

int main() {
    verify_transforms();
    const std::unique_ptr<acit_session, decltype(&acit_destroy)> session(acit_create(), acit_destroy);
    auto *s = session.get();
    verify_plane_delivery(s);
    verify_source_timestamps(s);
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
