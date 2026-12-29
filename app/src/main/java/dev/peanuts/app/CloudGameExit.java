package dev.peanuts.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** The game process terminates immediately after Stop. Only the launcher owns cloud credentials and work. */
public final class CloudGameExit extends BroadcastReceiver {
    static void notifyStop(GameActivity game) {
        String title = game.getIntent().getStringExtra("title_id");
        if (title == null || GameActivity.runSave() == null || dev.peanuts.build.ShaderCapture.active(game)) return;
        game.sendBroadcast(new Intent(game, CloudGameExit.class)
                .putExtra("title_id", title).putExtra("pid", android.os.Process.myPid()));
    }

    @Override public void onReceive(Context c, Intent i) {
        String title = i.getStringExtra("title_id");
        int pid = i.getIntExtra("pid", 0);
        if (title != null && pid > 0) CloudTasks.automatic(c, title, pid);
    }
}
