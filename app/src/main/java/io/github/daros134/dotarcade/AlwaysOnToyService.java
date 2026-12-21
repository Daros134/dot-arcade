package io.github.daros134.dotarcade;

import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.PowerManager;
import android.util.Log;

import com.nothing.ketchum.GlyphToy;

/** Always-on Glyph Toy: runs the chosen toy for as long as the system keeps it bound. */
public class AlwaysOnToyService extends Service {
    /** True while the system uses Dot Arcade as the Always-on toy. */
    static volatile boolean bound;
    private GlyphPlayer player;
    private PowerManager.WakeLock lock;
    private final SharedPreferences.OnSharedPreferenceChangeListener onPrefs = (p, key) -> refresh();

    private final Messenger messenger = new Messenger(new Handler(Looper.getMainLooper()) {
        @Override public void handleMessage(Message msg) {
            if (msg.what != GlyphToy.MSG_GLYPH_TOY) { super.handleMessage(msg); return; }
            // Sent every minute: the toy keeps running, or restarts if it has stalled.
            if (GlyphToy.EVENT_AOD.equals(msg.getData().getString(GlyphToy.MSG_GLYPH_TOY_DATA))) refresh();
        }
    });

    private void refresh() { if (player != null) player.refresh(); }

    @Override public IBinder onBind(Intent i) {
        Log.i("DotArcade", "toy bound");
        bound = true;
        // Without it the CPU falls asleep with the screen off and the toy freezes.
        lock = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dotarcade:toy");
        lock.acquire();
        player = new GlyphPlayer(this, false);
        player.play();
        Prefs.of(this).registerOnSharedPreferenceChangeListener(onPrefs);
        return messenger.getBinder();
    }

    @Override public boolean onUnbind(Intent i) { stop(); return false; }
    @Override public void onDestroy() { stop(); super.onDestroy(); }

    private void stop() {
        if (player == null) return;
        Log.i("DotArcade", "toy unbound");
        bound = false;
        Prefs.of(this).unregisterOnSharedPreferenceChangeListener(onPrefs);
        player.close();
        player = null;
        if (lock.isHeld()) lock.release();
    }
}
