#include "acit_session.h"

#include <algorithm>
#include <cmath>
#include <limits>
#include <new>

enum class State { idle, running, paused, failed };

struct acit_session {
    State state = State::idle;
    uint32_t width = 0;
    uint32_t height = 0;
    uint32_t fps = 0;
    uint64_t delivered = 0;
};

acit_session *acit_create() {
    return new (std::nothrow) acit_session{};
}

void acit_destroy(acit_session *session) {
    delete session;
}

acit_result acit_start(acit_session *session, uint32_t width, uint32_t height, uint32_t fps) {
    if (!session || width == 0 || height == 0 || width > 8192 || height > 8192 ||
        fps == 0 || fps > 240) {
        return ACIT_INVALID;
    }
    if (session->state != State::idle) {
        return ACIT_STATE;
    }
    *session = {State::running, width, height, fps, 0};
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
    if (!rgba || !consume || row_stride < row_bytes ||
        row_stride > byte_count / session->height) {
        return ACIT_INVALID;
    }

    constexpr uint64_t ns_per_second = 1'000'000'000;
    const uint64_t sequence = session->delivered;
    const uint64_t seconds = sequence / session->fps;
    const uint64_t fraction = (sequence % session->fps) * ns_per_second / session->fps;
    if (seconds > (std::numeric_limits<int64_t>::max() - fraction) / ns_per_second) {
        session->state = State::failed;
        return ACIT_STATE;
    }
    const acit_frame frame{rgba, row_stride * session->height, row_stride, session->width,
                            session->height, sequence,
                            static_cast<int64_t>(seconds * ns_per_second + fraction)};
    if (consume(context, &frame) != 0) {
        session->state = State::failed;
        return ACIT_CONSUMER_ERROR;
    }
    ++session->delivered;
    return ACIT_OK;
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
