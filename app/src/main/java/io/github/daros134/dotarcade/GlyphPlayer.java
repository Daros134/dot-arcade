package io.github.daros134.dotarcade;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Log;

import com.nothing.ketchum.GlyphException;
import com.nothing.ketchum.GlyphMatrixFrame;
import com.nothing.ketchum.GlyphMatrixManager;
import com.nothing.ketchum.GlyphMatrixObject;

/** Runs a game or a toy on the matrix, either for the app (app=true) or as the Always-on toy. */
final class GlyphPlayer {
    private static final String TAG = "DotArcade";
    private static final long YIELD_MS = 250, STALL_MS = 3000;
    private final Context ctx;
    private final boolean app;
    private final HandlerThread thread = new HandlerThread("glyph-player");
    private final Handler h;
    private final GlyphMatrixManager gm;
    private volatile boolean closed;
    // the fields below are used only on the player thread
    private boolean ready, moving, yielded;
    private int shown;
    private long nextAt;
    private String loaded = "";
    private Toy toy;
    private final Motion motion;
    private final Haptics haptics;
    private final Runnable tick = this::tick;
    private final GlyphLink.User link = this::onLink;

    GlyphPlayer(Context c, boolean app) {
        ctx = c.getApplicationContext();
        this.app = app;
        Catalog.localize(c);
        thread.start();
        h = new Handler(thread.getLooper());
        motion = new Motion(ctx, h);
        haptics = new Haptics(ctx);
        gm = GlyphLink.open(ctx, link);
    }

    private void onLink(boolean on) {
        h.post(() -> {
            if (closed) return;
            ready = on;
            if (on) restart();
        });
    }

    private String wanted() { return app ? Prefs.playing(ctx) : Prefs.aod(ctx); }

    /** Like play(), but keeps going if the choice has not changed and frames are still flowing. */
    void refresh() {
        h.post(() -> {
            if (!loaded.equals(wanted()) || SystemClock.uptimeMillis() > nextAt + STALL_MS) play();
        });
    }

    /** Starts the chosen game or toy from the beginning. */
    void play() {
        h.post(() -> {
            if (closed) return;
            String id = loaded = wanted();
            toy = Toy.create(id);
            toy.onBuzz = haptics::play;
            if (toy instanceof Games.Game) {
                Games.Game g = (Games.Game) toy;
                g.best = Prefs.best(ctx, id);
                g.onScore = score -> {
                    if (score > Prefs.best(ctx, id)) Prefs.of(ctx).edit().putInt(Prefs.BEST + id, score).apply();
                };
            }
            useMotion(true);
            restart();
        });
    }

    private void useMotion(boolean on) {
        if (on == moving) return;
        moving = on;
        if (on) motion.acquire(); else motion.release();
    }

    private int[] render(int[] f) {
        int[] argb = new int[f.length];
        for (int i = 0; i < f.length; i++) argb[i] = 0xFF000000 | f[i] * 0x010101;
        Bitmap b = Bitmap.createBitmap(argb, Toy.N, Toy.N, Bitmap.Config.ARGB_8888);
        GlyphMatrixObject o = new GlyphMatrixObject.Builder().setImageSource(b).build();
        GlyphMatrixFrame frame = new GlyphMatrixFrame.Builder().addTop(o).build(ctx);
        return frame.render();
    }

    private void restart() {
        h.removeCallbacks(tick);
        nextAt = SystemClock.uptimeMillis();
        tick();
    }

    private void tick() {
        if (closed || !ready || toy == null) return;
        // The Always-on toy steps aside while the app is playing: otherwise their frames would alternate
        // and a second, hidden toy would keep vibrating.
        boolean busy = !app && PlayerService.running;
        if (busy || yielded) {
            yielded = busy;
            useMotion(!busy);
            nextAt = SystemClock.uptimeMillis() + YIELD_MS;
            h.postAtTime(tick, nextAt);
            return;
        }
        try {
            toy.step(Toy.STEP_MS / 1000f, motion.back);
            int[] frame = render(toy.frame(Prefs.brightness(ctx)));
            if (app) gm.setAppMatrixFrame(frame); else gm.setMatrixFrame(frame);
            if (shown++ % 1500 == 0) Log.i(TAG, loaded + ": frames shown: " + shown);
        } catch (GlyphException | RuntimeException e) {
            Log.e(TAG, "frame failed", e);
            return;
        }
        nextAt = Math.max(nextAt + Toy.STEP_MS, SystemClock.uptimeMillis());
        h.postAtTime(tick, nextAt);
    }

    void close() {
        closed = true;
        h.post(() -> {
            h.removeCallbacks(tick);
            useMotion(false);
            try {
                if (ready) { if (app) gm.closeAppMatrix(); else if (!PlayerService.running) gm.turnOff(); }
            } catch (GlyphException | RuntimeException e) {
                Log.w(TAG, "close failed", e);
            }
            GlyphLink.close(gm, link);
            thread.quitSafely();
        });
    }
}
