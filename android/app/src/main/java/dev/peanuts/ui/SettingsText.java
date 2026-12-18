package dev.peanuts.ui;

import dev.nxnative.android.R;

final class SettingsText {
    private SettingsText() {}

    static String screenDescription(UiWords words, boolean zh, DeviceScreens.Box box) {
        String label = box.says;
        if (zh) {
            int screen = box.says.startsWith("Top screen") ? R.string.screen_upper
                    : box.says.startsWith("Bottom screen") ? R.string.screen_lower
                    : box.says.startsWith("TV:") ? R.string.screen_television : R.string.screen_device;
            label = box.look == DeviceScreens.Look.NO_TV ? words.zh(box.says)
                    : words.get(true, R.string.screen_label, words.get(true, screen), words.zh(box.word));
        }
        return words.get(zh, R.string.screen_open, label, zh ? words.zh(box.group) : box.group);
    }

    static String screenLine(UiWords words, boolean zh, DeviceScreens.Kind kind, DeviceScreens.State s) {
        if (kind == DeviceScreens.Kind.TWO_SCREENS) {
            String main = words.get(zh, s.clipOn ? R.string.screen_lower : R.string.screen_upper);
            String second = words.get(zh, s.clipOn ? R.string.screen_upper : R.string.screen_lower);
            if (s.tv && s.tvPlay) return words.get(zh, R.string.screen_tv_route, second, main);
            String game = s.swap ? second : main;
            if (s.tv && s.tvCompanion) return words.get(zh, R.string.screen_tv_companion, game);
            return words.get(zh, R.string.screen_route, game, s.swap ? main : second);
        }
        if (s.tv && s.tvPlay) return words.get(zh, R.string.screen_tv_game, zh ? words.get(true, R.string.screen_device) : kind.noun);
        if (s.tv && s.tvCompanion) return words.get(zh, R.string.screen_tv_other, zh ? words.get(true, R.string.screen_device) : kind.noun);
        return words.get(zh, s.beside ? R.string.ui_with_a_controller_connected_the_game_shares_the_screen
                : R.string.ui_the_game_has_the_whole_screen_companion_in_the);
    }
}
