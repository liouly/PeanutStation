package dev.nxnative.android;

// Output buffer and camera shape are chosen together. The game's internal render scale is independent.
final class OutputSize {
    static final String AUTO = "output:auto";
    final int width, height;

    private OutputSize(int w, int h) { width = w; height = h; }

    // Only exact-build camera plans whose entire matched set can take a float literal.
    static boolean supports(String plan, String build) {
        if (build == null || !build.matches("[0-9a-f]{32}") || plan == null) return false;
        boolean found = false;
        for (String row : plan.split(";")) {
            if (!row.startsWith(build + ",")) continue;
            if (row.startsWith(build + ",center_xy,") || row.startsWith(build + ",center_x,") || row.startsWith(build + ",center_y,")) continue;
            if (!row.startsWith(build + ",ratio_fmov,") && !row.startsWith(build + ",perspective_pair,")) return false;
            found = true;
        }
        return found;
    }

    static OutputSize parse(String value) {
        if (value == null || !value.matches("output:[0-9]{1,4}x[0-9]{1,4}")) return null;
        int x = value.indexOf('x');
        int w = Integer.parseInt(value.substring(7, x)), h = Integer.parseInt(value.substring(x + 1));
        if (w < 240 || h < 240 || w > 8192 || h > 8192 || (long)w * h > 3840L * 2160 ||
                w * 5 < h * 4 || w >= h * 4) return null;
        return new OutputSize(w, h);
    }

    static boolean selected(String value) { return AUTO.equals(value) || parse(value) != null; }

    static String automatic(int w, int h, boolean landscape) {
        if (w <= 0 || h <= 0) return null;
        if (landscape && w < h) return automatic(h, w, false);
        if (5L * w < 4L * h) return "4:5";
        if (w >= 4L * h) return "399:100";
        return w + ":" + h;
    }

    String shape() { return width + ":" + height; }
    String label() { return width + " × " + height; }

    // The surface and touch layer share a parent-sized area, including in companion mode.
    int[] bounds(int w, int h, float x, float y, boolean stretch) {
        double s = Math.min((double) w / width, (double) h / height);
        int dw = stretch ? w : (int) Math.round(width * s);
        int dh = stretch ? h : (int) Math.round(height * s);
        return new int[] {Math.round((w - dw) * x), Math.round((h - dh) * y), dw, dh};
    }
}
