package dev.peanuts.ui;

public final class WakePressesJvmTest {
    private static void expect(int actual, int wanted) {
        if (actual != wanted) throw new AssertionError(actual + " != " + wanted);
    }

    private static int press(WakePresses p, int key, int device, long now) {
        p.down(key, device);
        return p.up(key, device, false, now);
    }

    public static void main(String[] args) {
        WakePresses p = new WakePresses(true);
        expect(p.required, 3);
        expect(p.up(96, 1, false, 0), 0);
        p.down(96, 1);
        p.down(96, 1);
        expect(p.tap(2), 0);
        expect(p.up(96, 1, false, 10), 1);
        expect(p.up(96, 1, false, 11), 0);
        expect(press(p, 96, 1, 20), 2);
        expect(press(p, 99, 1, 30), 1);
        expect(press(p, 99, 2, 40), 1);
        p.down(99, 2);
        expect(p.up(99, 2, true, 50), 0);
        expect(press(p, 99, 2, 60), 2);
        expect(press(p, 99, 2, 60 + WakePresses.TIMEOUT), 1);
        expect(p.tap(3000), 1);
        expect(p.tap(3100), 2);
        expect(p.tap(3200), p.required);
        p.reset();
        expect(p.tap(3300), 1);
        p.down(96, 1);
        p.reset();
        expect(p.up(96, 1, false, 3400), 0);
        for (int i = 1; i <= 3; i++) expect(press(p, 96, 1, 3500 + i), i);
        WakePresses single = new WakePresses(false);
        expect(single.required, 1);
        expect(press(single, 96, 1, 10), single.required);
    }
}
