package io.github.daros134.dotarcade;

import android.content.Context;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/** Names, instructions and demo recordings of games and toys. */
final class Catalog {
    private static final Map<String, int[]> TEXTS = new HashMap<>();     // id -> {name, help}

    static {
        put("meteors", R.string.meteors, R.string.meteors_help);
        put("catcher", R.string.catcher, R.string.catcher_help);
        put("snake", R.string.snake, R.string.snake_help);
        put("maze", R.string.maze, R.string.maze_help);
        put("chase", R.string.chase, R.string.chase_help);
        put("bricks", R.string.bricks, R.string.bricks_help);
        put("flutter", R.string.flutter, R.string.flutter_help);
        put("tunnel", R.string.tunnel, R.string.tunnel_help);
        put("echo", R.string.echo, R.string.echo_help);
        put("safe", R.string.safe, R.string.safe_help);
        put("hoops", R.string.hoops, R.string.hoops_help);
        put("paint", R.string.paint, R.string.paint_help);
        put("ball", R.string.ball, R.string.ball_help);
        put("sand", R.string.sand, R.string.sand_help);
        put("water", R.string.water, R.string.water_help);
        put("collector", R.string.collector, R.string.collector_help);
        put("dice", R.string.dice, R.string.dice_help);
        put("spinner", R.string.spinner, R.string.spinner_help);
        put("hourglass", R.string.hourglass, R.string.hourglass_help);
        put("level", R.string.level, R.string.level_help);
        put("newton", R.string.newton, R.string.newton_help);
        put("pet", R.string.pet, R.string.pet_help);
        put("oracle", R.string.oracle, R.string.oracle_help);
        put("fireworks", R.string.fireworks, R.string.fireworks_help);
    }

    private Catalog() {}

    private static void put(String id, int name, int help) { TEXTS.put(id, new int[]{name, help}); }

    static String name(Context c, String id) { return c.getString(TEXTS.get(id)[0]); }
    static String help(Context c, String id) { return c.getString(TEXTS.get(id)[1]); }

    /** Gives the plain Java toys their texts in the user's language. */
    static void localize(Context c) { MoreToys.Oracle.answers = c.getResources().getStringArray(R.array.oracle_answers); }

    /** Recorded run of a game (assets/demo/&lt;id&gt;.bin: 169 bytes per frame, Toy.STEP_MS each); null if missing. */
    static int[][] demo(Context c, String game) {
        try (InputStream in = c.getAssets().open("demo/" + game + ".bin")) {
            byte[] d = in.readAllBytes();
            int size = Toy.N * Toy.N;
            int[][] frames = new int[d.length / size][size];
            for (int i = 0; i < frames.length * size; i++) frames[i / size][i % size] = d[i] & 0xFF;
            return frames.length == 0 ? null : frames;
        } catch (IOException e) {
            return null;
        }
    }
}
