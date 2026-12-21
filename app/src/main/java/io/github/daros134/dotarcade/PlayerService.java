package io.github.daros134.dotarcade;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;
import android.os.PowerManager;

/** Runs the chosen game or toy until stopped, also with the screen off. */
public class PlayerService extends Service {
    static final String STOP = "stop";
    static volatile boolean running;
    /** Set by the visible activity (main thread) so it can follow the Stop button in the notification. */
    static Runnable onChange;
    private GlyphPlayer player;
    private PowerManager.WakeLock lock;

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        running = true;
        if (player == null) {
            lock = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dotarcade:play");
            lock.acquire();
            player = new GlyphPlayer(this, true);
        }
        player.play();
        changed();
        return START_NOT_STICKY;
    }

    private Notification notification() {
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("play", getString(R.string.channel), NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, PlayerService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "play")
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(getString(R.string.now_playing, Catalog.name(this, Prefs.playing(this))))
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null, getString(R.string.stop), stop).build())
                .build();
    }

    private static void changed() { if (onChange != null) onChange.run(); }

    @Override public void onDestroy() {
        running = false;
        if (player != null) player.close();
        if (lock != null && lock.isHeld()) lock.release();
        changed();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
