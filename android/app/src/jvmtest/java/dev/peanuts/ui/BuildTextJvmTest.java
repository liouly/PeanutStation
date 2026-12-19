package dev.peanuts.ui;

import dev.nxnative.android.R;
import dev.peanuts.build.BuildTime;
import java.util.Locale;

public final class BuildTextJvmTest {
    private static void check(String expected, String actual) {
        if (!expected.equals(actual)) throw new AssertionError(expected + " != " + actual);
    }

    public static void main(String[] args) {
        BuildText.Strings zh = (id, values) -> String.format(Locale.SIMPLIFIED_CHINESE, R.ZH[id], values);
        BuildText cn = new BuildText(zh);
        check("工作文件目录：Demo 100%/测试-work\n转译包目录：Demo: Pack folder: A",
                PackDetails.translate("Working files: Demo 100%/测试-work\nPack folder: Demo: Pack folder: A", zh::get));
        check("复制详情", zh.get(R.string.pack_copy));
        String stopped = zh.get(R.string.dialog_pack_failure, zh.get(R.string.pack_stop, "Demo 100%"));
        if (!stopped.contains("《Demo 100%》上次转译中断") || !stopped.endsWith("未更改任何文件。")) throw new AssertionError(stopped);
        BuildText en = new BuildText((id, values) -> String.format(Locale.ENGLISH, R.EN[id], values));
        check("游戏本体 v1", zh.get(R.string.bt_base, "v1"));
        check("约需 7.9 GB，当前可用 49.4 GB。", cn.space(8090L << 20, 50600L << 20));
        check("预计需要 1.0 GB。", cn.space(1L << 30, Long.MAX_VALUE));
        check("版本 1.0.0，678 KB，未安装", cn.companion("1.0.0", "678 KB", null, false));
        check("版本 1.0.0，678 KB，转译后安装", cn.companion("1.0.0", "678 KB", null, true));
        check("已安装 1.0.0，已是最新版本", cn.companion("1.0.0", "", "1.0.0", true));
        check("已安装 1，可更新至 2", cn.companion("2", "", "1", false));
        check("已安装 1，转译后更新至 2", cn.companion("2", "", "1", true));
        check("保留排队位置，使用本次所选文件", cn.keep(cn.place(1, 1)));
        check("保留排队位置（第 2 项，共 5 项），使用本次所选文件", cn.keep(cn.place(2, 5)));
        check("正在转译 45%", zh.get(R.string.bt_progress, 45));
        check("NSP/XCI，先导入再转译", zh.get(R.string.bt_import, "NSP/XCI"));
        BuildTime.Estimate estimate = new BuildTime.Estimate();
        estimate.total = 13 * 60_000;
        check("约 13 分钟（初步估算）", cn.estimate(estimate));
        check("About 13 minutes, a first guess", en.estimate(estimate));
        estimate.from = 1;
        check("约 13 分钟（根据本机 1 次转译估算）", cn.estimate(estimate));
        estimate.from = 4;
        check("约 13 分钟（根据本机 4 次转译估算）", cn.estimate(estimate));
        check("", cn.left(-1));
        check("剩余不到 1 分钟", cn.left(59999));
        check("剩余约 1 小时 20 分钟", cn.left(80 * 60000L));
        check("约 2 小时", cn.about(119 * 60000L));
        for (int m = 0; m < 250; m++) check(BuildTime.about(m * 60000L), en.about(m * 60000L));
    }
}
