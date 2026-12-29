package dev.peanuts.ui;

import dev.peanuts.app.R;

final class SettingsText {
    private SettingsText() {}

    static String screenDescription(UiWords words, boolean local, DeviceScreens.Box box) {
        String label = box.says;
        if (local) {
            int screen = box.says.startsWith("Top screen") ? R.string.screen_upper
                    : box.says.startsWith("Bottom screen") ? R.string.screen_lower
                    : box.says.startsWith("TV:") ? R.string.screen_television : R.string.screen_device;
            label = box.look == DeviceScreens.Look.NO_TV ? words.translate(box.says)
                    : words.get(true, R.string.screen_label, words.get(true, screen), words.translate(box.word));
        }
        return words.get(local, R.string.screen_open, label, local ? words.translate(box.group) : box.group);
    }

    static String screenLine(UiWords words, boolean local, DeviceScreens.Kind kind, DeviceScreens.State s) {
        if (kind == DeviceScreens.Kind.TWO_SCREENS) {
            String main = words.get(local, s.clipOn ? R.string.screen_lower : R.string.screen_upper);
            String second = words.get(local, s.clipOn ? R.string.screen_upper : R.string.screen_lower);
            if (s.tv && s.tvPlay) return words.get(local, R.string.screen_tv_route, second, main);
            String game = s.swap ? second : main;
            if (s.tv && s.tvCompanion) return words.get(local, R.string.screen_tv_companion, game);
            return words.get(local, R.string.screen_route, game, s.swap ? main : second);
        }
        if (s.tv && s.tvPlay) return words.get(local, R.string.screen_tv_game, local ? words.get(true, R.string.screen_device) : kind.noun);
        if (s.tv && s.tvCompanion) return words.get(local, R.string.screen_tv_other, local ? words.get(true, R.string.screen_device) : kind.noun);
        return words.get(local, s.beside ? R.string.ui_with_a_controller_connected_the_game_shares_the_screen
                : R.string.ui_the_game_has_the_whole_screen_companion_in_the);
    }
}
