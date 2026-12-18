package dev.peanuts.ui;

import dev.nxnative.android.R;

import android.app.Activity;
import android.app.role.RoleManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.widget.Toast;

/** HOME is a system role. Never persist or simulate its grant. */
public final class LauncherMode {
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

    static String status(Context c) {
        return active(c) ? (AppLanguage.get(c, R.string.home_default_home_app))
                : (AppLanguage.get(c, R.string.home_regular_app));
    }

    public static void menu(Activity a) {
        boolean held = active(a);
        String role = held ? (AppLanguage.get(a, R.string.home_change_default_home))
                : (AppLanguage.get(a, R.string.home_set_as_default_home));
        Sheet.Body body = new Sheet.Body(a);
        android.app.AlertDialog dialog = new Sheet(a).setTitle(AppLanguage.get(a, R.string.ui_launcher_mode))
                .setView(body).setNegativeButton(android.R.string.cancel,null).create();
        String[] names = {role, AppLanguage.get(a, R.string.home_all_apps),
                AppLanguage.get(a, R.string.home_manage_media_apps), AppLanguage.get(a, R.string.home_system_settings)};
        Runnable[] actions = {() -> change(a), () -> AppPicker.open(a,false,null),
                () -> AppPicker.open(a,true,null), () -> settings(a)};
        String[] icons = {"contrast", "library", "add", "settings"};
        for (int i = 0; i < names.length; i++) {
            Runnable click = actions[i];
            PUi.Setting item = new PUi.Setting(a,"",names[i],v -> {
                dialog.dismiss();
                click.run();
            }).chevron(a);
            Icons.tile((android.widget.TextView)item.view.getChildAt(0), icons[i]);
            body.row(item.view);
        }
        dialog.show();
    }

    private static void change(Activity a) {
        RoleManager roles = a.getSystemService(RoleManager.class);
        if (!active(a) && roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME)) {
            try {
                a.startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME), 0x484f);
                return;
            } catch (android.content.ActivityNotFoundException | SecurityException unavailable) {
                // Some vendor builds only expose their Home settings.
            }
        }
        if (!open(a,new Intent(Settings.ACTION_HOME_SETTINGS))
                && !open(a,new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))) settings(a);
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
