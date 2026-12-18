package dev.peanuts.ui;

import android.app.Activity;
import android.view.View;
import dev.nxnative.android.R;
import android.widget.*;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

final class TitleDetail {
    static String duration(Activity a, long ms) {
        long mins = ms / 60000;
        if (ms <= 0) return "—";
        if (mins == 0) return AppLanguage.get(a, R.string.home_1_min);
        return (mins >= 60 ? mins/60 + (AppLanguage.get(a, R.string.home_h)) : "") + mins%60 + (AppLanguage.get(a, R.string.home_min));
    }

    static void show(Activity a, String id, long time) {
        JSONObject o = TitleMetadata.get(id);
        if (o == null) return;
        boolean zh = AppLanguage.chinese(a);
        LinearLayout column = new LinearLayout(a);
        column.setOrientation(LinearLayout.VERTICAL);
        boolean ns = Themes.ns(a);
        Sheet.Body panel = ns ? new Sheet.Body(a) : null;
        String name = o.optString("name",id);
        String description = o.optString("description");
        if (description.isEmpty()) description = o.optString("intro");
        if (ns) {
            ImageView banner = new ImageView(a);
            banner.setAdjustViewBounds(true);
            banner.setScaleType(ImageView.ScaleType.FIT_CENTER);
            banner.setVisibility(View.GONE);
            panel.addView(banner,new LinearLayout.LayoutParams(-1,-2));
            int side = PUi.dp(a,Sheet.SIDE);
            column.setPadding(side,PUi.dp(a,12),side,0);
            panel.addView(column,new LinearLayout.LayoutParams(-1,-2));
            TitleArtwork.banner(a,id,b -> {
                if (b == null || a.isDestroyed()) return;
                banner.setImageBitmap(b);
                banner.setVisibility(View.VISIBLE);
            });
            PUi.add(column,PUi.text(a,name,23,R.color.bn_text,700),0);
            String publisher = o.optString("publisher");
            String played = time>0 ? duration(a,time) : (AppLanguage.get(a, R.string.home_not_played_yet));
            String info = (publisher.isEmpty() ? "" : publisher+"    ·    ")+(AppLanguage.get(a, R.string.home_play_time_2))+played;
            PUi.add(column,PUi.text(a,info,15,R.color.bn_text_2,500),5);
            String intro = o.optString("intro");
            if (!intro.isEmpty() && !intro.equals(description)) PUi.add(column,PUi.body(a,intro),14);
        }
        JSONArray shots = o.optJSONArray("screenshots");
        if (shots != null && shots.length()>0) {
            HorizontalScrollView gallery = new HorizontalScrollView(a);
            LinearLayout strip = PUi.row(a);
            gallery.addView(strip);
            PUi.add(column,gallery,ns ? 16 : 0);
            for (int i=0;i<Math.min(8,shots.length());i++) {
                ImageView photo = new ImageView(a);
                photo.setContentDescription((AppLanguage.get(a, R.string.home_screenshot))+(i+1));
                photo.setBackgroundColor(0x17000000);
                photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
                photo.setFocusable(true);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(PUi.dp(a,272),PUi.dp(a,153));
                lp.rightMargin = PUi.dp(a,10);
                strip.addView(photo,lp);
                TitleArtwork.load(a,shots.optString(i),1024,b -> {
                    if (b != null) photo.setImageBitmap(b);
                    else photo.setVisibility(android.view.View.GONE);
                });
            }
        }
        if (ns && !description.isEmpty()) PUi.add(column,PUi.body(a,description),16);
        String[] keys = {"category","publisher","developer","releaseDate","numberOfPlayers","languages"};
        String[] labels = {AppLanguage.get(a, R.string.home_genre),
                AppLanguage.get(a, R.string.home_publisher),
                AppLanguage.get(a, R.string.home_developer),
                AppLanguage.get(a, R.string.home_released),
                AppLanguage.get(a, R.string.home_players),
                AppLanguage.get(a, R.string.home_languages)};
        for (int i=0;i<keys.length;i++) {
            if (ns && keys[i].equals("publisher")) continue;
            String text = o.optString(keys[i]);
            if (text.isEmpty()) continue;
            if (keys[i].equals("releaseDate") && text.matches("[0-9]{8}"))
                text = text.substring(0,4)+"-"+text.substring(4,6)+"-"+text.substring(6);
            if (keys[i].equals("languages")) {
                StringBuilder words = new StringBuilder();
                for (String code : text.split(" · ")) {
                    String word = Locale.forLanguageTag(code).getDisplayLanguage(zh ? Locale.SIMPLIFIED_CHINESE : Locale.ENGLISH);
                    if (words.length()>0) words.append(" · ");
                    words.append(word.isEmpty() ? code : word);
                }
                text = words.toString();
            }
            PUi.add(column,PUi.body(a,labels[i]+"    "+text),10);
        }
        if (!ns && !description.isEmpty()) PUi.add(column,PUi.body(a,description),18);
        android.app.AlertDialog dialog = PUi.sheet(a,ns ? "" : name,ns ? panel : column)
                .setNegativeButton(AppLanguage.get(a, R.string.ui_close),null).show();
        if (ns && dialog.getWindow()!=null) {
            Button close = dialog.getButton(android.app.AlertDialog.BUTTON_NEGATIVE);
            close.setCompoundDrawablesRelativeWithIntrinsicBounds(BottomScreen.keyGlyph(a,"B",22),null,null,null);
            close.setCompoundDrawablePadding(PUi.dp(a,6));
            close.setContentDescription("B " + close.getText());
            // Sheet applies its insets on creation. Only the text and gallery need side padding.
            panel.setPadding(0,0,0,panel.getPaddingBottom());
            dialog.getWindow().getDecorView().setClipToOutline(true);
            int width = a.getResources().getConfiguration().screenWidthDp;
            dialog.getWindow().setLayout(PUi.dp(a,Math.min(800,width*.94f)),-2);
        }
    }
}
