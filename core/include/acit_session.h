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

#ifdef __cplusplus
}
#endif

#endif
