package dev.peanuts.ui;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.os.Bundle;
import android.view.*;
import dev.peanuts.CompanionScreen;
import dev.peanuts.PeanutsPrefs;
import dev.peanuts.Screens;

/** The launcher's black window on display 0. Games have their own CompanionScreen. */
public final class ExternalHome extends Activity {
    private static Activity home;
    private static ExternalHome cover;
    private static int target = Display.INVALID_DISPLAY;
    private static boolean opening;

    private static boolean live(Display display) {
        return display != null && display.isValid() && display.getState() == Display.STATE_ON;
    }

    private static boolean ready() {
        return home != null && !home.isFinishing() && !home.isDestroyed() && PeanutsPrefs.tvBlackout(home)
                && live(home.getDisplay()) && home.getDisplay().getDisplayId() == target && Screens.onTv(home);
    }

    static void update(Activity a) {
        if (a == null || a.isFinishing() || a.isDestroyed()) return;
        if (!PeanutsPrefs.tvBlackout(a)) {
            if (home != null) restore(true);
            return;
        }
        Display out = Screens.tv(a, Display.DEFAULT_DISPLAY);
        if (!live(out)) { restore(false); return; }
        if (home != a || target != out.getDisplayId()) {
            restore(false);
            home = a;
            target = out.getDisplayId();
            if (!Screens.onTv(a)) {
                move(a,target);
                // A request to move can be ignored. Check the actual display before covering.
                a.getWindow().getDecorView().postDelayed(() -> {
                    if (home == a && a.getWindow().getDecorView().isShown()) showIfReady();
                },500);
                return;
            }
        }
        showIfReady();
    }

    private static void move(Activity a,int id) {
        Intent intent = new Intent(a,a.getClass()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        try {
            android.app.ActivityManager manager = a.getSystemService(android.app.ActivityManager.class);
            if (id != Display.DEFAULT_DISPLAY && (manager == null || !manager.isActivityStartAllowedOnDisplay(a,id,intent))) return;
            a.startActivity(intent,ActivityOptions.makeBasic().setLaunchDisplayId(id).toBundle());
        } catch (RuntimeException denied) {
            android.util.Log.w("ExternalHome","Display change declined",denied);
        }
    }

    private static void showIfReady() {
        if (!ready() || opening || cover != null) return;
        Display builtIn = home.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
        if (!live(builtIn)) return;
        opening = true;
        try {
            Intent intent = new Intent(home,ExternalHome.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            home.startActivity(intent,ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle());
        } catch (RuntimeException denied) {
            opening = false;
            android.util.Log.w("ExternalHome","Built-in display unavailable",denied);
        }
    }

    static void changed(Activity a,int id,boolean resumed) {
        if (a == null || !PeanutsPrefs.tvBlackout(a)) return;
        if (id == target && !live(a.getSystemService(DisplayManager.class).getDisplay(id))) {
            restore(true);
        } else if (resumed) update(a);
    }

    static void removed(int id) {
        if (id == target) restore(cover != null && cover.hasWindowFocus());
    }

    static void stopped(Activity a) {
        if (a == home) restore(false);
    }

    private static void restore(boolean returnHome) {
        Activity previous = home;
        home = null;
        target = Display.INVALID_DISPLAY;
        opening = false;
        if (cover != null) {
            CompanionScreen.dim(cover.getWindow(),false);
            cover.finish();
            cover = null;
        }
        if (returnHome && previous != null && !previous.isFinishing() && !previous.isDestroyed())
            move(previous,Display.DEFAULT_DISPLAY);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        opening = false;
        if (!ready() || getDisplay().getDisplayId() != Display.DEFAULT_DISPLAY) { finish(); return; }
        cover = this;
        Window w = getWindow();
        w.setDecorFitsSystemWindows(false);
        View black = new View(this);
        black.setBackgroundColor(android.graphics.Color.BLACK);
        black.setOnLongClickListener(v -> {
            PeanutsPrefs.tvBlackout(this,false);
            restore(true);
            return true;
        });
        setContentView(black);
        w.getInsetsController().hide(WindowInsets.Type.systemBars());
        CompanionScreen.dim(w,true);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (ready()) return home.dispatchKeyEvent(event);
        return super.dispatchKeyEvent(event);
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
        if (ready()) return home.dispatchGenericMotionEvent(event);
        return super.dispatchGenericMotionEvent(event);
    }

    @Override protected void onDestroy() {
        if (cover == this) cover = null;
        super.onDestroy();
    }
}
