#pragma once

// The four slate tabs share the backing, edge effects and segmented frame.
// Keep terrain, markers and focus rectangles in the same logical space.
static ui_anchor botw_slate(const ui_quad *q, float x, float y) {
    if ((q->w == 1278 && q->h == 387) ||
        (q->format == 0x49 && x == 0 && y == 0 &&
         (q->w == 512 || q->w == 256 || q->h == 162))) return UI_FILL;
    if (q->format == 0x49 && q->w == 256 && (fabsf(x) == 40 || fabsf(y) >= 304))
        return UI_FILL;
    if (q->format == 0x49 && q->w == 8 && x == 0 && fabsf(y) == 360) return UI_FILL;
    if (q->format == 0x3d && q->w == 110 && q->h == 720) return x < 0 ? UI_LEFT : UI_RIGHT;
    // Each corner has a diffuse layer, a mask and a glow. Small sprites at
    // the same x include the sensor and the last column of album cells.
    if ((q->format == 0x44 || q->format == 0x48) && (fabsf(y) == 360 || fabsf(x) == 640))
        return UI_FILL;
    if (fabsf(x) >= 480 && fabsf(y) >= 200 &&
        ((q->format == 0x4b && q->w == 128 && q->h == 128) ||
         (q->format == 0x49 && q->w >= 52 && q->h >= 42 && q->w != 90)))
        return UI_FILL;
    return UI_KEEP;
}

// The title uses layered, panning artwork, a pattern and a gradient. Loading
// draws a solid base and a top-anchored wipe before the tips and statistics.
static ui_anchor botw_layout(const ui_quad *q) {
    enum { NONE, ART, MENU, TIPS, NEXT, STATS, SLATE };
    static int phase;
    static uint64_t frame, loading;
    if (frame != q->frame) {
        frame = q->frame;
        phase = NONE;
    }
    if (q->vertex == 0x21fe759b8114941cULL) {
        // Text is instanced, with the corresponding panel drawn just before it.
        if (phase == TIPS) return UI_LEFT;
        if (phase == NEXT || phase == MENU) return UI_RIGHT;
        if (phase == STATS) return UI_TR;
        return UI_KEEP;
    }
    const float *m = q->matrix;
    if (!m || fabsf(m[27] + 989.09f) > .1f) return UI_KEEP;
    const float x = m[19], y = m[23];
    if (q->format == 0x46 && q->w == 1278 && q->h == 387 && x == 0 && y == 0)
        phase = SLATE;
    if (phase == SLATE) return botw_slate(q, x, y);
    // Quick select draws a mirrored shade over the scene and its blur.
    // The two horizontal repeats distinguish it from ordinary UI sprites.
    if (phase == NONE && q->format == 0x49 && q->w == 256 && q->h == 512 &&
        q->vertex == 0x71018be49e22ab4aULL && m[68] == 2 &&
        x == 0 && y == 0 && m[16] == 1 && m[21] == 1 && m[17] == 0 && m[20] == 0)
        return UI_FILL;
    // A captured scene already contains the fitted HUD. Its copy can be
    // 720p even when the destination is 1080p (a non-integer reduction).
    if (phase == NONE && q->format == 0x3d && q->w >= 320 && q->w * 9 == q->h * 16 &&
        x == 0 && y == 0 && m[16] == 1 && m[21] == 1 && m[17] == 0 && m[20] == 0)
        return UI_FILL;
    int solid = q->format == 0x49 && q->w == 8 && q->h == 8;
    if (solid && x == 0 && y == 360 &&
        (q->vertex == 0x4fb3d55c47745276ULL || q->vertex == 0x5275c47bd2f93f12ULL)) {
        loading = frame;
        phase = TIPS;
        return UI_FILL;
    }
    // During the first part of the title fade the cover is drawn directly
    // after the artwork. The logo and menu only appear later.
    // Save-list borders and their backing share the cover's 8x8 texture and
    // centred transform. Only covers and side gradients span the canvas height.
    if (solid && x == 0 && y == 0 && m[16] == 1 && m[21] == 1 &&
        fabsf(m[133]) >= 720 &&
        (phase <= MENU || (loading && frame - loading <= 1))) {
        phase = NONE;
        return UI_FILL;
    }
    if (phase >= TIPS) {
        if (y < -200) return x < 0 ? UI_BL : UI_BR;
        if (x > 0 && y > 120) { phase = STATS; return UI_TR; }
        if (x > 0) { phase = NEXT; return UI_RIGHT; }
        return UI_LEFT;
    }
    if (q->format == 0x49 && q->w == 512 && q->h == 512 && x == 0 && y == 0 && m[68] == 0) {
        phase = ART;
        return UI_COVER;
    }
    // The logo starts a separate group even when the artwork pass was skipped.
    if (q->format == 1 && q->w == 596 && q->h == 187 && x == 436 && y == 240)
        phase = MENU;
    if (phase == ART) {
        if (q->w >= 1280 && q->h >= 720) return UI_COVER;
        if (q->h >= 600) return UI_LEFT;
        if (q->format == 0x25 && q->w == 320 && q->h == 180) return UI_FILL;
        if (solid && (x == 160 || x == 640) && y == 0) return UI_FILL;
        if (x > 0 && y > 200) phase = MENU;
    }
    if (phase == MENU) {
        if (x <= 0 || q->format == 0x3d) { phase = NONE; return UI_KEEP; }
        if (x <= 640) return UI_RIGHT;
    }
    return UI_KEEP;
}

static inline ui_layout_fn botw_layout_for(const char *build) {
    return !strcmp(build, "cd57b23fa4bbad65803d9788c01821ee") ? botw_layout : NULL;
}

// Screen buffers and their downsampled passes. Allow a rounded texel at each
// edge of the dynamic-resolution grid. Maps and square shadow buffers keep their size.
static inline int botw_screen_target(uint32_t w, uint32_t h) {
    if (h < 45 || h > 1080 || w > 1920) return 0;
    return w * 9 + 16 >= h * 16 && h * 16 + 16 >= w * 9;
}
