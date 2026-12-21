package io.github.daros134.dotarcade;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Second set of toys. Plain Java, no Android dependencies. */
final class MoreToys {
    private static final int N = Toy.N;

    private MoreToys() {}

    static Toy create(String id) {
        switch (id) {
            case "hourglass": return new Hourglass();
            case "level": return new Level();
            case "newton": return new Newton();
            case "pet": return new Pet();
            case "oracle": return new Oracle();
            case "fireworks": return new Fireworks();
            default: return null;
        }
    }

    /** Hourglass: sand runs for a set time; flip to start over, shake to change the time. */
    static final class Hourglass extends Toy {
        static final int[] MINUTES = {1, 3, 5, 10};
        static final int[] UP = cells(true), DOWN = cells(false);
        static final int TOTAL = UP.length;
        float sand = TOTAL, label = 1.5f, done;
        int choice, seen = -1;
        boolean upright = true;

        /** Chamber cells from the neck (top) or from the floor (bottom), centre outwards. */
        private static int[] cells(boolean top) {
            int[] widths = {7, 7, 5, 3, 1};
            List<Integer> out = new ArrayList<>();
            for (int k = 0; k < 5; k++) {
                int row = top ? 5 - k : 11 - k, w = widths[top ? 4 - k : k];
                for (int d = 0; d <= w / 2; d++) {
                    out.add(row * N + 6 - d);
                    if (d > 0) out.add(row * N + 6 + d);
                }
            }
            return out.stream().mapToInt(i -> i).toArray();
        }

        float seconds() { return MINUTES[choice] * 60; }

        @Override void step(float dt, State s) {
            if (seen >= 0 && seen != s.shakes) {
                choice = (choice + 1) % MINUTES.length;
                sand = TOTAL;
                label = 1.5f;
                done = 0;
                onBuzz.accept(Games.Buzz.TICK);
            }
            seen = s.shakes;
            if (s.gy > 3 && !upright || s.gy < -3 && upright) {  // flipped: the chambers swap
                upright = !upright;
                sand = TOTAL - sand;
                done = 0;
            }
            label = Math.max(0, label - dt);
            done = Math.max(0, done - dt);
            if (label > 0 || sand <= 0) return;
            sand -= TOTAL / seconds() * dt;
            if (sand <= 0) { sand = 0; done = 3; onBuzz.accept(Games.Buzz.OVER); }
        }

        @Override float at(int x, int y) {
            if (label > 0) return Games.Game.number(MINUTES[choice], x, y);
            int c = upright ? y * N + x : (12 - y) * N + 12 - x;
            float v = shape(c, UP, sand);
            if (v < 0) {
                v = shape(c, DOWN, TOTAL - sand);
                if (done > 0 && v > 0 && (int) (done * 4) % 2 == 0) v *= .3f;
            }
            if (c == 6 * N + 6) return sand > 0 ? .6f : .06f;  // the neck with the sand stream
            return Math.max(0, v);
        }

        /** Brightness of a cell in a chamber holding `amount` grains; -1 if the cell is not part of it. */
        private static float shape(int c, int[] order, float amount) {
            for (int i = 0; i < order.length; i++)
                if (order[i] == c) return i < (int) amount ? 1 : i == (int) amount ? Math.max(.06f, amount % 1) : .06f;
            return -1;
        }
    }

    /** Spirit level: a bubble (flat and upright); shake to see the angle in degrees. */
    static final class Level extends Toy {
        float bx = 6, by = 6, angle;
        boolean degrees, level;
        int seen = -1;

        @Override void step(float dt, State s) {
            if (seen >= 0 && seen != s.shakes) degrees = !degrees;
            seen = s.shakes;
            double g = Math.max(1, Math.sqrt(s.gx * s.gx + s.gy * s.gy + s.gz * s.gz));
            float tx, ty;
            if (Math.abs(s.gz) > 5) {                            // flat: the bubble moves on both axes
                angle = (float) Math.toDegrees(Math.acos(Math.min(1, Math.abs(s.gz) / g)));
                tx = (float) (-s.gx / g / .17);
                ty = (float) (-s.gy / g / .17);
            } else {                                             // upright: like a tube level
                double roll = Math.atan2(s.gx, Math.abs(s.gy) < .01 ? .01 : s.gy);
                angle = (float) Math.abs(Math.toDegrees(roll));
                tx = (float) (-Math.toDegrees(roll) / 10);
                ty = 0;
            }
            float k = Math.min(1, dt * 8);
            bx += (6 + 4.5f * Math.max(-1, Math.min(1, tx)) - bx) * k;
            by += (6 + 4.5f * Math.max(-1, Math.min(1, ty)) - by) * k;
            boolean now = angle < 1;
            if (now && !level) onBuzz.accept(Games.Buzz.TICK);
            level = now;
        }

        @Override float at(int x, int y) {
            if (degrees) return Games.Game.number(Math.round(angle), x, y);
            double r = Math.hypot(x - 6, y - 6);
            float v = Math.abs(r - 1.9) < .5 ? (level ? .7f : .2f) : 0;
            return Math.max(v, dot(x, y, bx, by, 1.2));
        }
    }

    /** Newton's cradle: tilt or shake; the outer balls pass the motion on. */
    static final class Newton extends Toy {
        static final float L = 6, Y0 = 1;
        double left = -.8, right, wl, wr, phi;
        private boolean started;

        @Override void step(float dt, State s) {
            double g = Math.hypot(s.gx, s.gy);
            double target = g > 1.5 ? Math.atan2(s.gx, s.gy) : phi;
            if (!started) { phi = target; left = phi - .8; right = phi; started = true; }
            double dphi = Math.IEEEremainder(target - phi, 2 * Math.PI);
            phi += dphi;
            if (shakes(s)) wl -= 5;
            double w0 = 2.75 * Math.max(.5, g);
            for (int i = 0; i < 4; i++) {
                float h = dt / 4;
                wl += (-w0 * Math.sin(left - phi) - .15 * wl) * h;
                wr += (-w0 * Math.sin(right - phi) - .15 * wr) * h;
                left += wl * h;
                right += wr * h;
                if (left > phi) {                               // the left ball hits the row
                    left = phi;
                    if (right - phi < .02 && wl > 0) { kick(wl); wr = Math.max(wr, wl * .97); wl = 0; }
                    else wl = -.4 * wl;
                }
                if (right < phi) {
                    right = phi;
                    if (phi - left < .02 && wr < 0) { kick(wr); wl = Math.min(wl, wr * .97); wr = 0; }
                    else wr = -.4 * wr;
                }
            }
        }

        private int seen = -1;
        private boolean shakes(State s) { boolean b = seen >= 0 && seen != s.shakes; seen = s.shakes; return b; }
        private void kick(double w) { if (Math.abs(w) > 1.2) onBuzz.accept(Games.Buzz.TICK); }

        @Override float at(int x, int y) {
            float v = 0;
            for (int i = 0; i < 5; i++) {
                double a = i == 0 ? left : i == 4 ? right : phi, px = 2 + 2 * i, bx = px + L * Math.sin(a), by = Y0 + L * Math.cos(a);
                v = Math.max(v, .16f * segment(x, y, px, Y0, bx, by, .25));
                v = Math.max(v, .9f * dot(x, y, bx, by, .85));
            }
            return v;
        }
    }

    /** Pet: sleeps when left alone, wakes up when lifted, looks around and gets dizzy when shaken. */
    static final class Pet extends Toy {
        enum Mood { SLEEP, AWAKE, DIZZY }
        Mood mood = Mood.AWAKE;
        float still, surprise, dizzy, blink = 3, time, lookX, lookY;
        private float px, py, pz = 9.81f, activity;
        private int seen = -1;

        @Override void step(float dt, State s) {
            time += dt;
            float d = Math.abs(s.gx - px) + Math.abs(s.gy - py) + Math.abs(s.gz - pz);
            px = s.gx; py = s.gy; pz = s.gz;
            activity = activity * .85f + d;
            still = activity > .9f ? 0 : still + dt;
            if (seen >= 0 && seen != s.shakes) { mood = Mood.DIZZY; dizzy = 3; onBuzz.accept(Games.Buzz.LOSS); }
            seen = s.shakes;
            switch (mood) {
                case DIZZY: if ((dizzy -= dt) <= 0) mood = Mood.AWAKE; break;
                case SLEEP: if (activity > 2.5f) { mood = Mood.AWAKE; surprise = .9f; onBuzz.accept(Games.Buzz.TICK); } break;
                default: if (still > 8) mood = Mood.SLEEP;
            }
            surprise = Math.max(0, surprise - dt);
            if ((blink -= dt) < -.15f) blink = 2 + rnd.nextFloat() * 3;
            float k = Math.min(1, dt * 6);
            lookX += (Math.max(-1, Math.min(1, s.gx / 4)) - lookX) * k;
            lookY += (Math.max(-1, Math.min(1, -s.gz / 6)) - lookY) * k;
        }

        @Override float at(int x, int y) {
            if ((y == 2 || y == 3) && (x == 3 || x == 9 || (y == 3 && (x == 4 || x == 8)))) return .35f;
            boolean body = y >= 4 && y <= 11 && isLed(x, y) && !(y == 4 && (x < 2 || x > 10));
            float base = body ? (mood == Mood.SLEEP ? .07f + .05f * (float) Math.sin(time * 2) : .1f) : 0;
            for (int ex : new int[]{3, 8}) {
                if (mood == Mood.DIZZY) {                       // spinning eyes
                    int dx = x - ex - 1, dy = y - 7;
                    if (Math.abs(dx) <= 1 && Math.abs(dy) <= 1) {
                        if (dx == 0 && dy == 0) return .3f;
                        double a = Math.atan2(dy, dx) - time * 9;
                        return Math.abs(Math.IEEEremainder(a, 2 * Math.PI)) < .8 ? 1 : .15f;
                    }
                } else if (x == ex || x == ex + 1) {
                    if (mood == Mood.SLEEP || blink < 0) { if (y == 7) return .7f; }
                    else if (y == 6 || y == 7) {
                        int pxCol = ex + (lookX > .3f ? 1 : lookX < -.3f ? 0 : -1), pyRow = lookY > .3f ? 6 : 7;
                        boolean pupil = surprise <= 0 && x == (pxCol < ex ? ex + (int) ((time * .7) % 2) : pxCol) && y == pyRow;
                        return pupil ? 0 : 1;
                    }
                }
            }
            if (mood == Mood.SLEEP) {                           // a "z" floating up
                float t = time % 2.4f;
                if (x == 10 + (int) (t / 1.2f) && y == 4 - (int) (t * 1.6f)) return .5f * (1 - t / 2.4f);
            }
            if (mood == Mood.DIZZY && y == 9 + Math.abs(x - 6) % 2 && x >= 4 && x <= 8) return .6f;
            if (surprise > 0 && (x == 5 || x == 7) && (y == 9 || y == 10) || surprise > 0 && x == 6 && (y == 8 || y == 11)) return .7f;
            if (mood == Mood.AWAKE && surprise <= 0 && (y == 9 && (x == 5 || x == 7) || y == 10 && x == 6)) return .6f;
            return base;
        }
    }

    /** Oracle: ask a question and shake. */
    static final class Oracle extends Toy {
        /** The app replaces these with answers in the user's language. */
        static volatile String[] answers = {"YES", "NO", "MAYBE"};
        private static final int[] MARK = PixelText.frames("?").get(0);
        static final float SWIRL = .9f, FRAME = .07f;
        List<int[]> answer;
        float t = 99, time;
        private int seen = -1;

        @Override void step(float dt, State s) {
            time += dt;
            if (seen >= 0 && seen != s.shakes) {
                String[] a = answers;
                answer = PixelText.frames(a[rnd.nextInt(a.length)]);
                t = 0;
                onBuzz.accept(Games.Buzz.TICK);
            }
            seen = s.shakes;
            t += dt;
        }

        @Override float at(int x, int y) {
            if (answer != null && t < SWIRL) return rnd.nextInt(10) == 0 ? rnd.nextFloat() : 0;
            if (answer != null) {
                int i = (int) ((t - SWIRL) / FRAME), n = answer.size() == 1 ? 40 : answer.size();
                if (i < 2 * n) return answer.get(answer.size() == 1 ? 0 : i % n)[y * N + x] / 255f;
            }
            double r = Math.hypot(x - 6, y - 6);
            float v = Math.abs(r - 5.4) < .5 ? .25f : 0;
            return Math.max(v, MARK[y * N + x] / 255f * (float) (.6 + .25 * Math.sin(time * 2)));
        }
    }

    /** Fireworks: every shake launches a rocket; a harder shake makes a bigger burst. */
    static final class Fireworks extends Toy {
        final List<float[]> rockets = new ArrayList<>();        // {x, y, vy, power}
        final List<float[]> sparks = new ArrayList<>();         // {x, y, vx, vy, life, initial life}
        float idle, time;
        private int seen = -1;

        @Override void step(float dt, State s) {
            time += dt;
            if (seen >= 0 && seen != s.shakes) {
                float power = Math.max(.2f, Math.min(1, (s.shakePower - 6) / 14));
                rockets.add(new float[]{3 + rnd.nextInt(7), 12, -(9 + 5 * power), power});
                onBuzz.accept(Games.Buzz.TICK);
            }
            seen = s.shakes;
            for (Iterator<float[]> it = rockets.iterator(); it.hasNext(); ) {
                float[] r = it.next();
                r[2] += 10 * dt;
                r[1] += r[2] * dt;
                if (r[2] < -1) continue;
                it.remove();
                int n = 8 + (int) (16 * r[3]);
                float speed = 2.5f + 4 * r[3], life = 1 + .6f * r[3];
                for (int i = 0; i < n; i++) {
                    double a = 2 * Math.PI * i / n + rnd.nextFloat() * .3;
                    float v = speed * (.75f + .25f * rnd.nextFloat());
                    sparks.add(new float[]{r[0], r[1], (float) Math.cos(a) * v, (float) Math.sin(a) * v, life, life});
                }
                onBuzz.accept(r[3] > .6f ? Games.Buzz.GO : Games.Buzz.POINT);
            }
            for (Iterator<float[]> it = sparks.iterator(); it.hasNext(); ) {
                float[] p = it.next();
                float drag = (float) Math.exp(-1.2 * dt);
                p[2] *= drag;
                p[3] = p[3] * drag + 4 * dt;
                p[0] += p[2] * dt;
                p[1] += p[3] * dt;
                if ((p[4] -= dt) <= 0) it.remove();
            }
            idle = rockets.isEmpty() && sparks.isEmpty() ? idle + dt : 0;
        }

        @Override float at(int x, int y) {
            float v = 0;
            for (float[] r : rockets) {
                if (x == Math.round(r[0]) && y == Math.round(r[1])) v = 1;
                if (x == Math.round(r[0]) && y == Math.round(r[1]) + 1) v = Math.max(v, .35f);
            }
            for (float[] p : sparks) if (x == Math.round(p[0]) && y == Math.round(p[1])) v = Math.max(v, p[4] / p[5]);
            if (idle > 2 && x == 6 && y == 11) v = (float) (.15 + .15 * Math.sin(time * 4));        // waiting for a shake
            return v;
        }
    }
}
