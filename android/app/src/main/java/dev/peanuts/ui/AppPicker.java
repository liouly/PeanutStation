package dev.peanuts.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.drawable.Drawable;
import android.text.*;
import android.view.*;
import android.widget.*;
import dev.nxnative.android.R;
import java.util.*;

final class AppPicker {
    static void open(Activity a, boolean edit, Runnable changed) {
        Set<String> selected = MediaApps.pins(a);
        List<MediaApps.Entry> all = new ArrayList<>(), visible = new ArrayList<>();
        LinearLayout content = new LinearLayout(a);
        content.setOrientation(LinearLayout.VERTICAL);
        EditText search = new EditText(a);
        search.setSingleLine();
        search.setHint(AppLanguage.get(a, R.string.home_search_apps));
        search.setTextColor(PUi.col(a, R.color.bn_text));
        search.setHintTextColor(PUi.col(a, R.color.bn_text_2));
        content.addView(search, new LinearLayout.LayoutParams(-1, PUi.dp(a,48)));
        ListView list = new ListView(a);
        list.setDivider(null);
        int h = a.getResources().getConfiguration().screenHeightDp;
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-1, PUi.dp(a,Math.min(435, Math.max(90,h-232))));
        content.addView(list, size);
        TextView empty = PUi.body(a,AppLanguage.get(a, R.string.home_loading_apps));
        empty.setGravity(Gravity.CENTER);
        content.addView(empty, new LinearLayout.LayoutParams(size));
        list.setEmptyView(empty);
        BaseAdapter rows = new BaseAdapter() {
            public int getCount() { return visible.size(); }
            public Object getItem(int i) { return visible.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View recycled, ViewGroup parent) {
                CheckedTextView row = recycled == null ? new CheckedTextView(a) : (CheckedTextView) recycled;
                MediaApps.Entry app = visible.get(i);
                row.setSingleLine();
                row.setEllipsize(TextUtils.TruncateAt.END);
                row.setTextColor(PUi.col(a,R.color.bn_text));
                row.setTextSize(16);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(PUi.dp(a,6),PUi.dp(a,7),PUi.dp(a,6),PUi.dp(a,7));
                row.setText(app.label);
                row.setContentDescription(app.label + " · " + app.component.getPackageName());
                Drawable icon = app.icon;
                if (icon != null) icon.setBounds(0,0,PUi.dp(a,36),PUi.dp(a,36));
                row.setCompoundDrawablesRelative(icon,null,null,null);
                row.setCompoundDrawablePadding(PUi.dp(a,14));
                if (edit) {
                    row.setChecked(selected.contains(app.key));
                    row.setCheckMarkDrawable(row.isChecked() ? android.R.drawable.checkbox_on_background
                            : android.R.drawable.checkbox_off_background);
                }
                return row;
            }
        };
        list.setAdapter(rows);
        Runnable filter = () -> {
            String find = search.getText().toString().trim().toLowerCase(Locale.ROOT);
            visible.clear();
            for (MediaApps.Entry app : all)
                if (app.label.toLowerCase(Locale.ROOT).contains(find) || app.component.getPackageName().contains(find)) visible.add(app);
            rows.notifyDataSetChanged();
        };
        search.addTextChangedListener(new TextWatcher() {
            public void onTextChanged(CharSequence s,int start,int before,int count) { filter.run(); }
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void afterTextChanged(Editable s) {}
        });
        Sheet sheet = new Sheet(a).setTitle(edit ? (AppLanguage.get(a, R.string.home_manage_media_apps_2)) : (AppLanguage.get(a, R.string.home_all_apps)))
                .setView(content).setNegativeButton(android.R.string.cancel,null);
        if (edit) sheet.setPositiveButton(AppLanguage.get(a, R.string.ui_done), (d,i) -> {
            MediaApps.save(a,selected);
            if (changed != null) changed.run();
        });
        AlertDialog dialog = sheet.create();
        list.setOnItemClickListener((p,v,i,id) -> {
            MediaApps.Entry app = visible.get(i);
            if (!edit) { dialog.dismiss(); app.launch(a); return; }
            if (!selected.remove(app.key)) selected.add(app.key);
            rows.notifyDataSetChanged();
        });
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.show();
        MediaApps.load(a, false, apps -> {
            if (!dialog.isShowing() || a.isDestroyed()) return;
            all.addAll(apps);
            empty.setText(AppLanguage.get(a, R.string.home_no_apps_found));
            filter.run();
            if (!list.isInTouchMode() && search.length()==0) list.requestFocus();
        });
    }
}
