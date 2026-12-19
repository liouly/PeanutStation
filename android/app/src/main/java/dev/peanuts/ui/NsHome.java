package dev.peanuts.ui;

import dev.nxnative.android.R;

import android.app.Activity;
import android.graphics.*;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import dev.peanuts.users.*;
import java.util.List;
import java.util.Collections;

/** HOME has three focus rows. The game and media shelves share the same selection and navigation rules. */
final class NsHome extends ConsolePages.Games {
    private final Activity a;
    private final boolean dark;
    private final int ink, accent, paper, side, gap, width, height, inset;
    private final List<ConsoleHome.Game> games;
    private final ConsolePages.State state;
    private final Runnable settings, search, sort, views, tasks, access;
    private final LinearLayout profiles, dock, shelf, footer;
    private final TextView title, hint, action, extra;
    private final HorizontalScrollView scroll;
    private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final NsSound sound;
    private List<MediaApps.Entry> apps = Collections.emptyList();
    private int row=1, profile, game, app, tool, revision;
    private boolean media;
    private long lastPress;
    private final Runnable showCard = () -> { if (!media) current().card.run(); };
    private final Runnable cacheBanner = () -> {
        if (!media && isShown()) TitleArtwork.banner(getContext(),current().id,ignored -> {});
    };

    private int dp(float n) { return PUi.dp(a,n); }
    private ConsoleHome.Game current() { return games.get(game); }
    private int index() { return media ? app : game; }
    private int count() { return media ? apps.size()+1 : games.size(); }
    @Override String tab() { return AppLanguage.get(a, R.string.ui_games); }
    @Override void enterHome() {
        if (!media) entrance.play(scroll,shelf,game,null,title,null,dock);
    }

    NsHome(Activity host,List<ConsoleHome.Game> games,int at,ConsolePages.State saved,
            Runnable settings,Runnable search,Runnable sort,Runnable views,Runnable tasks,Runnable access) {
        super(host);
        this.a=host;
        this.games=games;
        this.state=saved;
        this.settings=settings;
        this.search=search;
        this.sort=sort;
        this.views=views;
        this.tasks=tasks;
        this.access=access;
        game=at;
        dark=Themes.NS_DARK.equals(Themes.current(a));
        ink=dark ? 0xfffafafa : 0xff292929;
        paper=dark ? 0xff2d2d2d : 0xffebebeb;
        accent=dark ? 0xff40efcf : 0xff008c98;
        sound=new NsSound(a);
        width=dp(getResources().getConfiguration().screenWidthDp);
        height=dp(getResources().getConfiguration().screenHeightDp);
        boolean tall=height>width;
        int unit=Math.min(height,Math.round(width*(tall ? 1.46f : .64f)));
        side=Math.round(unit*.356f);
        inset=Math.min(width/10,Math.round(unit*.147f));
        gap=Math.max(dp(7),unit/51);
        int railTop=(height-unit)/2+Math.round(unit*.269f);
        int top=Math.max(dp(38),unit/12);
        int gutter=Math.min(width/18,unit/12);
        int bar=Math.max(dp(46),unit/10);
        setFocusable(true);
        setFocusableInTouchMode(true);
        setDefaultFocusHighlightEnabled(false);
        setClickable(true);
        setBackgroundColor(paper);
        setClipChildren(false);
        profiles=PUi.row(a);
        profiles.setClipChildren(false);
        List<UsersPort.User> users=UsersPort.list(a);
        String uid=UsersPort.defaultUid(a);
        for (int i=0;i<users.size() && i < Math.max(1,(width/2-gutter)/(top+gap));i++) {
            UsersPort.User user=users.get(i);
            if (user.uid.equals(uid)) profile=i;
            int size=Math.max(24,Math.round((top-dp(5))/getResources().getDisplayMetrics().density));
            View face=UserFace.box(a,user.name,UserPictures.of(a.getFilesDir(),user.uid,i),size,size/2,false);
            FrameLayout circle=new FrameLayout(a);
            circle.setBackground(PUi.round(dark ? 0xff444444 : Color.WHITE,top,0,0));
            circle.setElevation(dp(2));
            circle.addView(face,new LayoutParams(top-dp(5),top-dp(5),Gravity.CENTER));
            int pos=i;
            circle.setContentDescription(user.name);
            circle.setTooltipText(user.name);
            circle.setSoundEffectsEnabled(false);
            circle.setOnClickListener(v -> {
                profile=pos;
                sound.play(NsSound.OK);
                settings.run();
                a.getWindow().getDecorView().post(() -> SettingsPage.go(a,"Users"));
            });
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(top,top);
            if (i>0) lp.leftMargin=gap;
            profiles.addView(circle,lp);
        }
        int statusTop=Math.max(dp(10),Math.round(unit*.09f)-top/2);
        place(profiles,gutter,statusTop,-2,top);
        LinearLayout status=PUi.row(a);
        status.setGravity(Gravity.CENTER_VERTICAL);
        TextClock clock=new TextClock(a);
        clock.setTextColor(ink);
        clock.setTextSize(TypedValue.COMPLEX_UNIT_PX,Math.max(dp(15),unit*.037f));
        clock.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        clock.setFormat24Hour("HH:mm");
        clock.setFormat12Hour("h:mm a");
        status.addView(clock);
        status.addView(new Status(a,ink),new LinearLayout.LayoutParams(Math.round(top*1.94f),top));
        LayoutParams right=new LayoutParams(-2,top,Gravity.RIGHT);
        right.rightMargin=gutter;
        right.topMargin=statusTop;
        addView(status,right);

        title=text(Math.max(dp(16),unit*.041f),accent);
        title.setGravity(Gravity.CENTER);
        title.setEllipsize(TextUtils.TruncateAt.MARQUEE);
        title.setMarqueeRepeatLimit(-1);
        title.setSelected(true);
        int th=Math.max(dp(28),Math.round(unit*.075f));
        place(title,0,railTop-th-gap/2,width,th);
        scroll=new HorizontalScrollView(a);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setOverScrollMode(OVER_SCROLL_NEVER);
        scroll.setFocusable(false);
        scroll.setClipToPadding(false);
        shelf=new LinearLayout(a);
        shelf.setGravity(Gravity.CENTER_VERTICAL);
        shelf.setClipChildren(false);
        shelf.setClipToPadding(false);
        shelf.setPadding(inset,0,inset,0);
        scroll.addView(shelf,new LayoutParams(-2,-1));
        scroll.setOnScrollChangeListener((v,x,y,oldX,oldY) -> {
            if (shelf.getChildCount()==0 || LaunchLift.active(a)) return;
            int start=inset+index()*(side+gap)-x;
            if (start+side/2<0 || start+side/2>width) {
                int edge=start<0 ? 0 : width-side-2*inset;
                int nearest=Math.max(0,Math.min(count()-1,Math.round((x+edge)/(float)(side+gap))));
                choose(nearest,false);
            }
            positionTitle();
            invalidate();
        });
        place(scroll,0,railTop-gap,-1,side+2*gap);
        dock=PUi.row(a);
        dock.setGravity(Gravity.CENTER);
        dock.setClipChildren(false);
        int button=Math.min(Math.round(unit*.12f),width/9);
        int spacing=Math.min(button/4,(width-button*7)/8);
        int y=tall ? Math.min(height-bar-button-dp(40),railTop+side+unit/6) : (height-unit)/2+Math.round(unit*.76f)-button/2;
        for (int i=0;i<7;i++) {
            int icon=i;
            int color=i==0 ? Color.WHITE : i==1 ? 0xffff4655 : i==2 ? 0xffff9c00 : i==3 ? 0xff2875ff : dark ? 0xffe3e3e3 : 0xff6d797a;
            FrameLayout circle=new FrameLayout(a);
            circle.setBackground(PUi.round(i==0 ? 0xffe60012 : dark ? 0xff464646 : Color.WHITE,button,0,0));
            circle.setElevation(dp(1.5f));
            int sym=button*54/100;
            circle.addView(new NsArt(a,i,color),new LayoutParams(sym,sym,Gravity.CENTER));
            circle.setSoundEffectsEnabled(false);
            circle.setOnClickListener(v -> { row=2; tool=icon; update(); invokeDock(); });
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(button,button);
            if (i>0) lp.leftMargin=spacing;
            dock.addView(circle,lp);
        }
        int dockWidth=button*7+spacing*6;
        place(dock,(width-dockWidth)/2,y,dockWidth,button);
        hint=text(Math.max(dp(12),unit*.028f),accent);
        hint.setGravity(Gravity.CENTER);
        place(hint,0,y+button+gap/2,width,Math.max(dp(22),unit/20));
        View rule=new View(a);
        rule.setBackgroundColor(ink);
        place(rule,width/42,height-bar,width-2*(width/42),Math.max(1,dp(.7f)));
        footer=PUi.row(a);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        NsArt device=new NsArt(a,NsArt.SYSTEM,ink);
        device.setSoundEffectsEnabled(false);
        device.setOnClickListener(v -> switchShelf());
        device.setContentDescription(AppLanguage.get(a, R.string.home_switch_games_and_apps));
        footer.addView(device,new LinearLayout.LayoutParams(bar,bar));
        footer.addView(new Space(a),new LinearLayout.LayoutParams(0,1,1));
        extra=command("+",this::options,bar);
        action=command("A",this::activate,bar);
        place(footer,gutter,height-bar,width-2*gutter,bar);
        outline.setStyle(Paint.Style.STROKE);
        outline.setStrokeWidth(Math.max(dp(2),unit*.006f));
        media=saved.page==1;
        populate();
        if (media) loadApps();
        post(this::focusContent);
    }

    private void place(View v,int x,int y,int w,int h) {
        LayoutParams lp=new LayoutParams(w,h);
        lp.leftMargin=x;
        lp.topMargin=y;
        addView(v,lp);
    }

    private TextView text(float size,int color) {
        TextView v=new TextView(a);
        v.setTextColor(color);
        v.setSingleLine();
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX,size);
        return v;
    }

    private TextView command(String glyph,Runnable click,int h) {
        LinearLayout hit=PUi.row(a);
        hit.setGravity(Gravity.CENTER_VERTICAL);
        hit.setPadding(h/4,0,0,0);
        int d=Math.max(dp(18),h/3);
        TextView cap=text(d*.73f,paper);
        cap.setGravity(Gravity.CENTER);
        cap.setTypeface(Typeface.DEFAULT_BOLD);
        cap.setBackground(PUi.round(ink,d,0,0));
        hit.addView(cap,new LinearLayout.LayoutParams(d,d));
        cap.setText(glyph);
        TextView label=text(d*.98f,ink);
        label.setPadding(d/3,0,0,0);
        hit.addView(label);
        hit.setSoundEffectsEnabled(false);
        hit.setOnClickListener(v -> click.run());
        footer.addView(hit,new LinearLayout.LayoutParams(-2,-1));
        return label;
    }

    private void populate() {
        shelf.removeAllViews();
        int total=Math.max(count(),(width-inset)/(side+gap)+1);
        for (int i=0;i<total;i++) {
            View tile;
            if (i>=count()) {
                tile=new View(a);
                tile.setBackground(PUi.round(dark ? 0xff313131 : 0xffeeeeee,0,dark ? 0xff393939 : 0xfffafafa,dp(1)));
            } else {
                if (!media) {
                    tile=games.get(i).cover;
                    tile.setContentDescription(games.get(i).name);
                } else {
                    ImageView image=new ImageView(a);
                    boolean add=i==apps.size();
                    image.setImageDrawable(add ? Icons.get(a,"add",Icons.Ink.NORMAL) : apps.get(i).icon);
                    image.setBackgroundColor(dark ? 0xff444444 : Color.WHITE);
                    int pad=add ? side/3 : side/6;
                    image.setPadding(pad,pad,pad,pad);
                    image.setContentDescription(add ? AppLanguage.get(a, R.string.home_add_apps) : apps.get(i).label);
                    tile=image;
                }
                int pos=i;
                tile.setFocusable(false);
                tile.setSoundEffectsEnabled(false);
                tile.setOnClickListener(v -> {
                    boolean again=row==1 && index()==pos;
                    choose(pos,true);
                    if (again || media && pos==apps.size()) activate();
                });
                tile.setOnLongClickListener(v -> { choose(pos,true); options(); return true; });
            }
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(side,side);
            if (i>0) lp.leftMargin=gap;
            shelf.addView(tile,lp);
        }
        choose(index(),false);
        scroll.post(() -> reveal(false));
    }

    private void loadApps() {
        int id=++revision;
        MediaApps.load(a,true,list -> {
            if (!media || id!=revision || !isAttachedToWindow()) return;
            apps=list;
            app=0;
            for (int i=0;i<list.size();i++) if (list.get(i).key.equals(state.app)) app=i;
            populate();
        });
    }

    private void switchShelf() {
        media=!media;
        state.page=media ? 1 : 0;
        revision++;
        row=1;
        sound.play(media ? NsSound.OK : NsSound.BACK);
        populate();
        if (media) loadApps();
        if (Motion.on()) {
            scroll.setTranslationY(side*.06f);
            scroll.setAlpha(.4f);
            scroll.animate().alpha(1).translationY(0).setDuration(165).start();
        }
    }

    private void choose(int pos,boolean reveal) {
        if (pos<0 || pos>=count()) return;
        if (reveal && (pos!=index() || row!=1)) sound.play(NsSound.MOVE);
        row=1;
        removeCallbacks(showCard);
        removeCallbacks(cacheBanner);
        if (media) {
            app=pos;
            if (app<apps.size()) state.app=apps.get(app).key;
        } else {
            game=pos;
            current().select.run();
            postDelayed(showCard,85);
            postDelayed(cacheBanner,320);
        }
        update();
        if (reveal) reveal(true);
    }

    private void reveal(boolean smooth) {
        int x=index()*(side+gap);
        int target=Math.max(0,Math.min(x,Math.max(scroll.getScrollX(),x+side+2*inset-width)));
        if (smooth && Motion.on()) scroll.smoothScrollTo(target,0);
        else scroll.scrollTo(target,0);
        positionTitle();
    }

    private void positionTitle() {
        float center=inset+index()*(side+gap)+side/2f-scroll.getScrollX();
        float half=Math.min(width/2f, title.getPaint().measureText(title.getText().toString())/2f+gap);
        title.setTranslationX(Math.max(half,Math.min(width-half,center))-width/2f);
    }

    private String dockLabel(int i) {
        switch (i) {
            case 0: return AppLanguage.get(a, R.string.home_game_library);
            case 1: return AppLanguage.get(a, R.string.ui_search);
            case 2: return media ? AppLanguage.get(a, R.string.home_all_apps) : AppLanguage.get(a, R.string.ui_apps);
            case 3: return media ? AppLanguage.get(a, R.string.home_app_info) : AppLanguage.get(a, R.string.home_game_information);
            case 4: return AppLanguage.get(a, R.string.ui_controllers);
            case 5: return AppLanguage.get(a, R.string.ui_settings);
            default:return AppLanguage.get(a, R.string.home_power_options);
        }
    }

    private void update() {
        String name=media ? app==apps.size() ? AppLanguage.get(a, R.string.home_add_apps) : apps.get(app).label : current().name;
        if (!media && !current().ready) name+="   ·   "+current().state;
        title.setText(name);
        title.setVisibility(row==1 ? VISIBLE : INVISIBLE);
        hint.setText(row==2 ? dockLabel(tool) : row==0 ? profiles.getChildAt(profile).getContentDescription() : "");
        action.setText(row!=1 ? AppLanguage.get(a, R.string.ui_ok) : media ? app==apps.size() ? AppLanguage.get(a, R.string.ui_add) : AppLanguage.get(a, R.string.ui_open)
                : current().ready ? AppLanguage.get(a, R.string.ui_start) : current().action);
        extra.setText(media ? AppLanguage.get(a, R.string.ui_manage) : AppLanguage.get(a, R.string.home_options));
        ((View)extra.getParent()).setVisibility(row==1 ? VISIBLE : GONE);
        for (int i=0;i<dock.getChildCount();i++) {
            View v=dock.getChildAt(i);
            v.setContentDescription(dockLabel(i));
            v.setTooltipText(dockLabel(i));
        }
        positionTitle();
        invalidate();
    }

    private void options() {
        sound.play(NsSound.OK);
        if (media) AppPicker.open(a,true,this::loadApps);
        else current().manage.run();
    }

    private void activate() {
        long now=SystemClock.uptimeMillis();
        if (now-lastPress<360 || LaunchLift.active(a)) return;
        lastPress=now;
        if (row==0) { profiles.getChildAt(profile).performClick(); return; }
        if (row==2) { invokeDock(); return; }
        if (media || !current().ready) sound.play(NsSound.OK);
        if (media) {
            if (app==apps.size()) AppPicker.open(a,true,this::loadApps);
            else apps.get(app).launch(a);
        } else current().primary.run();
    }

    private void menu(String label,String[] names,Runnable[] clicks) {
        Sheet.Body body=new Sheet.Body(a);
        android.app.AlertDialog dialog=new Sheet(a).setTitle(label).setView(body)
                .setNegativeButton(android.R.string.cancel,null).create();
        for (int i=0;i<names.length;i++) {
            Runnable click=clicks[i];
            if (click!=null) body.group(PUi.button(a,names[i],PUi.Kind.TONAL,v -> {
                dialog.dismiss();
                click.run();
            }));
        }
        dialog.show();
    }

    private void invokeDock() {
        if (tool==2 && !media || tool==0 && media) { switchShelf(); return; }
        sound.play(NsSound.OK);
        switch (tool) {
            case 0:
                menu(dockLabel(0),new String[]{AppLanguage.get(a, R.string.ui_sort),AppLanguage.get(a, R.string.ui_home_view),AppLanguage.get(a, R.string.ui_builds),
                        AppLanguage.get(a, R.string.home_file_access_2),AppLanguage.get(a, R.string.home_library_settings)},
                        new Runnable[]{sort,views,tasks,access,() -> { settings.run(); a.getWindow().getDecorView().post(() -> SettingsPage.go(a,"Library")); }});
                break;
            case 1: if (media) AppPicker.open(a,false,null); else search.run(); break;
            case 2: AppPicker.open(a,false,null); break;
            case 3:
                if (media) {
                    if (app==apps.size()) AppPicker.open(a,true,this::loadApps);
                    else if (!LauncherMode.open(a,new android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.fromParts("package",apps.get(app).component.getPackageName(),null)))) LauncherMode.unavailable(a);
                } else if (TitleMetadata.get(current().id)!=null) TitleDetail.show(a,current().id,current().time);
                else current().manage.run();
                break;
            case 4: dev.peanuts.controllers.ControllersActivity.open(a); break;
            case 5: settings.run(); break;
            case 6:
                menu(dockLabel(6),new String[]{AppLanguage.get(a, R.string.home_android_home),AppLanguage.get(a, R.string.ui_launcher_mode),AppLanguage.get(a, R.string.home_system_settings)},
                        new Runnable[]{LauncherMode.active(a) ? null : () -> a.moveTaskToBack(true),() -> LauncherMode.menu(a),() -> LauncherMode.settings(a)});
        }
    }

    @Override void gameStarted() { sound.play(NsSound.START); }
    @Override void playTime(String id,long ms,long last) {
        for (ConsoleHome.Game item:games) if (item.id.equalsIgnoreCase(id)) {
            item.time=ms;
            item.last=last;
            break;
        }
    }
    @Override void focusContent() { if (isAttachedToWindow()) requestFocus(); }
    @Override boolean back() {
        if (row!=1) { row=1; update(); sound.play(NsSound.BACK); return true; }
        if (media) { switchShelf(); return true; }
        return false;
    }
    @Override void buildProgress(String id,int percent,boolean failed) {
        for (ConsoleHome.Game item:games) if (item.id.equalsIgnoreCase(id)) {
            item.state=failed ? AppLanguage.get(a, R.string.ui_stopped) : AppLanguage.get(a, R.string.home_building)+percent+"%";
            if (item==current()) update();
            break;
        }
    }

    @Override boolean key(KeyEvent e) {
        int code=e.getKeyCode();
        boolean down=e.getAction()==KeyEvent.ACTION_DOWN;
        boolean first=down && e.getRepeatCount()==0;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (!down) return true;
                int delta=code==KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1;
                if (row==1) choose(index()+delta,true);
                else {
                    int next=(row==0 ? profile : tool)+delta;
                    if (next<0 || next>=(row==0 ? profiles : dock).getChildCount()) return true;
                    if (row==0) profile=next;
                    else tool=next;
                    sound.play(NsSound.FOCUS);
                    update();
                }
                break;
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (first) {
                    int next=row+(code==KeyEvent.KEYCODE_DPAD_UP ? -1 : 1);
                    if (next<0 || next>2) return true;
                    row=next;
                    sound.play(row==1 ? NsSound.MOVE : NsSound.FOCUS);
                    update();
                }
                break;
            case KeyEvent.KEYCODE_BUTTON_L1:
            case KeyEvent.KEYCODE_BUTTON_R1:
            case KeyEvent.KEYCODE_TAB: if (first) switchShelf(); break;
            case KeyEvent.KEYCODE_BUTTON_START:
            case KeyEvent.KEYCODE_PLUS: if (first) options(); break;
            case KeyEvent.KEYCODE_BUTTON_Y: if (first) { if (media) options(); else sort.run(); } break;
            case KeyEvent.KEYCODE_BUTTON_B: if (!down && !e.isCanceled()) a.onBackPressed(); break;
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_DPAD_CENTER: if (!down && !e.isCanceled()) activate(); break;
            default:return false;
        }
        return true;
    }

    @Override protected void dispatchDraw(Canvas c) {
        super.dispatchDraw(c);
        if (LaunchLift.active(a)) return;
        ViewGroup group=row==1 ? shelf : row==0 ? profiles : dock;
        View tile=group.getChildAt(row==1 ? index() : row==0 ? profile : tool);
        if (tile==null) return;
        float x=tile.getLeft()+(row==1 ? -scroll.getScrollX() : group.getLeft());
        float y=tile.getTop()+(row==1 ? scroll.getTop() : group.getTop());
        boolean pulse=Motion.on() && hasWindowFocus() && isShown();
        float f=pulse ? .5f+.5f*(float)Math.sin(SystemClock.uptimeMillis()*.0046) : .45f;
        outline.setColor(Color.rgb(0,(int)(170+70*f),(int)(191+50*f)));
        outline.setAlpha(Math.round(255*entrance.focus()));
        float margin=outline.getStrokeWidth()*1.38f;
        float radius=row==1 ? margin*.42f : tile.getHeight();
        c.drawRoundRect(x-margin,y-margin,x+tile.getWidth()+margin,y+tile.getHeight()+margin,radius,radius,outline);
        if (pulse) postInvalidateDelayed(42);
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) invalidate();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        sound.attach();
    }

    @Override protected void onDetachedFromWindow() {
        revision++;
        removeCallbacks(showCard);
        removeCallbacks(cacheBanner);
        sound.release();
        super.onDetachedFromWindow();
    }

    static final class Status extends View {
        private final Activity a;
        private final int ink;
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Runnable refresh=this::refresh;
        private boolean wifi;
        private int level;
        Status(Activity host,int color) { super(host); a=host; ink=color; }
        private void refresh() {
            ConnectivityManager net=a.getSystemService(ConnectivityManager.class);
            NetworkCapabilities caps=net.getNetworkCapabilities(net.getActiveNetwork());
            wifi=caps!=null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
            level=a.getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
            setContentDescription((wifi ? "Wi-Fi   " : "")+level+"%");
            invalidate();
            postDelayed(refresh,30000);
        }
        @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); refresh(); }
        @Override protected void onDetachedFromWindow() { removeCallbacks(refresh); super.onDetachedFromWindow(); }
        @Override protected void onDraw(Canvas c) {
            c.scale(getHeight()/60f,getHeight()/60f);
            p.setColor(ink);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3);
            if (wifi) {
                for (int r=7;r<=20;r+=6) c.drawArc(39-r,39-r,39+r,39+r,225,90,false,p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(39,39,2,p);
            }
            p.setStyle(Paint.Style.STROKE);
            c.drawRect(78,21,109,39,p);
            p.setStyle(Paint.Style.FILL);
            c.drawRect(110,26,114,34,p);
            if (level<=15) p.setColor(0xffe60012);
            c.drawRect(81,24,81+Math.max(0,Math.min(level,100))*.25f,36,p);
        }
    }
}
