package dev.peanuts.ui;

import android.app.Activity;
import android.content.Context;
import dev.peanuts.app.R;
import dev.peanuts.ingame.Look;
import java.util.List;

/** Station extensions. Unregistered keys keep the upstream renderer and its own component style. */
enum StationTheme {
    WHITE(Themes.NS, "NS Basic White", "Bright HOME menu and turquoise focus.",
            "SwitchLight", "ns", R.string.guide_white, Layout.NS, Audio.NS, Look.Palette.WHITE, true),
    BLACK(Themes.NS_DARK, "NS Basic Black", "Charcoal HOME menu and mint focus.",
            "SwitchDark", "ns", R.string.guide_black, Layout.NS, Audio.NS, Look.Palette.BLACK, false),
    STATION(Themes.PS5, "PS5", "Console home, flowing particles and glass panels.",
            "Glass", Themes.GLASS, 0, Layout.STATION, Audio.STATION, Look.Palette.STATION, false),
    UPSTREAM(null, null, null, null, null, 0, Layout.DEFAULT, Audio.DEFAULT, Look.Palette.CLASSIC, false);

    enum Layout { NS, STATION, DEFAULT }
    enum Audio { NS, STATION, DEFAULT }
    final String key, title, description, style, icon;
    final int guideLabel;
    final Layout layout;
    final Audio audio;
    final Look.Palette menu;
    final boolean light;

    StationTheme(String key, String title, String description, String style, String icon, int guideLabel,
                 Layout layout, Audio audio, Look.Palette menu, boolean light) {
        this.key = key;
        this.title = title;
        this.description = description;
        this.style = style;
        this.icon = icon;
        this.guideLabel = guideLabel;
        this.layout = layout;
        this.audio = audio;
        this.menu = menu;
        this.light = light;
    }

    private static final StationTheme[] ENTRIES = values();

    static StationTheme of(String key) {
        if (key != null) for (StationTheme theme : ENTRIES) if (key.equals(theme.key)) return theme;
        return UPSTREAM;
    }

    int ground() { return light ? 0xffebebeb : 0xff2d2d2d; }
    int guideInk() { return light ? 0xff232627 : 0xffffffff; }
    int guideMuted() { return light ? 0xff505859 : 0xffcdd6dd; }
    int guideAccent() { return layout == Layout.STATION ? 0xffc7e9ff : light ? 0xff007f80 : 0xff40efcf; }
    int guidePaper() { return layout == Layout.STATION ? 0xff061224 : light ? 0xfff0f2f2 : 0xff292b2c; }
    int guideButtonInk() { return light ? 0xffffffff : 0xff10262b; }
    int guideCard() { return light ? 0xffffffff : 0x24ffffff; }

    static StationTheme current(Context context) { return of(Themes.current(context)); }

    static String[] guideKeys() {
        java.util.ArrayList<String> keys = new java.util.ArrayList<>();
        for (StationTheme theme : ENTRIES) if (theme != UPSTREAM) keys.add(theme.key);
        return keys.toArray(new String[0]);
    }

    static void addToPicker(List<String> keys) {
        keys.add(STATION.key);
        for (StationTheme theme : ENTRIES) if (theme != UPSTREAM && theme != STATION) keys.add(theme.key);
    }

    ConsolePages.Games home(Activity host, List<ConsoleHome.Game> games, int selected, ConsolePages.State state,
                            String detailId, Runnable settings, Runnable find, Runnable sort, Runnable views,
                            Runnable tasks, Runnable access, boolean searching) {
        if (layout == Layout.NS) return new NsHome(host, games, selected, state, settings, find, sort, views, tasks, access);
        return new ConsoleHome(host, games, selected, games.get(selected).id.equals(detailId),
                settings, find, sort, views, tasks, access, searching);
    }
}
