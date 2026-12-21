package io.github.daros134.dotarcade;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.util.Log;

/** Accelerometer, gravity sensor and gyroscope in matrix coordinates; enabled only while somebody uses them. */
final class Motion implements SensorEventListener {
    private static final float SHAKE = 8;                       // m/s² above gravity
    private static final long SHAKE_GAP_NS = 350_000_000L;

    /** The same motion seen from the back (matrix) and from the front (on-screen preview). */
    final Toy.State back = new Toy.State(), front = new Toy.State();
    private final SensorManager sm;
    private final Handler handler;
    private int users;
    private long lastShake;

    Motion(Context c, Handler h) {
        sm = c.getSystemService(SensorManager.class);
        handler = h;
    }

    void acquire() {
        if (users++ > 0) return;
        for (int type : new int[]{Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_GRAVITY, Sensor.TYPE_GYROSCOPE}) {
            Sensor s = sm.getDefaultSensor(type);
            if (s == null || !sm.registerListener(this, s, SensorManager.SENSOR_DELAY_GAME, handler))
                Log.w("DotArcade", "sensor unavailable: " + type);
        }
    }

    void release() {
        if (users == 0 || --users > 0) return;
        sm.unregisterListener(this);
        back.spin = front.spin = 0;
    }

    @Override public void onSensorChanged(SensorEvent e) {
        float[] v = e.values;
        if (e.sensor.getType() == Sensor.TYPE_GYROSCOPE) {
            back.spin = v[2];                                   // positive = clockwise, seen from the back
            front.spin = -v[2];
            return;
        }
        if (e.sensor.getType() == Sensor.TYPE_GRAVITY) {
            back.ux = v[0];
            back.uy = v[1];
            back.uz = -v[2];
            front.ux = -v[0];
            front.uy = v[1];
            front.uz = v[2];
            return;
        }
        // The accelerometer measures the force opposing gravity, and X is mirrored from the back: the signs cancel out.
        back.gx += (v[0] - back.gx) * .4f;
        back.gy += (v[1] - back.gy) * .4f;
        back.gz += (-v[2] - back.gz) * .4f;
        front.gx = -back.gx;
        front.gy = back.gy;
        front.gz = -back.gz;
        double force = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        if (Math.abs(force - SensorManager.GRAVITY_EARTH) > SHAKE && e.timestamp - lastShake > SHAKE_GAP_NS) {
            lastShake = e.timestamp;
            back.shakePower = front.shakePower = (float) Math.abs(force - SensorManager.GRAVITY_EARTH);
            back.shakes++;
            front.shakes++;
        }
    }

    @Override public void onAccuracyChanged(Sensor s, int a) {}
}
