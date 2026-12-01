#include "acit_session.h"

#include <algorithm>
#include <array>
#include <cmath>
#include <limits>
#include <new>
#include <optional>

enum class State { idle, running, paused, failed };

struct acit_session {
    State state = State::idle;
    uint32_t width = 0;
    uint32_t height = 0;
    uint32_t fps = 0;
    acit_pixel_format format = ACIT_RGBA8888;
    uint64_t delivered = 0;
    int64_t last_source_ns = -1;
};

namespace {

struct PlaneLayout {
    size_t sample_bytes;
    size_t pixel_stride;
};

struct FormatLayout {
    std::array<PlaneLayout, ACIT_MAX_PLANES> planes;
    uint32_t plane_count;
};

// A zero layout stride allows a caller-supplied stride for flexible chroma.
constexpr FormatLayout formats[] = {
    {{{{4, 4}}}, 1},                  // RGBA
    {{{{4, 4}}}, 1},                  // BGRA
    {{{{1, 1}, {2, 2}}}, 2},          // NV12
    {{{{1, 1}, {2, 2}}}, 2},          // NV21
    {{{{1, 1}, {1, 1}, {1, 1}}}, 3},  // I420
    {{{{1, 1}, {1, 0}, {1, 0}}}, 3},  // YUV_420_888
};

size_t plane_span(const acit_plane &plane, PlaneLayout layout, size_t columns, size_t rows) {
    if (!plane.data || plane.byte_count < layout.sample_bytes ||
        plane.pixel_stride < layout.sample_bytes ||
        (layout.pixel_stride && plane.pixel_stride != layout.pixel_stride) ||
        columns - 1 > (plane.byte_count - layout.sample_bytes) / plane.pixel_stride) {
        return 0;
    }
    const size_t row_bytes = (columns - 1) * plane.pixel_stride + layout.sample_bytes;
    if (plane.row_stride < row_bytes ||
        rows - 1 > (plane.byte_count - row_bytes) / plane.row_stride) {
        return 0;
    }
    return (rows - 1) * plane.row_stride + row_bytes;
}

template <typename Deliver>
acit_result deliver_frame(acit_session &session, std::optional<int64_t> source_ns, Deliver deliver) {
    constexpr uint64_t ns_per_second = 1'000'000'000;
    const uint64_t sequence = session.delivered;
    if (sequence != 0 && source_ns.has_value() != (session.last_source_ns >= 0)) {
        return ACIT_STATE;
    }
    int64_t presentation_ns;
    if (source_ns) {
        if (*source_ns <= session.last_source_ns) {
            return ACIT_INVALID;
        }
        presentation_ns = *source_ns;
    } else {
        const uint64_t seconds = sequence / session.fps;
        const uint64_t fraction = (sequence % session.fps) * ns_per_second / session.fps;
        if (seconds > (std::numeric_limits<int64_t>::max() - fraction) / ns_per_second) {
            session.state = State::failed;
            return ACIT_STATE;
        }
        presentation_ns = static_cast<int64_t>(seconds * ns_per_second + fraction);
    }
    if (deliver(sequence, presentation_ns) != 0) {
        session.state = State::failed;
        return ACIT_CONSUMER_ERROR;
    }
    if (source_ns) {
        session.last_source_ns = *source_ns;
    }
    ++session.delivered;
    return ACIT_OK;
}

}  // namespace

acit_session *acit_create() {
    return new (std::nothrow) acit_session{};
}

void acit_destroy(acit_session *session) {
    delete session;
}

acit_result acit_start(acit_session *session, uint32_t width, uint32_t height, uint32_t fps) {
    return acit_start_format(session, width, height, fps, ACIT_RGBA8888);
}

acit_result acit_start_format(acit_session *session, uint32_t width, uint32_t height,
                              uint32_t fps, uint32_t format) {
    if (!session || width == 0 || height == 0 || width > 8192 || height > 8192 ||
        fps == 0 || fps > 240 || format >= std::size(formats)) {
        return ACIT_INVALID;
    }
    if (session->state != State::idle) {
        return ACIT_STATE;
    }
    *session = {State::running, width, height, fps, static_cast<acit_pixel_format>(format), 0};
    return ACIT_OK;
}

acit_result acit_pause(acit_session *session) {
    if (!session || session->state != State::running) {
        return ACIT_STATE;
    }
    session->state = State::paused;
    return ACIT_OK;
}

acit_result acit_resume(acit_session *session) {
    if (!session || session->state != State::paused) {
        return ACIT_STATE;
    }
    session->state = State::running;
    return ACIT_OK;
}

void acit_stop(acit_session *session) {
    if (session) {
        session->state = State::idle;
    }
}

acit_result acit_deliver(acit_session *session, const uint8_t *rgba, size_t byte_count,
                         size_t row_stride, acit_consumer consume, void *context) {
    if (!session || session->state != State::running) {
        return ACIT_STATE;
    }
    const size_t row_bytes = static_cast<size_t>(session->width) * 4;
    if (session->format != ACIT_RGBA8888 || !rgba || !consume || row_stride < row_bytes ||
        row_stride > byte_count / session->height) {
        return ACIT_INVALID;
    }

    return deliver_frame(*session, std::nullopt, [&](uint64_t sequence, int64_t presentation_ns) {
        const acit_frame frame{rgba, row_stride * session->height, row_stride, session->width,
                               session->height, sequence, presentation_ns};
        return consume(context, &frame);
    });
}

namespace {

acit_result deliver_planes(acit_session *session, const acit_plane *planes,
                           uint32_t plane_count, std::optional<int64_t> source_ns,
                           acit_frame_consumer consume, void *context) {
    if (!session || session->state != State::running) {
        return ACIT_STATE;
    }
    const auto &layout = formats[static_cast<unsigned>(session->format)];
    if (!planes || !consume || plane_count != layout.plane_count) {
        return ACIT_INVALID;
    }

    acit_frame_view frame{};
    frame.plane_count = plane_count;
    frame.width = session->width;
    frame.height = session->height;
    frame.format = session->format;
    for (uint32_t index = 0; index < plane_count; ++index) {
        const size_t columns = index == 0 ? frame.width : (frame.width + 1) / 2;
        const size_t rows = index == 0 ? frame.height : (frame.height + 1) / 2;
        const size_t span = plane_span(planes[index], layout.planes[index], columns, rows);
        if (!span) {
            return ACIT_INVALID;
        }
        frame.planes[index] = planes[index];
        frame.planes[index].byte_count = span;
    }
    return deliver_frame(*session, source_ns, [&](uint64_t sequence, int64_t presentation_ns) {
        frame.sequence = sequence;
        frame.presentation_ns = presentation_ns;
        return consume(context, &frame);
    });
}

}  // namespace

acit_result acit_deliver_planes(acit_session *session, const acit_plane *planes,
                                uint32_t plane_count, acit_frame_consumer consume, void *context) {
    return deliver_planes(session, planes, plane_count, std::nullopt, consume, context);
}

acit_result acit_deliver_planes_at(acit_session *session, const acit_plane *planes,
                                   uint32_t plane_count, int64_t presentation_ns,
                                   acit_frame_consumer consume, void *context) {
    return deliver_planes(session, planes, plane_count, presentation_ns, consume, context);
}

uint64_t acit_delivered(const acit_session *session) {
    return session ? session->delivered : 0;
}

acit_result acit_frame_transform(double source_width, double source_height,
                                 double width, double height, uint32_t quarter_turns,
                                 int mirror, int fill, acit_transform *transform) {
    if (!transform || quarter_turns > 3 || !std::isfinite(source_width) ||
        !std::isfinite(source_height) || !std::isfinite(width) || !std::isfinite(height) ||
        source_width <= 0 || source_height <= 0 || width <= 0 || height <= 0) {
        return ACIT_INVALID;
    }
    const bool swap_dimensions = quarter_turns % 2 != 0;
    const double horizontal = width / (swap_dimensions ? source_height : source_width);
    const double vertical = height / (swap_dimensions ? source_width : source_height);
    const double scale = fill ? std::max(horizontal, vertical) : std::min(horizontal, vertical);
    if (!std::isfinite(scale) || scale <= 0) {
        return ACIT_INVALID;
    }

    constexpr int cosine[] = {1, 0, -1, 0};
    constexpr int sine[] = {0, 1, 0, -1};
    const double x_scale = mirror ? -scale : scale;
    const double a = cosine[quarter_turns] * x_scale;
    const double b = sine[quarter_turns] * scale;
    const double c = -sine[quarter_turns] * x_scale;
    const double d = cosine[quarter_turns] * scale;
    const double tx = width / 2 - a * (source_width / 2) - c * (source_height / 2);
    const double ty = height / 2 - b * (source_width / 2) - d * (source_height / 2);
    if (!std::isfinite(tx) || !std::isfinite(ty)) {
        return ACIT_INVALID;
    }
    *transform = {a, b, c, d, tx, ty};
    return ACIT_OK;
}
