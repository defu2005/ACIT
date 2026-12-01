#ifndef ACIT_SESSION_H
#define ACIT_SESSION_H

#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef struct acit_session acit_session;

typedef enum acit_result {
    ACIT_OK = 0,
    ACIT_INVALID = 1,
    ACIT_STATE = 2,
    ACIT_CONSUMER_ERROR = 3
} acit_result;

typedef struct acit_transform {
    double a;
    double b;
    double c;
    double d;
    double tx;
    double ty;
} acit_transform;

/* Maps top-left-origin source pixels to top-left-origin output pixels.
 * Clockwise quarter turns precede horizontal mirroring in output space.
 * A zero fill flag fits inside the output. Fill uses a centered crop.
 */
acit_result acit_frame_transform(double source_width, double source_height,
                                 double width, double height, uint32_t quarter_turns,
                                 int mirror, int fill, acit_transform *transform);

typedef struct acit_frame {
    const uint8_t *rgba;
    size_t byte_count;
    size_t row_stride;
    uint32_t width;
    uint32_t height;
    uint64_t sequence;
    int64_t presentation_ns;
} acit_frame;

/* The consumer reads the frame synchronously. Pixels are borrowed for the call.
 * Run all operations on one serial context. Callbacks must not reenter a session.
 * Return zero to accept the frame. A consumer error stops delivery until reset.
 */
typedef int (*acit_consumer)(void *context, const acit_frame *frame);

acit_session *acit_create(void);
void acit_destroy(acit_session *session);
acit_result acit_start(acit_session *session, uint32_t width, uint32_t height, uint32_t fps);
acit_result acit_pause(acit_session *session);
acit_result acit_resume(acit_session *session);
void acit_stop(acit_session *session);
acit_result acit_deliver(acit_session *session, const uint8_t *rgba, size_t byte_count,
                         size_t row_stride, acit_consumer consume, void *context);
uint64_t acit_delivered(const acit_session *session);

typedef enum acit_pixel_format {
    ACIT_RGBA8888 = 0,
    ACIT_BGRA8888 = 1,
    ACIT_NV12 = 2,
    ACIT_NV21 = 3,
    ACIT_I420 = 4,
    ACIT_YUV_420_888 = 5
} acit_pixel_format;

enum { ACIT_MAX_PLANES = 3 };

typedef struct acit_plane {
    const uint8_t *data;
    size_t byte_count;
    size_t row_stride;
    size_t pixel_stride;
} acit_plane;

typedef struct acit_frame_view {
    acit_plane planes[ACIT_MAX_PLANES];
    uint32_t plane_count;
    uint32_t width;
    uint32_t height;
    acit_pixel_format format;
    uint64_t sequence;
    int64_t presentation_ns;
} acit_frame_view;

/* The session uses one agreed format, size and frame rate until stopped.
 * RGBA/BGRA use one packed plane, NV12/NV21 use Y and interleaved chroma,
 * and I420/YUV_420_888 use Y, U and V planes. The flex format supports
 * strided and aliased chroma views. Chroma dimensions round up.
 *
 * Inputs are borrowed for the synchronous callback, with the same serial
 * and failure contract as acit_deliver. The view reports the minimum
 * readable span of each plane, excluding padding after its last row.
 */
typedef int (*acit_frame_consumer)(void *context, const acit_frame_view *frame);

acit_result acit_start_format(acit_session *session, uint32_t width, uint32_t height,
                              uint32_t fps, uint32_t format);
acit_result acit_deliver_planes(acit_session *session, const acit_plane *planes,
                                uint32_t plane_count, acit_frame_consumer consume, void *context);
/* Delivers a source timestamp in nanoseconds relative to the producer's
 * timeline origin. The first accepted frame selects source or generated
 * timing until restart. Source timestamps must be nonnegative and strictly
 * increasing, including across pause and resume.
 */
acit_result acit_deliver_planes_at(acit_session *session, const acit_plane *planes,
                                   uint32_t plane_count, int64_t presentation_ns,
                                   acit_frame_consumer consume, void *context);

#ifdef __cplusplus
}
#endif

#endif
