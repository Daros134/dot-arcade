package io.github.daros134.dotarcade;

import android.content.Context;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;

/** Vibration for game events; can be turned off in the app. */
final class Haptics {
    private final Context ctx;
    private final Vibrator vibrator;
    private final VibrationAttributes attrs =
            new VibrationAttributes.Builder().setUsage(VibrationAttributes.USAGE_MEDIA).build();

    Haptics(Context c) {
        ctx = c;
        vibrator = c.getSystemService(VibratorManager.class).getDefaultVibrator();
    }

    static boolean enabled(Context c) { return Prefs.of(c).getBoolean("haptics", true); }

    void play(Games.Buzz b) {
        if (enabled(ctx) && vibrator.hasVibrator()) vibrator.vibrate(effect(b), attrs);
    }

    private static VibrationEffect effect(Games.Buzz b) {
        switch (b) {
            case TICK: return VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK);
            case POINT: return VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK);
            case GO: return VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK);
            case LOSS: return VibrationEffect.createWaveform(new long[]{0, 50, 70, 50}, -1);
            case RECORD: return VibrationEffect.createWaveform(new long[]{0, 180, 120, 45, 70, 45, 70, 130}, -1);
            default: return VibrationEffect.createWaveform(new long[]{0, 220}, -1);       // OVER
        }
    }
}
