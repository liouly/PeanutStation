package dev.peanuts.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;

import dev.peanuts.ui.AppLanguage;
import dev.peanuts.ui.PUi;

/** Nutstore sign-in (Settings › Cloud saves, before CloudSavesActivity): email and Nutstore's app password */
public final class CloudLoginActivity extends Activity {
    private EditText email, password;
    private Button signIn;
    private ProgressBar progress;
    private boolean working;

    static void open(Activity a) {
        Intent login = new Intent(a, CloudLoginActivity.class);
        if (a instanceof CloudSavesActivity) CloudSavesActivity.copyGame(a.getIntent(), login);
        a.startActivity(login);
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (CloudConfig.signedIn(this)) {
            CloudSavesActivity.open(this);
            finish();
            return;
        }
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(PUi.col(this, R.color.pn_bg));
        frame.addView(new PeanutBackgroundView(this), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(frame);
        LinearLayout content = PUi.page(this, frame, 620);
        content.addView(PUi.header(this, PUi.back(this, v -> finish()), AppLanguage.get(this, R.string.cloud_title),
                AppLanguage.get(this, R.string.cloud_nutstore), null));
        PUi.add(content, PUi.body(this, AppLanguage.get(this, R.string.cloud_login_intro)), 16);

        LinearLayout card = PUi.add(content, PUi.listCard(this), 16);
        email = field(this, AppLanguage.get(this, R.string.cloud_email), false);
        password = field(this, AppLanguage.get(this, R.string.cloud_app_password), true);
        card.addView(email);
        card.addView(PUi.divider(this));
        card.addView(password);

        PUi.add(content, PUi.small(this, AppLanguage.get(this, R.string.cloud_login_hint)), 12);
        signIn = PUi.button(this, AppLanguage.get(this, R.string.cloud_sign_in), PUi.Kind.PRIMARY, v -> signIn());
        PUi.add(content, signIn, 16);
        PUi.add(content, PUi.button(this, AppLanguage.get(this, R.string.cloud_help), PUi.Kind.SOFT,
                v -> CloudHelpActivity.open(this)), 8);
        progress = PUi.add(content, PUi.progress(this), 12);
        progress.setIndeterminate(true);
        progress.setVisibility(android.view.View.GONE);
        working = false;
    }

    private static EditText field(Activity a, String hint, boolean secret) {
        EditText e = new EditText(a);
        e.setHint(hint);
        e.setTextSize(15);
        e.setSingleLine(true);
        e.setPadding(PUi.dp(a, 16), PUi.dp(a, 14), PUi.dp(a, 16), PUi.dp(a, 14));
        e.setInputType(secret ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        e.setTextColor(PUi.col(a, R.color.pn_text));
        e.setHintTextColor(PUi.col(a, R.color.pn_text_2));
        e.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        e.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        return e;
    }

    private void signIn() {
        if (working) return;
        String user = email.getText().toString().trim(), pass = password.getText().toString();
        if (user.isEmpty() || pass.isEmpty()) {
            new dev.peanuts.ui.Sheet(this).setTitle(AppLanguage.get(this, R.string.cloud_login_failed))
                    .setMessage(AppLanguage.get(this, R.string.cloud_login_need))
                    .setPositiveButton(AppLanguage.get(this, R.string.cloud_ok), null).show();
            return;
        }
        working = true;
        signIn.setEnabled(false);
        signIn.setText(AppLanguage.get(this, R.string.cloud_signing_in));
        email.setEnabled(false);
        password.setEnabled(false);
        progress.setVisibility(android.view.View.VISIBLE);
        new Thread(() -> {
            String err = null;
            try { CloudConfig.signIn(this, user, pass); }
            catch (Exception e) {
                err = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                android.util.Log.w("peanuts-cloud", "sign-in failed: " + err);
            }
            final String fe = err;
            runOnUiThread(() -> {
                working = false;
                signIn.setEnabled(true);
                signIn.setText(AppLanguage.get(this, R.string.cloud_sign_in));
                email.setEnabled(true);
                password.setEnabled(true);
                progress.setVisibility(android.view.View.GONE);
                if (fe != null) new dev.peanuts.ui.Sheet(this).setTitle(AppLanguage.get(this, R.string.cloud_login_failed))
                        .setMessage(fe).setPositiveButton(AppLanguage.get(this, R.string.cloud_ok), null).show();
                else {
                    android.util.Log.i("peanuts-cloud", "sign-in succeeded, credential stored");
                    CloudSavesActivity.open(this);
                    finish();
                }
            });
        }, "nx-cloud-login").start();
    }

    @Override public boolean onKeyUp(int keyCode, android.view.KeyEvent e) {
        if (keyCode == android.view.KeyEvent.KEYCODE_BUTTON_B) { finish(); return true; }
        return super.onKeyUp(keyCode, e);
    }
}
