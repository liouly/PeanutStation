package dev.nxnative.android;

import java.util.Arrays;

public final class OutputSizeJvmTest {
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }

    public static void main(String[] args) {
        String build = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
        String plan = build + ",ratio_fmov,m0x4,00000000";
        check(OutputSize.supports(plan, build));
        check(!OutputSize.supports(plan, null));
        check(!OutputSize.supports(plan, "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"));
        check(!OutputSize.supports(plan + ";" + build + ",width_u32,m0x8,00000000", build));
        for (String bad : new String[]{null, "screen", "output:1x0", "output:1920x0", "output:9999x9999",
                "output:1920x-1", "output:11x11", "output:4000x1000", "output:2000x3000", "output:4096x2160",
                "output:1920x1080x", "output:2147483648x1024"}) check(OutputSize.parse(bad) == null);
        check(OutputSize.selected(OutputSize.AUTO));
        check("2400:1080".equals(OutputSize.automatic(1080,2400,true)));
        check("4:5".equals(OutputSize.automatic(1080,2400,false)));
        check("1921:1080".equals(OutputSize.automatic(1921,1080,false)));
        check("399:100".equals(OutputSize.automatic(4000,1000,false)));
        check(OutputSize.automatic(0,0,true) == null);
        for (String valid : new String[]{"1920x1200","2520x1080","3840x1080","5120x1440","3840x2160","1921x1080","1240x1080"}) {
            OutputSize size = OutputSize.parse("output:" + valid);
            check(size.shape().equals(valid.replace('x', ':')));
            check(Arrays.equals(size.bounds(size.width,size.height,.5f,.5f,false),new int[]{0,0,size.width,size.height}));
        }
        OutputSize wide = OutputSize.parse("output:3840x1080");
        check(Arrays.equals(wide.bounds(1920,1080,.5f,.5f,false),new int[]{0,270,1920,540}));
        check(Arrays.equals(wide.bounds(1920,1080,0,1,false),new int[]{0,540,1920,540}));
        check(Arrays.equals(wide.bounds(1920,1080,0,1,true),new int[]{0,0,1920,1080}));
        check(Arrays.equals(OutputSize.parse("output:1920x1200").bounds(2400,1080,.5f,.5f,false),
                new int[]{336,0,1728,1080}));
        System.out.println("ok");
    }
}
