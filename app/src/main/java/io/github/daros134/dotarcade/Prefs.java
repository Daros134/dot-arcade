package io.github.daros134.dotarcade;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Arrays;

/** Saved choices and records. */
final class Prefs {
    /** GAME and TOY: what is picked on each tab; PLAYING: what the app plays; AOD: the Always-on toy. */
    static final String GAME = "game", TOY = "toy", PLAYING = "playing", AOD = "aod", BRIGHTNESS = "brightness", BEST = "best_";

    private Prefs() {}

    static SharedPreferences of(Context c) { return c.getSharedPreferences("arcade", Context.MODE_PRIVATE); }

    private static String oneOf(Context c, String key, String[] ids, String def) {
        String id = of(c).getString(key, def);
        return Arrays.asList(ids).contains(id) ? id : def;
    }

    static String game(Context c) { return oneOf(c, GAME, Games.IDS, "meteors"); }
    static String toy(Context c) { return oneOf(c, TOY, Toy.IDS, "ball"); }
    /** Always a toy, never a game: a game must not start in your pocket. */
    static String aod(Context c) { return oneOf(c, AOD, Toy.IDS, "water"); }
    static String playing(Context c) {
        String id = of(c).getString(PLAYING, "");
        return Toy.create(id) != null ? id : game(c);
    }
    static int brightness(Context c) { return of(c).getInt(BRIGHTNESS, 100); }
    static int best(Context c, String game) { return of(c).getInt(BEST + game, 0); }
}
