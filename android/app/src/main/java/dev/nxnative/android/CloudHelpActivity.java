package dev.nxnative.android;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import dev.peanuts.ui.AppLanguage;
import dev.peanuts.ui.PUi;

/** Nutstore account and app-password guide, reached from the Help button on the cloud saves page */
public final class CloudHelpActivity extends Activity {
    static void open(Activity a) { a.startActivity(new Intent(a, CloudHelpActivity.class)); }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(PUi.col(this, R.color.bn_bg));
        frame.addView(new BananaBackgroundView(this), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(frame);
        LinearLayout content = PUi.page(this, frame, 720);
        content.addView(PUi.header(this, PUi.back(this, v -> finish()), AppLanguage.get(this, R.string.cloud_help_title), null, null));
        PUi.add(content, PUi.body(this, AppLanguage.get(this, R.string.cloud_help_intro)), 16);

        section(content, R.string.cloud_help_step1, R.string.cloud_help_step1_body);
        section(content, R.string.cloud_help_step2, R.string.cloud_help_step2_body);
        section(content, R.string.cloud_help_step3, R.string.cloud_help_step3_body);
        section(content, R.string.cloud_help_limits, R.string.cloud_help_limits_body);
        section(content, R.string.cloud_help_path, R.string.cloud_help_path_body);

        PUi.add(content, PUi.button(this, AppLanguage.get(this, R.string.cloud_help_open_site), PUi.Kind.TONAL, v ->
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.jianguoyun.com/")))), 16);
    }

    private void section(LinearLayout content, int title, int body) {
        LinearLayout card = PUi.add(content, PUi.card(this), 12);
        card.addView(PUi.heading(this, AppLanguage.get(this, title)));
        PUi.add(card, PUi.body(this, AppLanguage.get(this, body)), 8);
    }

    @Override public boolean onKeyUp(int keyCode, android.view.KeyEvent e) {
        if (keyCode == android.view.KeyEvent.KEYCODE_BUTTON_B) { finish(); return true; }
        return super.onKeyUp(keyCode, e);
    }
}
