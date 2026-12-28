#pragma once
#include <math.h>
#include <stdint.h>
#include <string.h>

// Profile callbacks classify a quad in the original, centred UI coordinate system.
enum { UI_QUAD_FLOATS = 140 }; // 560-byte vertex constants, including the local rectangle
typedef struct {
    uint64_t frame, vertex;
    unsigned w, h, format;
    const float *matrix;
} ui_quad;
typedef enum { UI_KEEP, UI_FILL, UI_COVER, UI_LEFT, UI_RIGHT, UI_TL, UI_TR, UI_BL, UI_BR } ui_anchor;
typedef ui_anchor (*ui_layout_fn)(const ui_quad *);

#include "01007EF00011E000/ui_layout.h"

static inline ui_layout_fn ui_layout_for(const char *build) {
    return botw_layout_for(build);
}

typedef int (*screen_target_fn)(uint32_t, uint32_t);
static inline screen_target_fn screen_target_for(const char *build) {
    return botw_layout_for(build) ? botw_screen_target : NULL;
}

static inline void ui_transform(ui_anchor a, float sx, float sy, float *x, float *y, float *w, float *h) {
    if (a == UI_KEEP) return;
    if (a == UI_FILL || a == UI_COVER) {
        if (a == UI_COVER) sx = sy = fminf(sx, sy);
        *x += (*w - *w / sx) * .5f;
        *y += (*h - *h / sy) * .5f;
        *w /= sx;
        *h /= sy;
        return;
    }
    int left = a == UI_LEFT || a == UI_TL || a == UI_BL;
    *x += (left ? -.5f : .5f) * (1 - sx) * *w;
    if (a != UI_LEFT && a != UI_RIGHT)
        *y += (a == UI_TL || a == UI_TR ? -.5f : .5f) * (1 - sy) * fabsf(*h);
}
