// SettingsSearch on the JVM (tests/test_settings_search.py); prints "ok <n>" or throws
package dev.peanuts.ui;

import dev.peanuts.app.R;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class SettingsSearchJvmTest {
    private static int n;
    private static final UiWords words = new UiWords(i -> R.EN[i], i -> R.ZH[i], R.LEGACY, java.util.Locale.CHINA);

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
                    eq(false, words.translate(s.label).equals(s.label));
                    if (!Arrays.asList("PC", "amiibo").contains(g.label)) eq(false, words.translate(g.label).equals(g.label));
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
        eq("上次游玩", words.translate("Last time"));
        eq("着色器", words.translate("Shaders"));
        eq("游玩报告卡片", words.translate("Session card"));
        eq("分享文本", words.translate("Share text"));
        eq("仅重新生成不兼容的部分", words.translate("Remakes what does not fit"));
        eq("从列表移除", words.translate("Remove from list"));
        eq("来自游戏", words.translate("From the game"));
        eq("已知问题", words.translate("Known issues"));
        eq("版本号 1114112，当前应用支持此版本，包含完整游戏（由更新数据打包）",
                words.fileDetail("update", "version 1114112, a build this app supports, a whole game (packed from an update dump)"));
        eq("追加内容 2", words.fileDetail("dlc", "add-on 2"));
        eq("Sample.nsp（追加内容 12）", words.fileDetail("dlc", "Sample.nsp (add-on 12)"));
        eq("Update.nsp（直接读取）", words.fileDetail("base", "Update.nsp (direct)"));
        eq("金手指 0", words.get(true, R.string.station_tab_cheats, 0));
        eq("模组 10", words.get(true, R.string.station_tab_mods, 10));
        eq("Cheats 125", words.get(false, R.string.station_tab_cheats, 125));
        eq("更新 1.6.0 或 1.9.0", words.get(true, R.string.station_file_update, words.get(true, R.string.station_catalog_or, "1.6.0", "1.9.0")));
        eq("1x（默认）", words.get(true, R.string.station_choice_default, "1x"));
        eq("存档位置：/data/Play", words.get(true, R.string.station_file_save, "/data/Play"));
        eq("帧率上限 30 帧，正在记录着色器", words.sessionSettings("30 fps limit, learning shaders"));
        eq("30 fps limit", words.get(false, R.string.session_cap, 30));
        eq("每 2 秒 12 次", words.get(true, R.string.pn23_turbo_rate, 12, 2));
        eq("12 times in 2 seconds", words.get(false, R.string.pn23_turbo_rate, 12, 2));
        eq("以 Start 继续", words.get(true, R.string.pn23_user_resume, "Start"));
        InterfaceLocales languages = new InterfaceLocales("zh-CN,fr,zh-CN");
        eq(0, languages.choice(null));
        eq(0, languages.choice("unknown"));
        eq(4, languages.size());
        eq(java.util.Locale.CHINA, languages.resolve(0, java.util.Locale.US));
        eq(java.util.Locale.ENGLISH, languages.resolve(languages.choice("en"), java.util.Locale.CHINA));
        eq(java.util.Locale.CHINA, languages.resolve(languages.choice("system"), java.util.Locale.TAIWAN));
        eq(java.util.Locale.ENGLISH, languages.resolve(2, java.util.Locale.JAPAN));
        eq(java.util.Locale.FRENCH, languages.resolve(2, java.util.Locale.CANADA_FRENCH));
        eq(java.util.Locale.FRENCH, languages.resolve(3, java.util.Locale.US));
        InterfaceLocales regions = new InterfaceLocales("zh-CN,zh-TW,pt-BR,fr,fr-CA");
        eq(java.util.Locale.TAIWAN, regions.resolve(2, java.util.Locale.forLanguageTag("zh-Hant-TW")));
        eq("pt-BR", regions.resolve(2, java.util.Locale.forLanguageTag("pt-PT")).toLanguageTag());
        eq(java.util.Locale.CANADA_FRENCH, regions.resolve(2, java.util.Locale.CANADA_FRENCH));
        for (int i = 0; i < languages.size(); i++) eq(i, languages.choice(languages.code(i)));
        UiWords french = new UiWords(i -> R.EN[i], i -> "fr:" + R.EN[i], R.LEGACY, java.util.Locale.FRENCH);
        eq("fr:Manage", french.translate("Manage"));
        eq("fr:Switch to Start", french.get(true, R.string.settings_user_switch, "Start"));
        eq("Play.nup", french.translate("Play.nup"));
        eq("[Console language, App language]", find("语言"));
        eq("[App language]", find("界面语言"));
        eq("[Console language]", find("主机语言"));
        eq("[GPU driver]", find("GPU 驱动"));
        eq("/sdcard/Download/Play.nup", words.translate("/sdcard/Download/Play.nup"));
        eq("暂不支持", words.translate("Not Supported Yet"));
        eq("管理", words.translate("Manage"));
        for (String title : SettingsHelp.titles()) translated(title, SettingsHelp.of(title).text);
        for (String title : GameHelp.titles()) translated(title, GameHelp.of(title));
        for (String name : Arrays.asList("Peanuts Local", "Link Play", "Lossless.dll", "Nextendo", "Switch 2 Edition"))
            eq(name, words.translate(name));
        eq("宽高比", words.translate("Aspect ratio"));
        eq("手柄振动", words.translate("Rumble"));
        eq("加入房间", words.translate("Join a room"));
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
        eq("查看转译任务", words.translate("Open Builds"));
        eq("游戏启动失败", words.translate("The game stopped while starting"));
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
        if (source != null && !source.isEmpty() && source.equals(words.translate(source)))
            throw new AssertionError("Missing Chinese help for " + title + ": " + source);
    }
}
