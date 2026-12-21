package io.github.daros134.dotarcade;

import java.util.Arrays;
import java.util.Random;

/**
 * Interactive 13x13 toy controlled by phone motion. Plain Java, no Android dependencies.
 * Coordinates as on the matrix seen from the back of the phone: x to the right, y down.
 */
abstract class Toy {
    static final int N = 13, STEP_MS = 40;
    private static final int[] ROWS = {5, 9, 11, 11, 13, 13, 13, 13, 13, 11, 11, 9, 5};
    static final String[] IDS = {"ball", "sand", "water", "collector", "dice", "spinner",
            "hourglass", "level", "newton", "pet", "oracle", "fireworks"};

    /** Motion state: gravity (m/s²; gz points into the phone), clockwise rotation (rad/s), shake counter. */
    static class State {
        volatile float gx, gy = 9.81f, gz, spin, shakePower;
        volatile float ux, uy, uz;                              // gravity without hand movement; all 0 if unavailable
        volatile int shakes;
    }

    final Random rnd = new Random();
    java.util.function.Consumer<Games.Buzz> onBuzz = b -> {};

    abstract void step(float dt, State s);
    abstract float at(int x, int y);                            // brightness 0..1

    final int[] frame(int brightness) {
        int[] f = new int[N * N];
        for (int y = 0; y < N; y++) for (int x = 0; x < N; x++)
            if (isLed(x, y)) f[y * N + x] = (int) (255 * clamp(at(x, y)) * brightness / 100);
        return f;
    }

    static Toy create(String id) {
        switch (id) {
            case "ball": return new Ball();
            case "sand": return new Sand();
            case "water": return new Water();
            case "collector": return new Collector();
            case "dice": return new Dice();
            case "spinner": return new Spinner();
            default: Toy t = MoreToys.create(id); return t != null ? t : Games.create(id);
        }
    }

    static boolean isLed(int x, int y) {
        return x >= 0 && y >= 0 && x < N && y < N && Math.abs(x - 6) <= ROWS[y] / 2;
    }
    static float clamp(double v) { return (float) Math.max(0, Math.min(1, v)); }
    static float dot(int x, int y, double cx, double cy, double r) { return clamp(r + .5 - Math.hypot(x - cx, y - cy)); }
    static float segment(int x, int y, double ax, double ay, double bx, double by, double w) {
        double l = (bx - ax) * (bx - ax) + (by - ay) * (by - ay);
        double t = l == 0 ? 0 : Math.max(0, Math.min(1, ((x - ax) * (bx - ax) + (y - ay) * (by - ay)) / l));
        return clamp(w + .5 - Math.hypot(x - ax - t * (bx - ax), y - ay - t * (by - ay)));
    }

    /** A ball rolling on a round tray; the rim lights up on impact. */
    static class Ball extends Toy {
        static final float ACCEL = 6, LIMIT = 5, BOUNCE = .55f;
        float x = 6, y = 6, vx, vy, hit, hitX, hitY, radius = 1.1f;

        @Override void step(float dt, State s) {
            for (int i = 0; i < 2; i++) move(dt / 2, s);
            hit = Math.max(0, hit - dt * 4);
        }

        private void move(float dt, State s) {
            float drag = (float) Math.exp(-.6 * dt);
            vx = (vx + s.gx * ACCEL * dt) * drag;
            vy = (vy + s.gy * ACCEL * dt) * drag;
            x += vx * dt;
            y += vy * dt;
            float dx = x - 6, dy = y - 6, d = (float) Math.hypot(dx, dy);
            if (d <= LIMIT) return;
            float nx = dx / d, ny = dy / d, vn = vx * nx + vy * ny;
            x = 6 + nx * LIMIT;
            y = 6 + ny * LIMIT;
            if (vn <= 0) return;
            float e = vn > 3 ? BOUNCE : 0;                      // no jitter once the ball rests
            vx -= (1 + e) * vn * nx;
            vy -= (1 + e) * vn * ny;
            if (vn > 6) { hit = Math.min(1, vn / 22); hitX = 6 + nx * 6; hitY = 6 + ny * 6; }
        }

        @Override float at(int px, int py) {
            float v = dot(px, py, x, y, radius);
            v = Math.max(v, .35f * dot(px, py, x - vx * .05, y - vy * .05, radius * .8));     // trail
            if (hit > 0 && Math.hypot(px - 6, py - 6) > 5.2)
                v = Math.max(v, hit * clamp(1.4 - Math.hypot(px - hitX, py - hitY) / 3.5));
            return v;
        }
    }

    /** The ball collects blinking dots; each one bursts into a ring. */
    static final class Collector extends Ball {
        private float tx = 9, ty = 4, time, burst = 9, bx, by;

        Collector() { radius = .75f; }

        @Override void step(float dt, State s) {
            super.step(dt, s);
            time += dt;
            burst += dt;
            if (Math.hypot(x - tx, y - ty) > 1.5) return;
            burst = 0;
            bx = tx;
            by = ty;
            do {
                double a = rnd.nextDouble() * 2 * Math.PI, r = 4.6 * Math.sqrt(rnd.nextDouble());
                tx = Math.round(6 + r * Math.cos(a));
                ty = Math.round(6 + r * Math.sin(a));
            } while (Math.hypot(x - tx, y - ty) < 4);
        }

        @Override float at(int px, int py) {
            float v = super.at(px, py);
            if (px == tx && py == ty) v = Math.max(v, (float) (.6 + .4 * Math.sin(time * 9)));
            if (burst < .45f) {
                double ring = Math.abs(Math.hypot(px - bx, py - by) - burst * 14);
                v = Math.max(v, clamp(1 - ring) * (1 - burst / .45f));
            }
            return v;
        }
    }

    /** Grains sliding towards the ground. */
    static final class Sand extends Toy {
        private static final int GRAINS = 48;
        private static final int[] DX = {1, 1, 0, -1, -1, -1, 0, 1}, DY = {0, 1, 1, 1, 0, -1, -1, -1};
        private final float[] cell = new float[N * N];          // 0 = empty, otherwise the grain's brightness
        private float acc;

        Sand() {
            for (int n = 0; n < GRAINS; ) {
                int x = rnd.nextInt(N), y = rnd.nextInt(N);
                if (isLed(x, y) && cell[y * N + x] == 0) { cell[y * N + x] = .35f + .65f * rnd.nextFloat(); n++; }
            }
        }

        @Override void step(float dt, State s) {
            float gx = s.gx, gy = s.gy;
            double g = Math.hypot(gx, gy);
            if (g < 1) return;                                  // the phone lies flat
            acc += dt * 30 * Math.min(1.3, .25 + g / 9.81);
            for (; acc >= 1; acc--) fall(gx, gy);
        }

        private void fall(float gx, float gy) {
            Integer[] order = new Integer[N * N];
            for (int i = 0; i < order.length; i++) order[i] = i;
            Arrays.sort(order, (a, b) -> Float.compare(b % N * gx + b / N * gy, a % N * gx + a / N * gy));
            double angle = Math.atan2(gy, gx) / (Math.PI / 4);
            for (int i : order) {                               // starting with the lowest grains
                if (cell[i] == 0) continue;
                int dir = (int) Math.round(angle + rnd.nextFloat() - .5f), side = rnd.nextBoolean() ? 1 : -1;
                if (!move(i, dir) && !move(i, dir + side)) move(i, dir - side);
            }
        }

        private boolean move(int i, int dir) {
            dir &= 7;
            int x = i % N + DX[dir], y = i / N + DY[dir];
            if (!isLed(x, y) || cell[y * N + x] != 0) return false;
            cell[y * N + x] = cell[i];
            cell[i] = 0;
            return true;
        }

        @Override float at(int x, int y) { return cell[y * N + x]; }
    }

    /** Water: the surface follows gravity with inertia, so it sloshes. */
    static final class Water extends Toy {
        private float ux, uy = 1, vx, vy, tx, ty = 1, phase;

        @Override void step(float dt, State s) {
            double g = Math.hypot(s.gx, s.gy);
            if (g > 1.2) { tx = (float) (s.gx / g); ty = (float) (s.gy / g); }
            for (int i = 0; i < 2; i++) {
                float h = dt / 2;
                vx += (70 * (tx - ux) - 4 * vx) * h;
                vy += (70 * (ty - uy) - 4 * vy) * h;
                ux += vx * h;
                uy += vy * h;
            }
            phase += dt * 5;
        }

        @Override float at(int x, int y) {
            double len = Math.max(.35, Math.hypot(ux, uy)), a = ux / len, b = uy / len;
            double amp = Math.min(1.3, .25 + .35 * Math.hypot(vx, vy));
            double along = (x - 6) * -b + (y - 6) * a;
            double depth = (x - 6) * a + (y - 6) * b - .4 + amp * Math.sin(along * .75 + phase);
            return clamp(depth + .5) * (depth < .9 ? 1 : .3f);
        }
    }

    /** Dice: shake to roll. */
    static final class Dice extends Toy {
        private static final int[][] PIPS = {                   // cells of a 3x3 grid
                {4}, {0, 8}, {0, 4, 8}, {0, 2, 6, 8}, {0, 2, 4, 6, 8}, {0, 2, 3, 5, 6, 8}};
        private int face = rnd.nextInt(6), seen = -1;
        private float rolling, next, flash;

        int face() { return face + 1; }

        @Override void step(float dt, State s) {
            if (seen != s.shakes) {
                if (seen >= 0) rolling = 1.1f;
                seen = s.shakes;
                next = 0;
            }
            flash = Math.max(0, flash - dt * 2);
            if (rolling <= 0) return;
            rolling -= dt;
            next -= dt;
            if (rolling <= 0) { face = rnd.nextInt(6); flash = 1; return; }
            if (next <= 0) {
                face = (face + 1 + rnd.nextInt(5)) % 6;
                next = .06f + .16f * (1 - rolling / 1.1f);      // slows down before it stops
            }
        }

        @Override float at(int x, int y) {
            float v = 0;
            for (int p : PIPS[face]) if (Math.abs(x - 2 - p % 3 * 4) + Math.abs(y - 2 - p / 3 * 4) <= 1) v = 1;
            if (rolling > 0) v *= .45f;
            else if (v == 0 && Math.hypot(x - 6, y - 6) > 5.2) v = flash * .5f;
            return v;
        }
    }

    /** A spinner driven by turning the phone (gyroscope); it keeps going and slowly loses speed. */
    static final class Spinner extends Toy {
        private double angle = -Math.PI / 2, speed;

        double speed() { return speed; }

        @Override void step(float dt, State s) {
            if (Math.abs(s.spin) > .4f) speed += s.spin * 7 * dt;
            speed = Math.max(-22, Math.min(22, speed * Math.exp(-.45 * dt)));
            if (Math.abs(speed) < .15) speed = 0;
            angle += speed * dt;
        }

        @Override float at(int x, int y) {
            float v = dot(x, y, 6, 6, 1);
            for (int i = 0; i < 3; i++) {
                double a = angle + i * 2 * Math.PI / 3, c = Math.cos(a), s = Math.sin(a);
                double t = Math.max(0, Math.min(4.6, (x - 6) * c + (y - 6) * s));
                v = Math.max(v, .45f * clamp(.9 - Math.hypot(x - 6 - t * c, y - 6 - t * s)));
                v = Math.max(v, dot(x, y, 6 + 4.6 * c, 6 + 4.6 * s, 1));
            }
            return v;
        }
    }
}
