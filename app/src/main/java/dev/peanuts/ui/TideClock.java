package dev.peanuts.ui;

/** One revolution in 16 seconds of visible Home time. All timestamps are monotonic. */
final class TideClock {
    static final long PERIOD_NS = 16_000_000_000L;
    private long last = -1;
    private long elapsed;

    void pause() { last = -1; }

    float phase(long now) {
        if (last >= 0) elapsed = (elapsed + Math.max(0, now - last)) % PERIOD_NS;
        last = now;
        return (float)(elapsed * (2 * Math.PI / PERIOD_NS));
    }
}
