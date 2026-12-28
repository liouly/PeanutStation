package dev.peanuts.ui;

/** Count completed presses from one button on one device. A held key never repeats. */
final class WakePresses {
    static final long TIMEOUT = 2500;
    static final int TOUCH = -1;
    final int required;
    private int last, device, count;
    private int held, source;
    private long at;

    WakePresses(boolean triple) { required = triple ? 3 : 1; }

    void down(int key, int id) {
        if (held == 0) {
            held = key;
            source = id;
        }
    }

    int up(int key, int id, boolean cancelled, long now) {
        if (key != held || id != source) return 0;
        held = 0;
        return cancelled ? 0 : hit(key, id, now);
    }

    int tap(long now) {
        return held == 0 ? hit(TOUCH, 0, now) : 0;
    }

    private int hit(int key, int id, long now) {
        if (key != last || id != device || now - at >= TIMEOUT) count = 0;
        last = key;
        device = id;
        at = now;
        return ++count;
    }

    void reset() { held = count = 0; }
}
