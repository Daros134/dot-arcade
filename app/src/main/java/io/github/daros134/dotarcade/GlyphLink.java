package io.github.daros134.dotarcade;

import android.content.ComponentName;
import android.content.Context;
import android.util.Log;

import com.nothing.ketchum.Glyph;
import com.nothing.ketchum.GlyphMatrixManager;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * One matrix connection for the whole app. The SDK provides a single GlyphMatrixManager per process, so the player
 * and the Always-on toy have to share it: only the last user disconnects.
 */
final class GlyphLink {
    interface User { void onLink(boolean ready); }

    private static final String TAG = "DotArcade";
    private static final Set<User> users = new LinkedHashSet<>();
    private static boolean ready;

    private GlyphLink() {}

    static synchronized GlyphMatrixManager open(Context c, User u) {
        GlyphMatrixManager gm = GlyphMatrixManager.getInstance(c.getApplicationContext());
        users.add(u);
        if (users.size() > 1) {
            if (ready) u.onLink(true);
            return gm;
        }
        gm.init(new GlyphMatrixManager.Callback() {
            @Override public void onServiceConnected(ComponentName n) {
                boolean ok = gm.register(Glyph.DEVICE_25111p);
                Log.i(TAG, "connected, register=" + ok);
                set(true);
            }
            @Override public void onServiceDisconnected(ComponentName n) {
                Log.w(TAG, "disconnected");
                set(false);
            }
        });
        return gm;
    }

    private static synchronized void set(boolean on) {
        if (users.isEmpty()) return;
        ready = on;
        for (User u : new ArrayList<>(users)) u.onLink(on);
    }

    static synchronized void close(GlyphMatrixManager gm, User u) {
        if (!users.remove(u) || !users.isEmpty()) return;
        ready = false;
        try { gm.unInit(); } catch (RuntimeException e) { Log.w(TAG, "unInit failed: " + e.getMessage()); }
    }
}
