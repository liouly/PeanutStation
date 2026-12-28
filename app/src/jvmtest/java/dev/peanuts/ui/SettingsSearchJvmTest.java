// SettingsSearch on the JVM (tests/test_settings_search.py); prints "ok <n>" or throws
package dev.peanuts.ui;

import dev.peanuts.app.R;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class SettingsSearchJvmTest {
    private static int n;
    private static final UiWords words = new UiWords(i -> R.EN[i], i -> R.ZH[i], R.LEGACY);

    private static void eq(Object want, Object got) {
        n++;
        if (!String.valueOf(want).equals(String.valueOf(got))) throw new AssertionError("\nwant: " + want + "\n got: " + got);
    }

    private static final List<String> TITLES = new ArrayList<>(), TEXTS = new ArrayList<>();

    /** Every row of the sections in their order, with the value a fresh install shows */
    private static void table() {
        for (SettingsSections.Section s : SettingsSections.ALL)
            for (SettingsSections.Group g : s.groups)
                for (SettingsSections.Row r : g.rows) {
                    SettingsHelp.Help h = SettingsHelp.of(r.title);
                    TITLES.add(r.title);
                    TEXTS.add(words.search(r.title, s.label, g.label, h == null ? null : h.deflt));
                    if (!Arrays.asList("amiibo", "peanuts-native.dev").contains(r.title)) translated(r.title, r.title);
                    eq(false, words.zh(s.label).equals(s.label));
                    if (!Arrays.asList("PC", "amiibo").contains(g.label)) eq(false, words.zh(g.label).equals(g.label));
                }
    }

    private static List<String> find(String q) {
        List<String> out = new ArrayList<>();
        for (int i : SettingsSearch.find(TITLES, TEXTS, q)) out.add(TITLES.get(i));
        return out;
    }

    public static void main(String[] a) {
        // Advanced's rule: every word, anywhere in the text, case and spaces do not matter
        eq("[]", Arrays.toString(SettingsSearch.words("   ")));
        eq("[fsr, sharp]", Arrays.toString(SettingsSearch.words("  FSR   Sharp ")));
        eq(true, SettingsSearch.matches("FSR sharpness, how strongly", SettingsSearch.words("sharp fsr")));
        eq(false, SettingsSearch.matches("FSR sharpness", SettingsSearch.words("fsr blur")));
        eq(true, SettingsSearch.matches(null, new String[0]));

        table();
        eq("上次游玩", words.zh("Last time"));
        eq("着色器", words.zh("Shaders"));
        eq("游玩报告卡片", words.zh("Session card"));
        eq("分享文本", words.zh("Share text"));
        eq("帧率上限 30 帧，正在记录着色器", words.sessionSettings("30 fps limit, learning shaders"));
        eq("30 fps limit", words.get(false, R.string.session_cap, 30));
        eq("每 2 秒 12 次", words.get(true, R.string.pn23_turbo_rate, 12, 2));
        eq("12 times in 2 seconds", words.get(false, R.string.pn23_turbo_rate, 12, 2));
        eq("以 Start 继续", words.get(true, R.string.pn23_user_resume, "Start"));
        eq(0, UiWords.choice(null));
        eq(0, UiWords.choice("unknown"));
        eq(true, UiWords.chinese(UiWords.choice(UiWords.DEFAULT), java.util.Locale.US));
        eq(false, UiWords.chinese(UiWords.choice("en"), java.util.Locale.CHINA));
        eq(true, UiWords.chinese(UiWords.choice("system"), java.util.Locale.CHINA));
        eq(false, UiWords.chinese(UiWords.choice("system"), java.util.Locale.JAPAN));
        for (int i = 0; i < 3; i++) eq(i, UiWords.choice(UiWords.code(i)));
        eq("[Console language, App language]", find("语言"));
        eq("[App language]", find("界面语言"));
        eq("[Console language]", find("主机语言"));
        eq("[GPU driver]", find("GPU 驱动"));
        eq("/sdcard/Download/Play.nup", words.zh("/sdcard/Download/Play.nup"));
        eq("暂不支持", words.zh("Not Supported Yet"));
        eq("管理", words.zh("Manage"));
        for (String title : SettingsHelp.titles()) translated(title, SettingsHelp.of(title).text);
        for (String title : GameHelp.titles()) translated(title, GameHelp.of(title));
        for (String name : Arrays.asList("Peanuts Local", "Link Play", "Lossless.dll", "Nextendo", "Switch 2 Edition"))
            eq(name, words.zh(name));
        eq("宽高比", words.zh("Aspect ratio"));
        eq("手柄振动", words.zh("Rumble"));
        eq("加入房间", words.zh("Join a room"));
        eq("切换至 Player", words.get(true, R.string.settings_user_switch, "Player"));
        eq("Switch to Player", words.get(false, R.string.settings_user_switch, "Player"));
        eq("4 份存档", words.get(true, R.string.settings_save_many, 4));
        eq("设备自带的 Adreno 840 驱动。", words.get(true, R.string.settings_system_gpu, "Adreno 840"));
        eq("版本 Vulkan 1.4.370，作者 StevenMXZ", words.get(true, R.string.settings_driver_both,
                words.get(true, R.string.settings_driver_version, "Vulkan 1.4.370"), "StevenMXZ"));
        for (String row : Arrays.asList("No controller connected. Buttons, set-up, sticks and rumble for each one",
                "No Miis yet, shared by every user", "Can this phone run your games?", "Needs no game", "The newest log",
                "Hidden: a game with Resolution choices shows just those", "1x (the game's own)",
                "While Home shows a game being prepared", "Choose a screen to go to its settings."))
            translated(row, row);
        for (DeviceScreens.Kind k : DeviceScreens.Kind.values()) for (int bits = 0; bits < 64; bits++) {
            DeviceScreens.State s = new DeviceScreens.State();
            s.tv = (bits & 1) != 0;
            s.tvPlay = (bits & 2) != 0;
            s.tvCompanion = (bits & 4) != 0;
            s.beside = (bits & 8) != 0;
            s.swap = (bits & 16) != 0;
            s.clipOn = (bits & 32) != 0;
            eq(DeviceScreens.line(k, s), SettingsText.screenLine(words, false, k, s));
            eq(true, SettingsText.screenLine(words, true, k, s).contains("游戏"));
            for (DeviceScreens.Box box : DeviceScreens.picture(k, s)) {
                if (box.group == null) continue;
                eq(true, SettingsText.screenDescription(words, true, box).contains("打开"));
                if (!"Android".equals(box.word)) translated(box.word, box.word);
            }
        }
        eq("正在转译  76 %", words.gameState("Building 76 %"));
        eq("排队中  2 / 4", words.gameState("Queued, 2 of 4"));
        eq("查看转译任务", words.zh("Open Builds"));
        eq("游戏启动失败", words.zh("The game stopped while starting"));
        eq("[]", find(""));
        eq("[]", find("  "));
        // the title first: a title that starts with the words, then one that has them, then a row whose text has them
        eq("[Upscaler, Tester settings]", find("upscaler"));
        eq("[Frame rate cap, Dynamic resolution, Frame generation options, Overlay]", find("frame rate"));   // the options' target frame rate
        eq("[Keys]", find("prod.keys"));   // what it does
        eq("[Console language, Console mode, Console home (default launcher), Keys, Firmware, Time of day, Users, Miis, Home sound effects]", find("console"));
        eq("[Console home (default launcher)]", find("主机模式（默认桌面）"));
        eq("[Console home (default launcher)]", find("启动器模式"));
        eq("[Picture-in-picture on Home]", find("画中画"));
        eq("[Picture-in-picture on Home]", find("PiP"));
        eq("[Run setup again]", find("重新运行引导"));
        eq("[Console language, App language, Sync game info]", find("language"));
        eq("[Sync game info, App language]", find("interface language"));
        eq("[Home music]", find("主页背景音乐"));
        eq("[GPU driver, Graphics driver notice, Readiness check, Graphics self-test, ADB control (debug)]", find("driver"));   // Smooth Experience's part (a title)
        eq("[Free up space, Load NSP / XCI directly, Storage]", find("space"));
        eq("[Miis, amiibo, amiibo pictures, Firmware]", find("mii"));   // the firmware brings the Mii parts; amiibo has the letters too
        eq("[Upscaler]", find("sgsr"));   // its default
        eq("[]", find("nothing like this"));
        eq("[Controllers]", find("RUMBLE controller"));   // rumble lives on the Controllers page
        eq("[Controllers]", find("button mapping"));

        System.out.println("ok " + n);
    }
    private static void translated(String title, String source) {
        if (source != null && !source.isEmpty() && source.equals(words.zh(source)))
            throw new AssertionError("Missing Chinese help for " + title + ": " + source);
    }
}
