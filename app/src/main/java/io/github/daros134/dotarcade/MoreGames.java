package io.github.daros134.dotarcade;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Second set of games. Plain Java, no Android dependencies. */
final class MoreGames {
    private static final int N = Toy.N;

    private MoreGames() {}

    /** Flutter: briefly tilt the top away from you to flap. Fly through the gaps. */
    static final class Flutter extends Games.Game {
        static final int X = 3;
        float y, vy;
        final List<float[]> pipes = new ArrayList<>();          // {x, top row of the gap, height, passed}
        private boolean armed;

        @Override String[] icon() { return new String[]{".#...#.", ".#...#.", ".....#.", "#......", ".......", ".#.....", ".#...#.", ".#...#."}; }
        @Override void begin() { y = 6; vy = 0; armed = true; pipes.clear(); add(13); }

        private void add(float x) {
            int gap = score < 10 ? 4 : 3;
            pipes.add(new float[]{x, 2 + rnd.nextInt(10 - gap), gap, 0});
        }

        @Override void play(float dt) {
            if (armed && ty < -.45f) { vy = -7.2f; armed = false; onBuzz.accept(Games.Buzz.TICK); }
            if (ty > -.2f) armed = true;
            vy = Math.min(9, vy + 20 * dt);
            y += vy * dt;
            if (y < 1) { y = 1; vy = 0; }
            if (y > 11.5f) { over(); return; }
            float speed = Math.min(6, 3.2f + score * .12f);
            for (Iterator<float[]> it = pipes.iterator(); it.hasNext(); ) {
                float[] p = it.next();
                p[0] -= speed * dt;
                if (Math.round(p[0]) == X && !inGap(p, Math.round(y))) { over(); return; }
                if (p[3] == 0 && p[0] < X - .5f) { p[3] = 1; point(Games.Buzz.POINT); }
                if (p[0] < -1) it.remove();
            }
            if (pipes.isEmpty() || pipes.get(pipes.size() - 1)[0] < 13 - 6) add(13);
        }

        static boolean inGap(float[] p, int row) { return row >= p[1] && row < p[1] + p[2]; }

        @Override float scene(int x, int py) {
            if (x == X && py == Math.round(y)) return 1;
            for (float[] p : pipes) if (x == Math.round(p[0]) && !inGap(p, py)) return .35f;
            return 0;
        }
    }

    /** Tunnel: the corridor flows down, narrows and speeds up; stay in the middle. */
    static final class Tunnel extends Games.Game {
        static final int ROW = 10;
        final int[] left = new int[N], width = new int[N];      // open cells of every row
        float x;
        private float acc;
        private int rows, bend, straight;

        float speed() { return Math.min(13, 5 + score * .09f); }                  // rows per second
        float center(int row) { return left[row] + (width[row] - 1) / 2f; }

        @Override String[] icon() { return new String[]{"++...++", "+...+++", "++...++", "+++...+", "++...++", "+..#.++", "++...++"}; }

        @Override void begin() {
            x = 6;
            acc = 0;
            rows = bend = straight = 0;
            java.util.Arrays.fill(left, 3);
            java.util.Arrays.fill(width, 7);
        }

        @Override void play(float dt) {
            x = follow(x, 5, dt);
            acc += speed() * dt;
            for (; acc >= 1; acc--) {
                System.arraycopy(left, 0, left, 1, N - 1);
                System.arraycopy(width, 0, width, 1, N - 1);
                width[0] = score < 20 ? 7 : score < 50 ? 6 : 5;                   // never tighter than 5
                if (--straight < 0) {                                             // a new bend every few rows
                    straight = 2 + rnd.nextInt(4);
                    bend = rnd.nextInt(3) - 1;
                    if (rnd.nextInt(3) == 0) bend = (int) Math.signum(6 - center(1));    // gently pulls towards the centre
                }
                int l = left[1] + (width[0] < width[1] ? rnd.nextInt(2) : bend);  // narrows on one side at a time
                left[0] = Math.max(1, Math.min(12 - width[0], l));
                if (left[0] != l) bend = -bend;
                if (++rows % 4 == 0 && ++score % 10 == 0) onBuzz.accept(Games.Buzz.POINT);   // one point every 4 rows
            }
            if (wall(Math.round(x), ROW)) over();
        }

        @Override float scene(int px, int py) {
            if (py == ROW && px == Math.round(x)) return 1;
            return wall(px, py) ? .3f : 0;
        }

        private boolean wall(int px, int row) { return px < left[row] || px >= left[row] + width[row]; }
    }

    /** Echo: memorise the arrows and repeat them by tilting. */
    static final class Echo extends Games.Game {
        static final String[] ARROW = {"...#...", "..###..", ".#.#.#.", "#..#..#", "...#...", "...#...", "...#..."};
        static final float ON = .55f, OFF = .2f, TIMEOUT = 6;
        static final float TILT = .55f, REST = .3f, HOLD = .1f, SETTLE = .1f;   // a move must last, and so must the return
        final List<Integer> seq = new ArrayList<>();            // 0 up, 1 right, 2 down, 3 left
        boolean input;
        int index;
        float t;
        boolean armed;
        private int flashDir = -1, held = -1;
        private float flash, holding, resting;

        @Override String[] icon() { return ARROW; }
        @Override boolean steadyTilt() { return true; }
        @Override void begin() { seq.clear(); seq.add(rnd.nextInt(4)); show(.6f); }

        private void show(float pause) { input = false; index = 0; t = -pause; }

        @Override void play(float dt) {
            t += dt;
            flash = Math.max(0, flash - dt);
            if (!input) {
                if (t >= ON + OFF) { t -= ON + OFF; index++; }
                if (index >= seq.size()) { input = true; index = 0; t = 0; disarm(); }
                return;
            }
            if (t > TIMEOUT) { over(); return; }
            float ax = Math.abs(rawX), ay = Math.abs(rawY), m = Math.max(ax, ay);
            if (!armed) {                                       // swinging through the middle doesn't count as a return
                resting = m < REST ? resting + dt : 0;
                armed = resting > SETTLE;
                return;
            }
            int dir = m < TILT || Math.min(ax, ay) > .75f * m ? -1 : ax > ay ? (rawX > 0 ? 1 : 3) : (rawY > 0 ? 2 : 0);
            holding = dir >= 0 && dir == held ? holding + dt : 0;                 // diagonal tilts wait until they are clear
            held = dir;
            if (dir < 0 || holding < HOLD - dt / 2) return;
            disarm();
            flashDir = dir;
            flash = .3f;
            t = 0;
            if (dir != seq.get(index)) { over(); return; }
            onBuzz.accept(Games.Buzz.TICK);
            if (++index == seq.size()) {
                point(Games.Buzz.POINT);
                seq.add(rnd.nextInt(4));
                show(.9f);
            }
        }

        private void disarm() { armed = false; held = -1; holding = resting = 0; }

        static float arrow(int dir, int x, int y) {
            int ax = x - 3, ay = y - 3, cx, cy;                 // rotates the "up" arrow pattern
            switch (dir) {
                case 1: cx = ay; cy = 6 - ax; break;
                case 2: cx = 6 - ax; cy = 6 - ay; break;
                case 3: cx = 6 - ay; cy = ax; break;
                default: cx = ax; cy = ay;
            }
            return cx < 0 || cy < 0 || cx > 6 || cy > 6 ? 0 : ARROW[cy].charAt(cx) == '#' ? 1 : 0;
        }

        @Override float scene(int x, int y) {
            if (!input) return t >= 0 && t < ON && index < seq.size() ? arrow(seq.get(index), x, y) : 0;
            if (flash > 0) return .6f * arrow(flashDir, x, y);
            float v = x == 6 && y == 6 ? (float) (.5 + .4 * Math.sin(clock * 8)) : 0;     // your turn
            if (y == 12 && x >= 4 && x <= 8 && x - 4 < seq.size() - index) v = .2f;
            return v;
        }
    }

    /** Safe: turn the phone like a dial; the right digit gives a stronger click. Hold it for 1 s. */
    static final class Safe extends Games.Game {
        static final double STEP = 2 * Math.PI / 10;
        double dial;
        final int[] code = new int[3];
        int solved, digit;
        float hold, left, limit;

        @Override String[] icon() { return new String[]{"..###..", ".#...#.", "#..#..#", "#..##.#", "#.....#", ".#...#.", "..###.."}; }
        @Override void begin() { dial = 0; digit = 0; fresh(); }

        private void fresh() {
            for (int i = 0; i < 3; i++) do code[i] = rnd.nextInt(10); while (code[i] == (i == 0 ? digit : code[i - 1]));
            solved = 0;
            hold = 0;
            left = limit = Math.max(20, 45 - 3 * score);
        }

        @Override void play(float dt) {
            dial += spin * dt;
            int d = Math.floorMod((int) Math.round(dial / STEP), 10);
            if (d != digit) {
                digit = d;
                hold = 0;
                onBuzz.accept(d == code[solved] ? Games.Buzz.POINT : Games.Buzz.TICK);
            }
            if (digit == code[solved] && (hold += dt) >= 1) {
                hold = 0;
                onBuzz.accept(Games.Buzz.GO);
                if (++solved == 3) { point(Games.Buzz.RECORD); fresh(); }
            }
            if ((left -= dt) <= 0) over();
        }

        @Override float scene(int x, int y) {
            double r = Math.hypot(x - 6, y - 6);
            float v = number(digit, x, y) * (digit == code[solved] ? 1 : .88f);     // the hint is mostly in the vibration
            if (y == 10 && x >= 5 && x <= 7 && x - 5 < solved) v = .55f;
            if (r > 5.2) {
                double a = Math.atan2(y - 6, x - 6), p = dial - Math.PI / 2;
                double d = Math.abs(Math.IEEEremainder(a - p, 2 * Math.PI));
                if (d < .3) return 1;
                double k = Math.abs(Math.IEEEremainder(a + Math.PI / 2, STEP));
                if (k < .16 && Math.floorMod((int) Math.round((a + Math.PI / 2) / STEP), 10) < 10 * left / limit) v = .22f;
            }
            return v;
        }
    }

    /** Hoops: tilt to aim, shake to shoot. Three misses end the game. */
    static final class Hoops extends Games.Game {
        static final float SHOT_CLOCK = 5;                      // after this many seconds the ball shoots by itself
        float hoop, dir, aim, bx, by, swish, waiting;
        boolean flying, judged;
        int lives;
        private final ArrayDeque<Float> history = new ArrayDeque<>();

        @Override String[] icon() { return new String[]{"..#.#..", "..###..", ".......", "...#...", ".......", ".......", "...#..."}; }
        @Override void begin() { hoop = 6; dir = 1; aim = 6; lives = 3; flying = false; swish = 0; waiting = 0; history.clear(); }

        @Override void play(float dt) {
            aim = follow(aim, 4.5f, dt);
            history.addLast(aim);
            if (history.size() > 7) history.removeFirst();     // where you aimed before the shake
            float speed = Math.min(6, 2.2f + score * .15f);
            hoop += dir * speed * dt;
            if (hoop > 10) { hoop = 10; dir = -1; }
            if (hoop < 2) { hoop = 2; dir = 1; }
            swish = Math.max(0, swish - dt * 2.5f);
            waiting = flying ? 0 : waiting + dt;
            if ((shook || waiting > SHOT_CLOCK) && !flying) {
                flying = true;
                judged = false;
                bx = Math.round(history.peekFirst());
                by = 10;
                onBuzz.accept(Games.Buzz.TICK);
            }
            if (!flying) return;
            by -= 13 * dt;
            if (!judged && by <= 2.5f) {
                judged = true;
                if (Math.abs(bx - Math.round(hoop)) <= 1) { swish = 1; point(Games.Buzz.POINT); }
                else if (--lives == 0) { over(); return; }
                else onBuzz.accept(Games.Buzz.LOSS);
            }
            if (by < -1) flying = false;
        }

        @Override float scene(int x, int y) {
            int h = Math.round(hoop);
            float v = 0;
            if (y == 2 && Math.abs(x - h) == 1) v = .6f;
            if (y == 3 && Math.abs(x - h) <= 1) v = .25f + .75f * swish;
            if (y == 12 && x % 2 == 0 && x >= 4 && (x - 4) / 2 < lives) v = .2f;
            if (flying && x == Math.round(bx) && y == Math.round(by)) return 1;
            if (y == 11 && x == Math.round(aim))                // blinks when the shot clock runs out
                return flying ? .3f : waiting > SHOT_CLOCK - 1.5f && (int) (clock * 8) % 2 == 0 ? .4f : 1;
            return v;
        }
    }

    /** Paint: light every LED before time runs out, and don't get caught. */
    static final class Paint extends Games.Game {
        final boolean[] lit = new boolean[N * N];
        final List<float[]> enemies = new ArrayList<>();        // {x, y, vx, vy}
        float x, y, vx, vy, left, start;
        int level, remaining;

        @Override String[] icon() { return new String[]{"+++++..", "++++...", "+++#...", "++.....", ".....+.", "....+.+", ".....+."}; }
        @Override void begin() { level = 0; x = y = 6; fresh(); }

        private void fresh() {
            java.util.Arrays.fill(lit, false);
            remaining = 0;
            for (int i = 0; i < N * N; i++) if (Toy.isLed(i % N, i / N)) remaining++;
            enemies.clear();
            for (int i = 0; i <= level; i++) {
                double a = rnd.nextDouble() * 2 * Math.PI, sp = 3 + level * .4;
                float ex = x > 6 ? 2.5f : 9.5f, ey = 3 + rnd.nextInt(7);
                enemies.add(new float[]{ex, ey, (float) (Math.cos(a) * sp), (float) (Math.sin(a) * sp)});
            }
            left = 45;
            start = clock;
        }

        @Override void play(float dt) {
            float k = Math.min(1, dt * 9);
            vx += (tx * 10 - vx) * k;
            vy += (ty * 10 - vy) * k;
            float nx = x + vx * dt, ny = y + vy * dt;            // move only where there are LEDs
            if (Toy.isLed(Math.round(nx), Math.round(ny))) { x = nx; y = ny; }
            else if (Toy.isLed(Math.round(nx), Math.round(y))) x = nx;
            else if (Toy.isLed(Math.round(x), Math.round(ny))) y = ny;
            int c = Math.round(y) * N + Math.round(x);
            if (!lit[c]) {
                lit[c] = true;
                score++;
                if (--remaining == 0) { level++; onBuzz.accept(Games.Buzz.RECORD); fresh(); return; }
                if (remaining % 10 == 0) onBuzz.accept(Games.Buzz.TICK);
            }
            for (float[] e : enemies) {
                e[0] += e[2] * dt;
                e[1] += e[3] * dt;
                double dx = e[0] - 6, dy = e[1] - 6, d = Math.hypot(dx, dy);
                if (d > 5.4) {
                    double ux = dx / d, uy = dy / d, vn = e[2] * ux + e[3] * uy;
                    if (vn > 0) { e[2] -= 2 * vn * ux; e[3] -= 2 * vn * uy; }
                    e[0] = (float) (6 + ux * 5.4);
                    e[1] = (float) (6 + uy * 5.4);
                }
                if (clock - start > 1 && Math.hypot(e[0] - x, e[1] - y) < 1) { over(); return; }
            }
            if ((left -= dt) <= 0) over();
        }

        @Override float scene(int px, int py) {
            float v = lit[py * N + px] ? .28f : left < 8 && (int) (clock * 4) % 2 == 0 ? .06f : 0;
            v = Math.max(v, Toy.dot(px, py, x, y, .75));
            for (float[] e : enemies) {
                int dx = Math.abs(px - Math.round(e[0])), dy = Math.abs(py - Math.round(e[1]));
                if (dx == dy && dx <= 1) v = Math.max(v, (int) (clock * 8) % 2 == 0 ? .55f : .3f);
            }
            return v;
        }
    }
}
