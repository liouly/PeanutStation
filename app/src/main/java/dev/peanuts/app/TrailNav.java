package dev.peanuts.app;

/** Plateau only. Bearings are relative to the player, never the camera. */
final class TrailNav {
    static final class Step {
        final int page;
        final String title, text;
        final float turn;

        Step(int p, String t, String s, float a) {
            page = p;
            title = t;
            text = s;
            turn = a;
        }

        String line() {
            return title + "  " + text;
        }
    }

    String key = "";
    double best, prior;
    int away;

    void reset() {
        key = "";
    }

    static double wrap(double a) {
        return (a + 540) % 360 - 180;
    }

    static boolean field(double x, double y, double z) {
        return x >= -1660 && x <= -350 && z >= 1300 && z <= 2510 && y > 103 && y < 440;
    }

    Step at(int flags, double x, double y, double z, double heading) {
        if (flags < 0 || !field(x, y, z)) {
            reset();
            return null;
        }
        int p = TrailProgress.step(flags);
        double tx = 0, tz = 0;
        String goal, action;
        boolean terminal = true;
        if (p == 0) {
            if ((flags & 16384) == 0) {
                goal = "希卡石板";
                tx = -1124.96;
                tz = 1903.15;
                action = "对着蓝光，按 A 拿石板";
                terminal = false;
            } else if ((flags & 32768) == 0 && z > 1874 && x < -1085) {
                goal = "门旁石台";
                tx = -1096.05;
                tz = 1879.34;
                action = "面向石台，出现调查按 A";
            } else if ((flags & 32768) == 0 && x < -1062) {
                goal = "洞口";
                tx = -1065.75;
                tz = 1842.42;
                action = "朝亮处爬出山洞";
                terminal = false;
            } else if (x < -955) {
                goal = "篝火旁的爷爷";
                tx = -980;
                tz = 1870;
                action = "按 A 打招呼，再沿小路走";
                terminal = false;
            } else {
                goal = "沿小路下坡";
                tx = -804;
                tz = 1791;
                action = "听听神秘的声音";
                terminal = false;
            }
        } else if (p == 1) {
            goal = "初始之塔";
            tx = -560.04;
            tz = 1694.86;
            action = "钻进石缝，面向石台按 A";
        } else if (p == 2) {
            goal = "塔下的爷爷";
            tx = -572.5;
            tz = 1696.5;
            action = "到地面再找爷爷交谈";
            terminal = false;
        } else if (p == 3) {
            goal = "磁力神庙";
            tx = -667.3;
            tz = 1515.17;
            action = "对着石台按 A 调查";
        } else if (p == 4) {
            goal = "炸弹神庙";
            tx = -452.7;
            tz = 1992.18;
            action = "对着石台按 A 调查";
        } else if (p == 5) {
            goal = "时间神庙";
            tx = -927.03;
            tz = 2315.23;
            action = "对着石台按 A 调查";
        } else if (p == 6) {
            reset();
            return new Step(p, "先准备保暖食物", "用暖暖草果做料理，再上雪山", Float.NaN);
        } else if (p == 7) {
            goal = "制冰神庙";
            tx = -1431.16;
            tz = 1987.36;
            action = "对着石台按 A 调查";
        } else if (p == 8) {
            goal = "时光之神殿";
            tx = -823.26;
            tz = 2031.48;
            action = "面向女神像按 A 祈祷";
            terminal = false;
        } else {
            reset();
            return null;
        }
        double dx = tx - x, dz = tz - z, dist = Math.hypot(dx, dz);
        double turn =
                Double.isFinite(heading)
                        ? wrap(Math.toDegrees(Math.atan2(dx, -dz)) - heading)
                        : Double.NaN;
        if (!key.equals(goal) || Math.abs(prior - dist) > 20) {
            key = goal;
            best = prior = dist;
            away = 0;
        }
        if (dist < best) {
            best = dist;
            away = 0;
        }
        if (dist < prior - .35) {
            away = 0;
            best = dist;
        }
        if (dist > prior + .15) away++;
        prior = dist;
        boolean warn = dist - best >= 7 && away >= 4 && Math.abs(turn) > 115;
        boolean close = dist <= (p == 1 ? 10 : terminal ? 3.3 : 5);
        if (!warn && Math.abs(turn) < 65) {
            away = 0;
            best = dist;
        }
        String dir =
                Double.isNaN(turn)
                        ? "看小地图"
                        : Math.abs(turn) < 25
                                ? "向前走"
                                : Math.abs(turn) > 150 ? "转身看看" : turn > 0 ? "往右转" : "往左转";
        if (p == 2 && y > 202) return new Step(p, "从塔上下来", "沿小平台慢慢下，别直接跳", Float.NaN);
        String title = goal + " " + Math.round(dist) + " 米";
        String hint = close ? action : warn ? "走远啦，转身看看" : dir;
        return new Step(p, title, hint, close ? Float.NaN : (float) turn);
    }
}