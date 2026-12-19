package dev.peanuts.ui;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import dev.nxnative.android.R;

final class NsSound {
    static final String PREFS="ns_audio";
    static final int MOVE=0, FOCUS=1, OK=2, BACK=3, START=4;
    private static final int[] RAW={R.raw.ns_move,R.raw.ns_focus,R.raw.ns_ok,R.raw.ns_back,R.raw.ns_start};
    private final Context context;
    private final int[] ids=new int[RAW.length];
    private final boolean[] loaded=new boolean[RAW.length];
    private SoundPool pool;
    private int stream;
    NsSound(Context c) { context=c; }

    void attach() {
        pool=new SoundPool.Builder().setMaxStreams(3).setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
        pool.setOnLoadCompleteListener((source,id,status) -> {
            if (source!=pool || status!=0) return;
            for (int i=0;i<ids.length;i++) if (ids[i]==id) loaded[i]=true;
        });
        for (int i=0;i<ids.length;i++) ids[i]=pool.load(context,RAW[i],1);
    }

    void play(int cue) {
        if (context.getSharedPreferences(PREFS,0).getBoolean(ConsoleAudio.EFFECTS,true)) playMenu(cue);
    }

    // The in-game menu has its own sound preference, independent of the Home player.
    void playMenu(int cue) {
        if (pool==null || !loaded[cue]) return;
        if (stream!=0) pool.stop(stream);
        float gain=cue==FOCUS ? .30f : cue==START ? .68f : .54f;
        int id=pool.play(ids[cue],gain,gain,1,0,1);
        stream=cue==MOVE || cue==FOCUS ? id : 0;
    }

    void release() {
        if (pool==null) return;
        // Opening Settings can detach HOME in the same frame as the confirm cue.
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(pool::release,120);
        pool=null;
        stream=0;
        java.util.Arrays.fill(loaded,false);
    }
}
