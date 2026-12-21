package io.github.daros134.dotarcade;

import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Records demo runs of the games: about 10 s of a bot playing, without the countdown and the score screen.
 * Output: <dir>/<game>.bin, consecutive 13x13 frames, 169 bytes and 40 ms each.
 * Run by record_demos.sh.
 */
public class DemoRecorder {
    static final float DT = Toy.STEP_MS / 1000f;
    static final float PLAY_S = 10;
    static boolean flip;
    static int shots;

    /** Sets gravity for a tilt of tx, ty (-1..1) with the phone held upright. */
    static void tilt(Toy.State s, double tx, double ty) {
        double a = Math.max(-1, Math.min(1, tx)) * .35, b = Math.max(-1, Math.min(1, ty)) * .35, c = Math.sqrt(Math.max(0, 1 - a * a - b * b));
        s.gx = (float) (9.81 * a);
        s.gy = (float) (9.81 * c);
        s.gz = (float) (-9.81 * b);
    }

    /** The bot's move for a game: {tx, ty}; Safe and Hoops also set rotation and shakes. */
    static double[] bot(Games.Game g, Toy.State s) {
        s.spin = 0;
        if (g instanceof Games.Meteors m) {
            double bx = m.ship, bs = -1e9;
            for (int c = 1; c <= 11; c++) {
                double sc = -Math.abs(c - m.ship) * .1 - Math.abs(c - 6) * .02;
                for (float[] r : m.rocks) if (r[1] < 10.6 && Math.abs(r[0] - c) <= 1) sc -= 20 + r[1];
                if (sc > bs) { bs = sc; bx = c; }
            }
            return new double[]{(bx - 6) / 5, 0};
        }
        if (g instanceof Games.Catcher m) {
            float[] b = null;
            for (float[] i : m.items) if (i[2] == 0 && i[1] < 10.5 && (b == null || i[1] > b[1])) b = i;
            double t = b == null ? 6 : b[0];
            for (float[] i : m.items) if (i[2] > 0 && i[1] > 7 && i[1] < 10.7 && Math.abs(i[0] - t) <= 1) t = i[0] + (t >= i[0] ? 2 : -2);
            return new double[]{(t - 6) / 5, 0};
        }
        if (g instanceof Games.Snake m) {
            int h = m.body.peekFirst(), dx = m.food % 13 - h % 13, dy = m.food / 13 - h / 13;
            double[][] o = Math.abs(dx) >= Math.abs(dy)
                    ? new double[][]{{Math.signum(dx), 0}, {0, dy >= 0 ? 1 : -1}, {0, dy >= 0 ? -1 : 1}, {dx >= 0 ? -1 : 1, 0}}
                    : new double[][]{{0, Math.signum(dy)}, {dx >= 0 ? 1 : -1, 0}, {dx >= 0 ? -1 : 1, 0}, {0, dy >= 0 ? -1 : 1}};
            for (double[] d : o) {
                int x = h % 13 + (int) d[0], y = h / 13 + (int) d[1];
                if (d[0] == -m.dx && d[1] == -m.dy) continue;
                if (!m.body.contains(y * 13 + x)) return d;
            }
            return o[0];
        }
        if (g instanceof Games.Maze m) {
            int[] from = new int[169];
            Arrays.fill(from, -1);
            ArrayDeque<Integer> q = new ArrayDeque<>();
            q.add(m.exit);
            from[m.exit] = m.exit;
            while (!q.isEmpty()) {
                int c = q.poll();
                for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int x = c % 13 + d[0], y = c / 13 + d[1];
                    if (Toy.isLed(x, y) && m.open[y * 13 + x] && from[y * 13 + x] < 0) { from[y * 13 + x] = c; q.add(y * 13 + x); }
                }
            }
            int c = m.py * 13 + m.px, t = from[c];
            return new double[]{t % 13 - c % 13, t / 13 - c / 13};
        }
        if (g instanceof Games.Chase m) {
            double dx = m.food % 13 - m.x, dy = m.food / 13 - m.y, l = Math.hypot(dx, dy);
            dx /= l; dy /= l;
            for (float[] h : m.hunters) {
                double ax = m.x - h[0], ay = m.y - h[1], d = Math.hypot(ax, ay);
                if (d < 3.5) { double k = (3.5 - d) * 1.1; dx += ax / d * k - ay / d * k * .6; dy += ay / d * k + ax / d * k * .6; }
            }
            return new double[]{dx, dy};
        }
        if (g instanceof Games.Bricks b) return new double[]{(b.x - 6) / 3.6, 0};
        if (g instanceof MoreGames.Flutter f) {
            float[] p = null;
            for (float[] q : f.pipes) if (q[0] >= MoreGames.Flutter.X - .4 && (p == null || q[0] < p[0])) p = q;
            double target = p == null ? 6 : p[1] + (p[2] - 1) / 2.0 + .2;
            flip = !flip;
            return new double[]{0, f.y > target + .3 && f.vy > -1 && flip ? -1 : 0};
        }
        if (g instanceof MoreGames.Tunnel t) return new double[]{(t.center(MoreGames.Tunnel.ROW - 1) - 6) / 5.0, 0};
        if (g instanceof MoreGames.Echo m) {
            if (!m.input || !m.armed) return new double[]{0, 0};
            int d = m.seq.get(m.index);
            return d == 0 ? new double[]{0, -1} : d == 1 ? new double[]{1, 0} : d == 2 ? new double[]{0, 1} : new double[]{-1, 0};
        }
        if (g instanceof MoreGames.Safe f) {
            double diff = Math.IEEEremainder(f.code[f.solved] * MoreGames.Safe.STEP - f.dial, 2 * Math.PI);
            s.spin = (float) Math.max(-4, Math.min(4, diff * 5));
            return new double[]{0, 0};
        }
        if (g instanceof MoreGames.Hoops h) {
            float pred = h.hoop + h.dir * Math.min(6, 2.2f + h.score * .15f) * .6f;
            if (pred > 10) pred = 20 - pred;
            if (pred < 2) pred = 4 - pred;
            if (!h.flying && Math.abs(h.aim - pred) < .4 && shots++ % 3 == 0) s.shakes++;
            return new double[]{(pred - 6) / 4.5, 0};
        }
        MoreGames.Paint p = (MoreGames.Paint) g;
        int best = -1;
        double bd = 1e9;
        for (int i = 0; i < 169; i++)
            if (Toy.isLed(i % 13, i / 13) && !p.lit[i]) { double d = Math.hypot(i % 13 - p.x, i / 13 - p.y); if (d < bd) { bd = d; best = i; } }
        double dx = best % 13 - p.x, dy = best / 13 - p.y, l = Math.max(.3, Math.hypot(dx, dy));
        dx /= l; dy /= l;
        for (float[] e : p.enemies) {
            double ax = p.x - e[0], ay = p.y - e[1], d = Math.hypot(ax, ay);
            if (d < 2.6) { dx += ax / d * 2; dy += ay / d * 2; }
        }
        return new double[]{dx, dy};
    }

    /** One recording; null if the bot lost before the end of the demo. */
    static List<int[]> record(String id, long seed) {
        Games.Game g = (Games.Game) Toy.create(id);
        g.rnd.setSeed(seed);
        Toy.State s = new Toy.State();
        tilt(s, 0, 0);
        g.step(DT, s);
        s.shakes++;
        List<int[]> out = new ArrayList<>();
        while (g.phase != Games.Game.Phase.PLAY) g.step(DT, s);
        for (int i = 0; i < PLAY_S / DT; i++) {
            double[] t = bot(g, s);
            tilt(s, t[0], t[1]);
            g.step(DT, s);
            if (g.phase != Games.Game.Phase.PLAY) return null;
            out.add(g.frame(100));
        }
        return out;
    }

    public static void main(String[] args) throws IOException {
        String dir = args[0];
        for (String game : Games.IDS) {
            List<int[]> best = null;
            int bestScore = -1;
            for (long seed = 1; seed <= 30; seed++) {           // the liveliest successful run: most LEDs lit
                List<int[]> rec = record(game, seed);
                if (rec == null) continue;
                int lit = 0;
                for (int[] f : rec) for (int v : f) if (v > 0) lit++;
                if (lit > bestScore) { bestScore = lit; best = rec; }
            }
            if (best == null) throw new IllegalStateException("The bot did not survive the demo: " + game);
            try (FileOutputStream o = new FileOutputStream(dir + "/" + game + ".bin")) {
                for (int[] f : best) for (int v : f) o.write(v);
            }
            System.out.printf("%-12s %d frames (%.1f s)%n", game, best.size(), best.size() * DT);
        }
    }
}
