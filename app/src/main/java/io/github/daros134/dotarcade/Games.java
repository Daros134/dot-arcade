package io.github.daros134.dotarcade;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.function.IntConsumer;

/** Tilt-controlled games. Plain Java, no Android dependencies. */
final class Games {
    static final String[] IDS = {"meteors", "catcher", "snake", "maze", "chase", "bricks",
            "flutter", "tunnel", "echo", "safe", "hoops", "paint"};

    /** Events signalled by vibration: minor, point, start, life lost, game over, game over with a new record. */
    enum Buzz { TICK, POINT, GO, LOSS, OVER, RECORD }

    private Games() {}

    static Toy create(String id) {
        switch (id) {
            case "meteors": return new Meteors();
            case "catcher": return new Catcher();
            case "snake": return new Snake();
            case "maze": return new Maze();
            case "chase": return new Chase();
            case "bricks": return new Bricks();
            case "flutter": return new MoreGames.Flutter();
            case "tunnel": return new MoreGames.Tunnel();
            case "echo": return new MoreGames.Echo();
            case "safe": return new MoreGames.Safe();
            case "hoops": return new MoreGames.Hoops();
            case "paint": return new MoreGames.Paint();
            default: return null;
        }
    }

    private static final String[] DIGITS = {
            "#### ## ## ####", " # ##  #  # ###", "###  #####  ###", "###  ####  ####", "# ## ####  #  #",
            "####  ###  ####", "####  #### ####", "###  #  #  #  #", "#### ##### ####", "#### ####  ####"};

    /** Game flow: waits for a shake, counts down, runs, shows the score and waits again. */
    abstract static class Game extends Toy {
        enum Phase { WAIT, COUNT, PLAY, OVER }
        private static final float COUNT_S = .6f, FULL_TILT = .35f;    // full deflection at about 20 degrees

        Phase phase = Phase.WAIT;
        IntConsumer onScore = s -> {};
        int best, score;
        boolean record;
        float clock, tx, ty;                                    // tx, ty: tilt -1..1 (right, down)
        float rawX, rawY;                                       // the same, not limited to -1..1
        float spin;                                             // phone rotation (rad/s, clockwise)
        boolean shook;                                          // shaken during this frame
        private int seen = -1;
        private final double[] n = {0, 1, 0}, e1 = new double[3], e2 = new double[3];

        abstract void begin();
        abstract void play(float dt);
        abstract float scene(int x, int y);
        abstract String[] icon();

        final void over() {
            record = score > best;
            if (record) best = score;
            phase = Phase.OVER;
            clock = 0;
            onScore.accept(score);
            onBuzz.accept(record ? Buzz.RECORD : Buzz.OVER);
        }

        final void point(Buzz b) {
            score++;
            onBuzz.accept(b);
        }

        /** True if the game needs tilt free of hand movement (gravity sensor) more than a lively response. */
        boolean steadyTilt() { return false; }

        private double[] down(State s) {
            double x = s.gx, y = s.gy, z = s.gz;
            if (steadyTilt() && (s.ux != 0 || s.uy != 0 || s.uz != 0)) { x = s.ux; y = s.uy; z = s.uz; }
            double l = Math.max(1e-3, Math.sqrt(x * x + y * y + z * z));
            return new double[]{x / l, y / l, z / l};
        }

        /** Stores the way the phone is held now as the neutral position. */
        private void calibrate(State s) {
            System.arraycopy(down(s), 0, n, 0, 3);
            double l = Math.sqrt(1 - n[0] * n[0]);
            if (l < .3) { e1[0] = 0; e1[1] = -Math.signum(n[0]); e1[2] = 0; }   // phone held sideways
            else { e1[0] = l; e1[1] = -n[0] * n[1] / l; e1[2] = -n[0] * n[2] / l; }
            e2[0] = n[1] * e1[2] - n[2] * e1[1];
            e2[1] = n[2] * e1[0] - n[0] * e1[2];
            e2[2] = n[0] * e1[1] - n[1] * e1[0];
        }

        @Override final void step(float dt, State s) {
            boolean shaken = seen >= 0 && seen != s.shakes;
            seen = s.shakes;
            clock += dt;
            switch (phase) {
                case WAIT:
                    if (shaken) count();
                    break;
                case COUNT:
                    if (clock < 3 * COUNT_S) {
                        if ((int) (clock / COUNT_S) != (int) ((clock - dt) / COUNT_S)) onBuzz.accept(Buzz.TICK);
                        break;
                    }
                    calibrate(s);
                    score = 0;
                    record = false;
                    begin();
                    phase = Phase.PLAY;
                    clock = 0;
                    onBuzz.accept(Buzz.GO);
                    break;
                case PLAY:
                    double[] d = down(s);
                    rawX = axis(d, e1);
                    rawY = axis(d, e2);
                    tx = Math.max(-1, Math.min(1, rawX));
                    ty = Math.max(-1, Math.min(1, rawY));
                    spin = s.spin;
                    shook = shaken;
                    play(dt);
                    break;
                default:
                    if (shaken && clock > 1.2f) count();
            }
        }

        private void count() {
            phase = Phase.COUNT;
            clock = 0;
            onBuzz.accept(Buzz.TICK);
        }

        private static float axis(double[] d, double[] e) {
            return (float) ((d[0] * e[0] + d[1] * e[1] + d[2] * e[2]) / FULL_TILT);
        }

        @Override final float at(int x, int y) {
            double r = Math.hypot(x - 6, y - 6);
            switch (phase) {
                case WAIT: {                                    // game icon; it shivers now and then: "shake me"
                    float t = clock % 2.4f;
                    int dx = t < .6f ? (int) Math.round(Math.sin(t * 30)) : 0;
                    String[] ic = icon();
                    int row = y - (N - ic.length) / 2, col = x - dx - (N - ic[0].length()) / 2;
                    if (row < 0 || row >= ic.length || col < 0 || col >= ic[0].length()) return 0;
                    char c = ic[row].charAt(col);
                    return c == '#' ? 1 : c == '+' ? .5f : c == '-' ? .22f : 0;
                }
                case COUNT: {
                    int k = Math.min(2, (int) (clock / COUNT_S));
                    float part = clock / COUNT_S - k;
                    return Math.max(number(3 - k, x, y), .4f * clamp(1 - Math.abs(r - 6.2 * (1 - part) - 2)));
                }
                case PLAY: return scene(x, y);
                default:
                    if (clock < .7f) return (int) (clock * 14) % 2 == 0 ? scene(x, y) : 0;
                    float v = number(score, x, y);
                    if (record && r > 5.2)                      // new record: running lights
                        v = Math.max(v, .5f + .5f * (float) Math.sin(Math.atan2(y - 6, x - 6) * 4 - clock * 9));
                    return v;
            }
        }

        static float number(int value, int x, int y) {
            String s = Integer.toString(Math.min(999, value));
            int left = 6 - (s.length() * 4 - 1) / 2, col = x - left, row = y - 4;
            if (row < 0 || row > 4 || col < 0 || col % 4 == 3 || col / 4 >= s.length()) return 0;
            return DIGITS[s.charAt(col / 4) - '0'].charAt(row * 3 + col % 4) == '#' ? 1 : 0;
        }

        float follow(float x, float range, float dt) { return x + (6 + range * tx - x) * Math.min(1, dt * 14); }
    }

    /** Dodge falling meteors; one point for each that flies past. */
    static final class Meteors extends Game {
        float ship;
        final List<float[]> rocks = new ArrayList<>();          // {x, y}
        private float spawn;

        @Override String[] icon() { return new String[]{"-......", "+...-..", "#...+..", "....#..", ".......", "...#...", "..###.."}; }
        @Override void begin() { ship = 6; rocks.clear(); spawn = .3f; }

        @Override void play(float dt) {
            ship = follow(ship, 5, dt);
            float speed = Math.min(13, 5 + score * .16f);
            if ((spawn -= dt) <= 0) {
                spawn = Math.max(.28f, .85f - score * .013f);
                // every third one heads straight for the ship, so you can't stand still
                int x = rnd.nextInt(3) == 0 ? Math.round(ship) : 1 + rnd.nextInt(11);
                rocks.add(new float[]{x, -1});
            }
            for (Iterator<float[]> it = rocks.iterator(); it.hasNext(); ) {
                float[] r = it.next();
                r[1] += speed * dt;
                int dx = Math.abs(Math.round(r[0]) - Math.round(ship)), y = Math.round(r[1]);
                if ((y == 10 && dx <= 1) || (y == 9 && dx == 0)) { over(); return; }
                if (r[1] > 12.5f) { it.remove(); point(Buzz.TICK); }
            }
        }

        @Override float scene(int x, int y) {
            int dx = Math.abs(x - Math.round(ship));
            float v = (y == 10 && dx <= 1) || (y == 9 && dx == 0) ? 1 : 0;
            for (float[] r : rocks) if (x == Math.round(r[0])) {
                int d = Math.round(r[1]) - y;
                v = Math.max(v, d == 0 ? .8f : d == 1 ? .3f : d == 2 ? .1f : 0);
            }
            return v;
        }
    }

    /** Catch single dots in the basket, avoid blinking crosses; three missed dots end the game. */
    static final class Catcher extends Game {
        static final int FULL_TEMPO_AT = 40;                    // from this score on, the game runs a full 50% faster
        float basket, flash;
        int lives;
        final List<float[]> items = new ArrayList<>();          // {x, y, bomb}
        private float spawn;

        @Override String[] icon() { return new String[]{"...#...", ".......", ".#.....", ".......", ".....#.", ".......", "..#.#..", "..###.."}; }
        @Override void begin() { basket = 6; lives = 3; flash = 0; items.clear(); spawn = .2f; }

        /** Extra speed-up of the whole game: 1.0 to 1.5 as the score grows. */
        float tempo() { return 1 + .5f * Math.min(1f, score / (float) FULL_TEMPO_AT); }

        @Override void play(float realDt) {
            basket = follow(basket, 5, realDt);                 // the basket always reacts at the same speed
            flash = Math.max(0, flash - realDt * 3);
            float dt = realDt * tempo();
            float speed = Math.min(9, 3.6f + score * .12f);
            if ((spawn -= dt) <= 0) {
                spawn = Math.max(.6f, 1.35f - score * .02f);
                items.add(new float[]{2 + rnd.nextInt(9), -1, score > 2 && rnd.nextInt(10) < 3 ? 1 : 0});
            }
            for (Iterator<float[]> it = items.iterator(); it.hasNext(); ) {
                float[] i = it.next();
                i[1] += speed * dt;
                boolean bomb = i[2] > 0;
                if (i[1] >= 9 && i[1] < 10.6f && Math.abs(i[0] - Math.round(basket)) <= 1) {
                    if (bomb) { over(); return; }
                    point(Buzz.POINT);
                    it.remove();
                } else if (i[1] > 12.5f) {
                    it.remove();
                    if (!bomb) { flash = 1; if (--lives == 0) { over(); return; } onBuzz.accept(Buzz.LOSS); }
                }
            }
        }

        @Override float scene(int x, int y) {
            int dx = Math.abs(x - Math.round(basket));
            float v = (y == 10 && dx <= 1) || (y == 9 && dx == 1) ? .6f : 0;
            if (y == 12 && Math.abs(x - 6) <= 2 && (x - 4) / 2 < lives && x % 2 == 0) v = .25f;      // lives
            if (flash > 0 && y >= 11) v = Math.max(v, flash * .7f);
            for (float[] i : items) {
                int d = Math.abs(x - Math.round(i[0])) + Math.abs(y - Math.round(i[1]));
                if (i[2] > 0) { if (d <= 1) v = Math.max(v, (int) (clock * 10) % 2 == 0 ? .45f : .12f); }
                else if (d == 0) v = 1;
            }
            return v;
        }
    }

    /** Snake: tilt picks the direction, edges wrap around, don't run into yourself. */
    static final class Snake extends Game {
        final ArrayDeque<Integer> body = new ArrayDeque<>();    // head first
        int dx, dy, food;
        private int lastDx, lastDy;
        private float wait;

        @Override String[] icon() { return new String[]{".......", "-+++...", "...+...", "...+++#", ".......", "......."}; }

        @Override void begin() {
            body.clear();
            for (int x = 6; x >= 4; x--) body.add(6 * N + x);
            dx = lastDx = 1;
            dy = lastDy = 0;
            wait = .5f;
            place();
        }

        private void place() {
            do food = rnd.nextInt(N * N); while (!isLed(food % N, food / N) || body.contains(food));
        }

        @Override void play(float dt) {
            if (Math.max(Math.abs(tx), Math.abs(ty)) > .45f) {
                int nx = Math.abs(tx) > Math.abs(ty) ? (int) Math.signum(tx) : 0, ny = nx == 0 ? (int) Math.signum(ty) : 0;
                if (nx != -lastDx || ny != -lastDy) { dx = nx; dy = ny; }
            }
            if ((wait -= dt) > 0) return;
            wait = Math.max(.17f, .36f - score * .008f);
            lastDx = dx;
            lastDy = dy;
            int x = body.peekFirst() % N + dx, y = body.peekFirst() / N + dy;
            if (!isLed(x, y)) do { x -= dx; y -= dy; } while (isLed(x - dx, y - dy));                 // the opposite side
            int head = y * N + x;
            boolean eat = head == food;
            if (!eat) body.pollLast();
            if (body.contains(head)) { body.addFirst(head); over(); return; }
            body.addFirst(head);
            if (eat) { point(Buzz.POINT); place(); }
        }

        @Override float scene(int x, int y) {
            int c = y * N + x, i = 0;
            for (int b : body) {
                if (b == c) return i == 0 ? 1 : Math.max(.18f, .5f - .025f * i);
                i++;
            }
            return c == food ? (float) (.65 + .35 * Math.sin(clock * 10)) : 0;
        }
    }

    /** Maze: reach the blinking exit; 45 s to start with and a 5 s bonus for each maze solved. */
    static final class Maze extends Game {
        final boolean[] open = new boolean[N * N];
        int px, py, exit;
        float left;
        private float wait;

        @Override String[] icon() { return new String[]{"+++++++", "#.+...+", "+.+.+.+", "+.+.+.+", "+...+.+", "+++++.+", "......#"}; }
        @Override void begin() { left = 45; px = py = 6; wait = 0; build(); }

        private void build() {
            Arrays.fill(open, false);
            ArrayDeque<int[]> stack = new ArrayDeque<>();
            stack.push(new int[]{px, py, 0});
            open[py * N + px] = true;
            int far = 0;
            while (!stack.isEmpty()) {                          // depth-first search; the exit is the farthest cell
                int[] c = stack.peek();
                if (c[2] > far) { far = c[2]; exit = c[1] * N + c[0]; }
                int d = rnd.nextInt(4), k = 0;
                for (; k < 4; k++, d = (d + 1) % 4) {
                    int ax = d == 0 ? 1 : d == 1 ? -1 : 0, ay = d == 2 ? 1 : d == 3 ? -1 : 0;
                    int x = c[0] + 2 * ax, y = c[1] + 2 * ay;
                    if (!isLed(x, y) || !isLed(c[0] + ax, c[1] + ay) || open[y * N + x]) continue;
                    open[(c[1] + ay) * N + c[0] + ax] = open[y * N + x] = true;
                    stack.push(new int[]{x, y, c[2] + 1});
                    break;
                }
                if (k == 4) stack.pop();
            }
        }

        private boolean go(int dx, int dy) {
            int x = px + dx, y = py + dy;
            if ((dx == 0 && dy == 0) || !isLed(x, y) || !open[y * N + x]) return false;
            px = x;
            py = y;
            return true;
        }

        @Override void play(float dt) {
            if ((left -= dt) <= 0) { over(); return; }
            if ((wait -= dt) > 0) return;
            int sx = Math.abs(tx) > .3f ? (int) Math.signum(tx) : 0, sy = Math.abs(ty) > .3f ? (int) Math.signum(ty) : 0;
            boolean moved = Math.abs(tx) > Math.abs(ty) ? go(sx, 0) || go(0, sy) : go(0, sy) || go(sx, 0);
            if (moved) wait = .15f;
            if (py * N + px == exit) { point(Buzz.POINT); left += 5; build(); }
        }

        @Override float scene(int x, int y) {
            int c = y * N + x;
            if (x == px && y == py) return 1;
            if (c == exit) return (float) (.55 + .35 * Math.sin(clock * 9));
            if (open[c]) return 0;
            return left < 10 && (int) (clock * 4) % 2 == 0 ? .08f : .2f;    // walls blink when time runs out
        }
    }

    /** Collect dots and run; from 8 points on, two hunters chase you. */
    static final class Chase extends Game {
        float x, y, vx, vy;
        int food;
        final List<float[]> hunters = new ArrayList<>();        // {x, y, vx, vy}

        @Override String[] icon() { return new String[]{"+.+....", ".+.....", "+.+....", ".....#.", "....###", ".#...#.", "......."}; }

        @Override void begin() {
            x = y = 6;
            vx = vy = 0;
            hunters.clear();
            hunters.add(new float[]{6, 0, 0, 0});
            place();
        }

        private void place() {
            int fx, fy;
            do { fx = rnd.nextInt(N); fy = rnd.nextInt(N); } while (Math.hypot(fx - 6, fy - 6) > 5 || Math.hypot(fx - x, fy - y) < 4);
            food = fy * N + fx;
        }

        @Override void play(float dt) {
            float k = Math.min(1, dt * 9);
            vx += (tx * 10 - vx) * k;
            vy += (ty * 10 - vy) * k;
            x += vx * dt;
            y += vy * dt;
            double d = Math.hypot(x - 6, y - 6);
            if (d > 5.3) { x = (float) (6 + (x - 6) / d * 5.3); y = (float) (6 + (y - 6) / d * 5.3); }
            if (Math.hypot(x - food % N, y - food / N) < 1.2) {
                point(Buzz.POINT);
                place();
                if (score == 8) hunters.add(new float[]{x > 6 ? 1 : 11, y > 6 ? 3 : 9, 0, 0});
            }
            float speed = Math.min(6.5f, 2.6f + score * .13f);
            for (float[] h : hunters) {
                double l = Math.max(.01, Math.hypot(x - h[0], y - h[1]));
                float turn = Math.min(1, dt * 2.5f);             // turns with a delay, so it can be tricked
                h[2] += ((x - h[0]) / l * speed - h[2]) * turn;
                h[3] += ((y - h[1]) / l * speed - h[3]) * turn;
                h[0] += h[2] * dt;
                h[1] += h[3] * dt;
                if (clock > 1 && l < 1.1) { over(); return; }
            }
        }

        @Override float scene(int px, int py) {
            float v = dot(px, py, x, y, .8);
            if (py * N + px == food) v = Math.max(v, (float) (.65 + .35 * Math.sin(clock * 10)));
            for (float[] h : hunters) {
                int dx = Math.abs(px - Math.round(h[0])), dy = Math.abs(py - Math.round(h[1]));
                if (dx == dy && dx <= 1) v = Math.max(v, (int) (clock * 8) % 2 == 0 ? .5f : .28f);
            }
            return v;
        }
    }

    /** Bricks: bounce the ball and knock down the wall; three balls. */
    static final class Bricks extends Game {
        final boolean[] wall = new boolean[9];                  // 3 rows of 3 bricks, each 3 wide
        float paddle, x, y, vx, vy, wait;
        int lives, level;

        @Override String[] icon() { return new String[]{"+++---+++", "---+++---", ".........", "......#..", ".........", ".........", "...###..."}; }
        @Override void begin() { lives = 3; level = 0; paddle = 6; Arrays.fill(wall, true); serve(); }

        private void serve() {
            x = paddle;
            y = 9;
            wait = .7f;
            aim(rnd.nextFloat() * 1.2f - .6f);
        }

        private float speed() { return Math.min(13, 7 + level * 1.2f + score * .04f); }
        private void aim(float a) { vx = (float) Math.sin(a) * speed(); vy = (float) -Math.cos(a) * speed(); }

        private int brick(float bx, float by) {
            int cx = Math.round(bx), cy = Math.round(by);
            return cx < 2 || cx > 10 || cy < 1 || cy > 3 ? -1 : (cy - 1) * 3 + (cx - 2) / 3;
        }

        @Override void play(float dt) {
            paddle = follow(paddle, 3.6f, dt);
            if (wait > 0) { wait -= dt; x = paddle; return; }
            for (int i = 0; i < 3; i++) if (!move(dt / 3)) return;
        }

        private boolean move(float dt) {
            float ox = x, oy = y;
            x += vx * dt;
            y += vy * dt;
            int b = brick(x, y);
            if (b >= 0 && wall[b]) {
                wall[b] = false;
                point(Buzz.POINT);
                if (Math.round(oy) != Math.round(y)) vy = -vy; else vx = -vx;
                x = ox;
                y = oy;
                boolean any = false;
                for (boolean w : wall) any |= w;
                if (!any) { level++; Arrays.fill(wall, true); serve(); return false; }
            }
            double dx = x - 6, dy = y - 6, d = Math.hypot(dx, dy);
            if (d > 6 && y < 10) {                              // bounce off the round edge
                double nx = dx / d, ny = dy / d, vn = vx * nx + vy * ny;
                if (vn > 0) { vx -= 2 * vn * nx; vy -= 2 * vn * ny; }
                x = (float) (6 + nx * 6);
                y = (float) (6 + ny * 6);
                if (Math.abs(vy) < .4f * speed()) {             // no dull horizontal flight
                    vy = Math.copySign(.4f * speed(), vy);
                    vx = Math.copySign((float) Math.sqrt(speed() * speed() - vy * vy), vx);
                }
            }
            if (vy > 0 && y >= 10.2f && y < 11.6f && Math.abs(x - paddle) <= 2.1f) {
                y = 10.2f;
                onBuzz.accept(Buzz.TICK);
                aim(Math.max(-1, Math.min(1, (x - paddle) * .5f)) + rnd.nextFloat() * .1f - .05f);
            }
            if (y > 12.6f) {
                if (--lives == 0) over(); else { onBuzz.accept(Buzz.LOSS); serve(); }
                return false;
            }
            return true;
        }

        @Override float scene(int px, int py) {
            int b = brick(px, py);
            float v = b >= 0 && wall[b] ? ((b / 3 + b % 3) % 2 == 0 ? .5f : .22f) : 0;
            if (py == 11 && Math.abs(px - Math.round(paddle)) <= 1) v = .7f;
            if (py == 12 && px % 2 == 0 && px >= 4 && (px - 4) / 2 < lives - 1) v = .2f;             // spare balls
            return px == Math.round(x) && py == Math.round(y) ? 1 : v;
        }
    }
}
