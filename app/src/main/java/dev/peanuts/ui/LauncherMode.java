package dev.peanuts.ui;

import dev.peanuts.app.R;

import android.app.Activity;
import android.app.role.RoleManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.widget.Toast;

/** HOME is a system role. Never persist or simulate its grant. */
public final class LauncherMode {
    public static final int REQUEST_HOME = 18511;
    private LauncherMode() {}

    public static boolean homeIntent(Intent i) {
        return i != null && Intent.ACTION_MAIN.equals(i.getAction()) && i.hasCategory(Intent.CATEGORY_HOME);
    }

    public static boolean active(Context c) {
        RoleManager roles = c.getSystemService(RoleManager.class);
        if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME))
            return roles.isRoleHeld(RoleManager.ROLE_HOME);
        android.content.pm.ResolveInfo info = c.getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        return info != null && info.activityInfo != null && c.getPackageName().equals(info.activityInfo.packageName);
    }

    public static boolean supportsPip(Context c) {
        return c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE);
    }

    public static boolean pipAllowed(Context c) {
        if (!supportsPip(c)) return false;
        android.app.AppOpsManager ops = c.getSystemService(android.app.AppOpsManager.class);
        try {
            return ops != null && ops.checkOpNoThrow(android.app.AppOpsManager.OPSTR_PICTURE_IN_PICTURE,
                    android.os.Process.myUid(), c.getPackageName()) == android.app.AppOpsManager.MODE_ALLOWED;
        } catch (SecurityException unavailable) { return false; }
    }

    static String pipStatus(Context c, boolean held) {
        if (!supportsPip(c)) return AppLanguage.get(c, R.string.home_pip_unavailable);
        String permission = AppLanguage.get(c, pipAllowed(c) ? R.string.home_pip_allowed : R.string.home_pip_denied);
        return held ? permission : AppLanguage.get(c, R.string.home_pip_requires_home, permission);
    }

    public static void pipSettings(Activity a) {
        android.net.Uri app = android.net.Uri.fromParts("package", a.getPackageName(), null);
        if (!open(a, new Intent("android.settings.PICTURE_IN_PICTURE_SETTINGS", app))
                && !open(a, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app))) unavailable(a);
    }

    public static void homeGranted(Activity a) {
        if (!active(a) || !supportsPip(a) || pipAllowed(a)) return;
        new Sheet(a).setTitle(AppLanguage.get(a, R.string.home_pip))
                .setMessage(AppLanguage.get(a, R.string.home_pip_message))
                .setPositiveButton(AppLanguage.get(a, R.string.home_pip_denied), (dialog, button) -> pipSettings(a))
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    public static void menu(Activity a) {
        boolean held = active(a);
        String role = held ? (AppLanguage.get(a, R.string.home_change_default_home))
                : (AppLanguage.get(a, R.string.home_set_as_default_home));
        Sheet.Body body = new Sheet.Body(a);
        android.app.AlertDialog dialog = new Sheet(a).setTitle(AppLanguage.get(a, R.string.ui_launcher_mode))
                .setView(body).setNegativeButton(android.R.string.cancel,null).create();
        String[] names = {role, AppLanguage.get(a, R.string.guide_replay), AppLanguage.get(a, R.string.wake_title), AppLanguage.get(a, R.string.home_all_apps),
                AppLanguage.get(a, R.string.home_manage_media_apps), AppLanguage.get(a, R.string.home_system_settings)};
        Runnable[] actions = {() -> change(a), () -> ConsoleGuide.preview(a), () -> ConsoleWake.settings(a), () -> AppPicker.open(a,false,null),
                () -> AppPicker.open(a,true,null), () -> settings(a)};
        String[] icons = {"contrast", "play", "display", "library", "add", "settings"};
        for (int i = 0; i < names.length; i++) {
            Runnable click = actions[i];
            PUi.Setting item = new PUi.Setting(a,"",names[i],v -> {
                dialog.dismiss();
                click.run();
            }).chevron(a);
            Icons.tile((android.widget.TextView)item.view.getChildAt(0), icons[i]);
            body.row(item.view);
            if (i == 0) {
                boolean supported = supportsPip(a);
                PUi.Setting pip = new PUi.Setting(a, "", AppLanguage.get(a, R.string.home_pip), v -> {
                    dialog.dismiss();
                    pipSettings(a);
                }).value(pipStatus(a, held));
                Icons.tile((android.widget.TextView) pip.view.getChildAt(0), "display");
                pip.view.setEnabled(supported);
                body.row(pip.view);
            }
        }
        dialog.show();
    }

    static boolean change(Activity a) {
        RoleManager roles = a.getSystemService(RoleManager.class);
        if (!active(a) && roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME)) {
            try {
                a.startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME), REQUEST_HOME);
                return true;
            } catch (android.content.ActivityNotFoundException | SecurityException unavailable) {
                // Some vendor builds only expose their Home settings.
            }
        }
        if (open(a,new Intent(Settings.ACTION_HOME_SETTINGS))
                || open(a,new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                || open(a,new Intent(Settings.ACTION_SETTINGS))) return true;
        unavailable(a);
        return false;
    }

    static void settings(Activity a) {
        if (!open(a, new Intent(Settings.ACTION_SETTINGS))) unavailable(a);
    }

    static boolean open(Activity a, Intent intent) {
        try { a.startActivity(intent); return true; }
        catch (android.content.ActivityNotFoundException | SecurityException denied) { return false; }
    }

    static void unavailable(Activity a) {
        Toasts.makeText(a, AppLanguage.get(a, R.string.home_app_unavailable), Toast.LENGTH_SHORT).show();
    }
}
